import asyncio
import json
import os
import struct
from contextlib import asynccontextmanager

import pytest
from biome_editor.errors import CommandTimeoutError, EditorUnavailableError
from biome_mcp.transport.framing import frame_read, frame_write
from libgdx_mcp.bridge import EditorCommandError, LibGdxBridge, UnknownMutationResult
from libgdx_mcp.discovery import discover

TOKEN = "a" * 64


def record(project, port, generation, *, pid=None):
    directory = project / "temp/biome-mcp"
    directory.mkdir(parents=True, exist_ok=True)
    file = directory / f"port-{generation}.json"
    file.write_text(json.dumps({
        "port": port, "generation": generation, "token": TOKEN, "pid": pid or os.getpid(),
        "project_path": str(project),
    }))
    return file


@asynccontextmanager
async def peer(project, generation, /, *, answer=None, **identity_overrides):
    commands = []
    handlers = set()

    async def dispatch(reader, writer):
        task = asyncio.current_task()
        handlers.add(task)
        try:
            while True:
                request = json.loads(await frame_read(reader))
                command, args = request["cmd"], request["args"]
                commands.append((command, args))
                result = {"ok": True}
                if command == "hello":
                    result = {
                        "protocol_version": 2, "project_path": str(project), "generation": generation,
                        "engine_version": "1.14.2", "build_id": "main",
                        "stage_ready": True, **identity_overrides,
                    }
                response = {"id": request["id"], "result": result}
                if command == "hello" or answer is None:
                    frame_write(writer, json.dumps(response).encode())
                    await writer.drain()
                elif not await answer(writer, response):
                    return
        except (EOFError, ConnectionError):
            pass
        finally:
            writer.close()
            await writer.wait_closed()
            handlers.discard(task)

    server = await asyncio.start_server(dispatch, "127.0.0.1", 0)
    async with server:
        try:
            yield server.sockets[0].getsockname()[1], commands
        finally:
            tasks = list(handlers)
            for task in tasks:
                task.cancel()
            await asyncio.gather(*tasks, return_exceptions=True)


@pytest.mark.parametrize("overrides, reason", [
    ({"protocol_version": True}, "protocol"),
    ({"protocol_version": 1}, "protocol"),  # Previous TCP command vocabulary.
    ({"project_path": "/neighbour/project"}, "project mismatch"),
    ({"generation": "other"}, "generation mismatch"),
])
async def test_mismatch_blocks_dispatch(tmp_path, overrides, reason):
    bridge = LibGdxBridge(tmp_path)
    async with peer(tmp_path, "one", **overrides) as (port, commands):
        record(tmp_path, port, "one")
        with pytest.raises(EditorUnavailableError, match=reason):
            await bridge.send("create_node", {"name": "Example"})
        assert commands == [("hello", {"token": TOKEN})]


async def test_newest_verified_record_wins_over_stale_and_wrong_generation(tmp_path, monkeypatch):
    monkeypatch.setattr("libgdx_mcp.discovery._pid_is_live", lambda pid: pid == os.getpid())
    bridge = LibGdxBridge(tmp_path)
    async with peer(tmp_path, "good") as (port, commands), peer(tmp_path, "wrong") as (other, checked):
        old = record(tmp_path, port, "good")
        os.utime(old, ns=(1, 1))
        record(tmp_path, other, "stale", pid=2**31 - 1)
        record(tmp_path, other, "reused-port")
        try:
            assert await bridge.send("get_scene_tree", {"depth": 3}) == {"ok": True}
            assert commands == [("hello", {"token": TOKEN}), ("get_scene_tree", {"depth": 3})]
            assert checked == [("hello", {"token": TOKEN})]
        finally:
            await bridge.disconnect()


@pytest.mark.parametrize("fault", ["wrong-id", "invalid-json", "oversized", "partial", "utf16"])
async def test_invalid_reply_closes_connection(tmp_path, fault):
    async def answer(writer, response):
        if fault == "wrong-id":
            frame_write(writer, json.dumps({**response, "id": "different"}).encode())
        elif fault == "invalid-json":
            frame_write(writer, b"{")
        elif fault == "utf16":
            frame_write(writer, json.dumps(response).encode("utf-16"))
        elif fault == "oversized":
            writer.write(struct.pack("!I", 10_000_001))
        else:
            writer.write(struct.pack("!I", 20) + b"{")
        await writer.drain()
        return False

    bridge = LibGdxBridge(tmp_path)
    async with peer(tmp_path, "one", answer=answer) as (port, _):
        record(tmp_path, port, "one")
        with pytest.raises(EditorUnavailableError):
            await bridge.send("get_scene_tree", {"depth": 0})
        assert not bridge.connected


