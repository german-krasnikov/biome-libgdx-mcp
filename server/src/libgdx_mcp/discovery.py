"""Resolve a running extension from its project-local discovery records."""

import json
import os
import re
from contextlib import suppress
from dataclasses import dataclass
from pathlib import Path
from stat import FILE_ATTRIBUTE_REPARSE_POINT, S_ISREG

from biome_editor.errors import EditorUnavailableError
from biome_editor.port_resolver import is_valid_port


@dataclass(frozen=True)
class Endpoint:
    port: int
    generation: str | None = None
    pid: int | None = None
    token: str = ""


def _pid_is_live(pid: int) -> bool:
    # Windows os.kill uses TerminateProcess for signal 0. Verify the record by hello there.
    if os.name == "nt":
        return True
    try:
        os.kill(pid, 0)
    except ProcessLookupError:
        return False
    except PermissionError:
        return True
    return True


def _is_redirect(stat) -> bool:
    return bool(getattr(stat, "st_file_attributes", 0) & FILE_ATTRIBUTE_REPARSE_POINT)


def _read_record(path: Path, project: Path) -> tuple[int, Endpoint] | None:
    try:
        stat = path.lstat()
        if not S_ISREG(stat.st_mode) or _is_redirect(stat) or stat.st_size > 16384:
            return None
        record = json.loads(path.read_text(encoding="utf-8"))
        port, pid, generation = (record[key] for key in ("port", "pid", "generation"))
        if (
            set(record) == {"project_path", "port", "pid", "generation", "token"}
            and isinstance(record["token"], str) and re.fullmatch(r"[a-fA-F0-9]{64}", record["token"])
            and record["project_path"] == str(project)
            and type(port) is int and is_valid_port(port)
            and type(pid) is int and 0 < pid < 2**31
            and isinstance(generation, str) and generation
            and path.name == f"port-{generation}.json"
        ):
            if _pid_is_live(pid):
                return stat.st_mtime_ns, Endpoint(port, generation, pid, record["token"])
            # The editor publishes each generation atomically. Preserve a replacement.
            with suppress(OSError):
                current = path.lstat()
                if (current.st_dev, current.st_ino, current.st_ctime_ns) == (
                    stat.st_dev, stat.st_ino, stat.st_ctime_ns,
                ):
                    path.unlink()
    except (OSError, ValueError, TypeError, KeyError):
        pass
    return None


def discover(project: Path, override: str | int | None) -> list[Endpoint]:
    directory = project / "temp" / "biome-mcp"
    try:
        private = all(not path.is_symlink() and not _is_redirect(path.lstat()) for path in (directory.parent, directory))
    except OSError:
        private = False
    paths = directory.glob("port-*.json") if private else ()
    records = [record for path in paths if (record := _read_record(path, project)) is not None]
    endpoints = [entry for _, entry in sorted(records, key=lambda item: item[0], reverse=True)]
    if override is not None:
        try:
            port = int(override)
        except (ValueError, TypeError):
            port = 0
        if not is_valid_port(port):
            raise EditorUnavailableError("LIBGDX_MCP_PORT must be an integer from 1024 through 65535")
        endpoints = [entry for entry in endpoints if entry.port == port]
    if not endpoints:
        raise EditorUnavailableError(f"No live libGDX runtime discovery record in {directory}")
    return endpoints
