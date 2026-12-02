"""Verify project isolation and client reconnection with two live LWJGL3 apps."""

import asyncio
import os
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest.mock import patch

from libgdx_mcp.bridge import LibGdxBridge


async def exercise_isolation(desktop):
    with TemporaryDirectory(prefix="biome-libgdx-isolation-") as directory:
        root = Path(directory).resolve()
        project_a, project_b = root / "project-a", root / "project-b"
        async with desktop(project_b) as client_b:
            status_b = await client_b.probe_status()
            assert status_b["state"] == "Up" and status_b["project_path"] == str(project_b)
            retained_b = await client_b.send("create_node", {"name": "retained-in-b", "node_type": "Actor"})

            client_a = LibGdxBridge(project_a)
            generations = []
            client_a.on_domain_reload = lambda: generations.append("reload")
            try:
                # The desktop context owns the process. Keep a separate client to exercise its recovery.
                async with desktop(project_a):
                    old_a = await client_a.probe_status()
                    assert old_a["state"] == "Up" and old_a["project_path"] == str(project_a)
                    for key in ("generation", "pid", "port"):
                        assert old_a[key] != status_b[key], key
                    assert old_a["build_id"] == status_b["build_id"]

                    created = await client_a.send("create_node", {"name": "exclusive-to-a", "node_type": "Actor"})
                    assert (await client_a.send("verify_node_exists", {"path": created["id"]}))["exists"]
                    for locator in (created["id"], "/exclusive-to-a"):
                        assert not (await client_b.send("verify_node_exists", {"path": locator}))["exists"]
                    await client_a.send("set_project_setting", {"key": "window.title", "value": "Isolation project A"})
                    await client_a.send("set_mcp_tool_enabled", {"tool_name": "get_node_path", "enabled": False})
                    assert (await client_b.send("get_project_setting", {"key": "window.title"}))["value"] != "Isolation project A"

                    wrong_port = LibGdxBridge(project_a, port=status_b["port"])
                    try:
                        denied = await wrong_port.probe_status()
                        assert denied["state"] == "Down" and "discovery record" in denied["last_error"], denied
                    finally:
                        await wrong_port.disconnect()

                    with patch.dict(os.environ, {"LIBGDX_MCP_EXPECTED_BUILD_ID": "isolation-test-incompatible-build"}):
                        wrong_build = LibGdxBridge(project_a)
                    try:
                        denied = await wrong_build.probe_status()
                        assert denied["state"] == "Down" and "build_id mismatch" in denied["last_error"], denied
                    finally:
                        await wrong_build.disconnect()

                async with asyncio.timeout(10):
                    while (await client_a.probe_status())["state"] != "Down":
                        await asyncio.sleep(.05)
                await assert_b_running(client_b, status_b, retained_b["id"])
                assert not generations

                async with desktop(project_a, prepare=False):
                    new_a = await client_a.probe_status()
                    assert new_a["state"] == "Up" and new_a["project_path"] == str(project_a)
                    assert new_a["generation"] != old_a["generation"]
                    assert new_a["build_id"] == old_a["build_id"]
                    assert generations == ["reload"]
                    assert (await client_a.send("get_project_setting", {"key": "window.title"}))["value"] == "Isolation project A"
                    settings = await client_a.send("is_mcp_tool_enabled", {"tool_name": "get_node_path"})
                    assert not settings["enabled"]
                    assert not (await client_a.send("verify_node_exists", {"path": "/exclusive-to-a"}))["exists"]
                    await assert_b_running(client_b, status_b, retained_b["id"])
            finally:
                await client_a.disconnect()
    print("isolation: simultaneous projects, rejected mismatches, and same-client restart verified", flush=True)


async def assert_b_running(client, original, actor_id):
    current = await client.probe_status()
    assert current["state"] == "Up"
    for key in ("generation", "pid", "port", "project_path"):
        assert current[key] == original[key], key
    assert (await client.send("verify_node_exists", {"path": actor_id}))["exists"]
    assert (await client.send("is_mcp_tool_enabled", {"tool_name": "get_node_path"}))["enabled"]


if __name__ == "__main__":
    from run_live import desktop

    asyncio.run(exercise_isolation(desktop))