async def test_frame_can_arrive_in_several_writes_and_editor_errors_are_correlated(tmp_path):
    count = 0

    async def answer(writer, response):
        nonlocal count
        count += 1
        if count == 1:
            response = {"id": response["id"], "error": {"code": "NOT_FOUND", "message": "Stale UUID"}}
        payload = json.dumps(response).encode()
        for part in (struct.pack("!I", len(payload)), payload[:8], payload[8:]):
            writer.write(part)
            await writer.drain()
            await asyncio.sleep(0)
        return True

    bridge = LibGdxBridge(tmp_path)
    async with peer(tmp_path, "one", answer=answer) as (port, commands):
        record(tmp_path, port, "one")
        try:
            with pytest.raises(EditorCommandError, match="NOT_FOUND: Stale UUID"):
                await bridge.send("delete_node", {"node_uuid": "obsolete"})
            assert bridge.connected
            assert await bridge.send("get_scene_tree", {"depth": 0}) == {"ok": True}
            assert [cmd for cmd, _ in commands] == ["hello", "delete_node", "get_scene_tree"]
        finally:
            await bridge.disconnect()


async def test_lost_mutation_reply_is_unknown_and_next_call_discovers_generation(tmp_path):
    async def drop(_writer, _response):
        return False

    bridge = LibGdxBridge(tmp_path)
    async with peer(tmp_path, "first", answer=drop) as (port, commands):
        first = record(tmp_path, port, "first")
        with pytest.raises(UnknownMutationResult, match="UNKNOWN_MUTATION_RESULT"):
            await bridge.send("create_node", {"name": "once"})
        first.unlink()
        assert commands == [("hello", {"token": TOKEN}), ("create_node", {"name": "once"})]
    async with peer(tmp_path, "new") as (port, commands):
        record(tmp_path, port, "new")
        try:
            assert await bridge.send("get_scene_tree", {"depth": 0}) == {"ok": True}
            assert commands == [("hello", {"token": TOKEN}), ("get_scene_tree", {"depth": 0})]
        finally:
            await bridge.disconnect()


@pytest.mark.parametrize("cancel", [True, False])
async def test_waiting_can_be_cancelled_or_expire(tmp_path, cancel):
    dispatched = asyncio.Event()

    async def pending(_writer, _response):
        dispatched.set()
        await asyncio.Future()

    bridge = LibGdxBridge(tmp_path)
    async with peer(tmp_path, "one", answer=pending) as (port, _):
        record(tmp_path, port, "one")
        if cancel:
            task = asyncio.create_task(bridge.send("get_scene_tree", {}))
            await asyncio.wait_for(dispatched.wait(), 1)
            task.cancel()
            with pytest.raises(asyncio.CancelledError):
                await task
        else:
            with pytest.raises(CommandTimeoutError):
                await bridge.send("get_scene_tree", {}, timeout=0.1)
        assert not bridge.connected


def test_cleans_only_valid_dead_records_owned_by_project(tmp_path, monkeypatch):
    monkeypatch.setattr("libgdx_mcp.discovery._pid_is_live", lambda pid: pid == os.getpid())
    dead = 2**31 - 1
    stale = record(tmp_path, 20011, "stale", pid=dead)
    live = record(tmp_path, 20012, "live")
    malformed = record(tmp_path, 20013, "malformed", pid=dead)
    malformed.write_text("{")
    foreign = record(tmp_path, 20014, "foreign", pid=dead)
    foreign.write_text(json.dumps({**json.loads(foreign.read_text()), "project_path": "/different/project"}))
    symlink = stale.with_name("port-link.json")
    target = tmp_path / "outside.json"
    target.write_text(stale.read_text().replace('"stale"', '"link"'))
    try:
        symlink.symlink_to(target)
    except OSError:
        if os.name != "nt":
            raise
    else:
        assert symlink.is_symlink()
    assert [endpoint.port for endpoint in discover(tmp_path, None)] == [20012]
    assert not stale.exists()
    assert all(path.exists() for path in (live, malformed, foreign, target))


def test_windows_discovery_uses_authenticated_handshake_for_liveness(monkeypatch):
    from types import SimpleNamespace

    from libgdx_mcp import discovery

    monkeypatch.setattr(discovery, "os", SimpleNamespace(name="nt"))
    assert discovery._pid_is_live(321)
