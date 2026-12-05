"""Project-pinned TCP transport for libGDX runtime."""

import asyncio
import json
import os
from collections.abc import Callable
from contextlib import suppress
from pathlib import Path
from typing import Any
from uuid import uuid4

from biome_editor.errors import (
    CommandTimeoutError,
    EditorUnavailableError,
    ProtocolError,
)
from biome_editor.interfaces.editor_bridge import IEditorBridge
from biome_mcp.transport.framing import (
    MAX_FRAME_BYTES,
    apply_socket_options,
    frame_read,
    frame_write,
)

from .discovery import Endpoint, discover
from .tools._generated_catalog import TOOL_SPECS

PROTOCOL_VERSION = 2
COMMAND_TIMEOUT = 30.0
HANDSHAKE_TIMEOUT = 3.0
TRANSPORT_ERRORS = (OSError, EOFError, ProtocolError)


class EditorCommandError(Exception):
    """The editor returned an explicit error for a correlated request."""

    def __init__(self, code: str, message: str):
        super().__init__(f"{code}: {message}")
        self.code = code


class UnknownMutationResult(EditorUnavailableError):
    """The editor may have received a mutation whose response was lost."""


class LibGdxBridge(IEditorBridge):
    def __init__(
        self, project_path: str | Path | None = None, port: str | int | None = None,
    ):
        path = project_path or os.environ.get("LIBGDX_MCP_PROJECT_PATH")
        self.project_path = Path(path).expanduser().resolve() if path else None
        self._port = port if port is not None else (os.environ.get("LIBGDX_MCP_PORT") or None)
        self._expected_builds = {"build_id": os.environ.get("LIBGDX_MCP_EXPECTED_BUILD_ID")}
        self.on_domain_reload: Callable[[], None] | None = None
        self._generation: str | None = None
        self._lock = asyncio.Lock()
        self._reader: asyncio.StreamReader | None = None
        self._writer: asyncio.StreamWriter | None = None
        self._endpoint: Endpoint | None = None
        self._last_error: str | None = None

    @property
    def connected(self) -> bool:
        return (
            self._writer is not None and not self._writer.is_closing()
            and self._reader is not None and not self._reader.at_eof()
        )

    @property
    def status(self) -> str:
        return "Up" if self.connected else "Down"

    @property
    def transport_status(self) -> str:
        return "connected" if self.connected else "error" if self._last_error else "disconnected"

    async def connect(self) -> None:
        async with self._lock:
            await self._connect()

    async def _connect(self) -> None:
        if self.connected:
            return
        await self._close()
        try:
            if self.project_path is None:
                raise EditorUnavailableError("Set LIBGDX_MCP_PROJECT_PATH to the libGDX runtime project root")
            candidates = discover(self.project_path, self._port)
            for endpoint in candidates:
                try:
                    async with asyncio.timeout(HANDSHAKE_TIMEOUT):
                        self._reader, self._writer = await asyncio.open_connection("127.0.0.1", endpoint.port)
                        apply_socket_options(self._writer.get_extra_info("socket"))
                        hello = await self._exchange("hello", {"token": endpoint.token})
                        self._verify_hello(hello, endpoint)
                    old_generation = self._generation
                    self._generation = hello["generation"]
                    if old_generation is not None and old_generation != self._generation and self.on_domain_reload:
                        self.on_domain_reload()
                    self._endpoint = endpoint
                    self._last_error = None
                    return
                except (*TRANSPORT_ERRORS, EditorCommandError) as exc:
                    self._last_error = str(exc) or f"Handshake timed out on 127.0.0.1:{endpoint.port}"
                    await self._close()
            raise EditorUnavailableError(self._last_error or "libGDX runtime is unavailable")
        except EditorUnavailableError as exc:
            self._last_error = str(exc)
            raise
        except asyncio.CancelledError:
            await self._close()
            raise

    def _verify_hello(self, hello: dict, endpoint: Endpoint) -> None:
        version = hello.get("protocol_version")
        if type(version) is not int or version != PROTOCOL_VERSION:
            raise ProtocolError(f"Incompatible libGDX runtime protocol version: {version!r}")
        if hello.get("project_path") != str(self.project_path):
            raise ProtocolError(f"runtime project mismatch: expected {self.project_path}")
        for field in ("generation", "engine_version", "build_id"):
            if not isinstance(hello.get(field), str) or not hello[field]:
                raise ProtocolError(f"Missing or invalid hello field: {field}")
        if endpoint.generation is not None and hello["generation"] != endpoint.generation:
            raise ProtocolError(f"runtime generation mismatch: expected {endpoint.generation}")
        if type(hello.get("stage_ready")) is not bool:
            raise ProtocolError("Invalid runtime stage status")
        for field, expected in self._expected_builds.items():
            if expected and hello[field] != expected:
                raise ProtocolError(f"runtime {field} mismatch: expected {expected}, got {hello[field]!r}")

    async def disconnect(self) -> None:
        async with self._lock:
            await self._close()

    async def _close(self) -> None:
        writer = self._writer
        self._reader = self._writer = self._endpoint = None
        if writer is not None:
            writer.close()
            with suppress(OSError, TimeoutError):
                await asyncio.wait_for(writer.wait_closed(), timeout=1.0)

    async def send(self, cmd: str, args: dict[str, Any], timeout: float = COMMAND_TIMEOUT) -> dict:
        if cmd not in TOOL_SPECS:
            raise ValueError(f"Unknown libGDX command: {cmd}")
        if cmd == "sync_compilation":
            requested = args.get("timeout", 60.0)
            if type(requested) in (int, float) and 0 < requested <= 300:
                timeout = max(timeout, float(requested) + 10)
        async with self._lock:
            await self._connect()
            return await self._send_connected(cmd, args, timeout)

    async def _send_connected(self, cmd: str, args: dict[str, Any], timeout: float) -> dict:
        request = self._encode(cmd, args)
        try:
            async with asyncio.timeout(timeout):
                result = await self._exchange(cmd, args, request)
            self._last_error = None
            return result
        except asyncio.CancelledError:
            await self._close()
            raise
        except TRANSPORT_ERRORS as exc:
            message = str(exc) or f"No reply within {timeout:g}s"
            self._last_error = message
            await self._close()
            if TOOL_SPECS[cmd]["effect"] != "RO":
                raise UnknownMutationResult(
                    f"UNKNOWN_MUTATION_RESULT: {cmd}: {message}. Read editor state before retrying."
                ) from exc
            if isinstance(exc, TimeoutError):
                raise CommandTimeoutError(f"{cmd}: {message}") from exc
            raise EditorUnavailableError(f"{cmd}: {message}") from exc

    async def probe_status(self) -> dict:
        async with self._lock:
            try:
                await self._connect()
                status = await self._send_connected("get_editor_status", {}, HANDSHAKE_TIMEOUT)
                endpoint = self._endpoint
                assert endpoint is not None
                self._verify_hello(status, endpoint)
                return {**status, "port": endpoint.port, "pid": endpoint.pid}
            except (EditorUnavailableError, EditorCommandError, ProtocolError) as exc:
                self._last_error = str(exc)
                await self._close()
                return {
                    "state": "Down", "project_path": str(self.project_path) if self.project_path else None,
                    "port": None, "pid": None, "generation": None, "engine_version": None,
                    "build_id": None, "stage_ready": False,
                    "protocol_version": PROTOCOL_VERSION, "last_error": self._last_error,
                }

    @staticmethod
    def _encode(cmd: str, args: dict[str, Any]) -> tuple[str, bytes]:
        request_id = uuid4().hex
        payload = json.dumps(
            {"id": request_id, "cmd": cmd, "args": args}, ensure_ascii=False, allow_nan=False,
        ).encode("utf-8")
        if len(payload) > MAX_FRAME_BYTES:
            raise ValueError(f"Request exceeds {MAX_FRAME_BYTES} bytes")
        return request_id, payload

    async def _exchange(
        self, cmd: str, args: dict[str, Any], request: tuple[str, bytes] | None = None,
    ) -> dict:
        assert self._writer is not None and self._reader is not None
        request_id, payload = request if request is not None else self._encode(cmd, args)
        frame_write(self._writer, payload)
        await self._writer.drain()
        try:
            response = json.loads((await frame_read(self._reader)).decode("utf-8"))
        except (ValueError, UnicodeError) as exc:
            raise ProtocolError("Invalid JSON in editor response") from exc
        if not isinstance(response, dict) or response.get("id") != request_id:
            raise ProtocolError("Editor response ID does not match the request")
        if set(response) == {"id", "result"} and isinstance(response["result"], dict):
            return response["result"]
        if set(response) == {"id", "error"}:
            error = response["error"]
            if isinstance(error, dict) and all(isinstance(error.get(key), str) for key in ("code", "message")):
                raise EditorCommandError(error["code"], error["message"])
        raise ProtocolError("Invalid result or error in editor response")
