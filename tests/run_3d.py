"""Run the dedicated native LWJGL3 3D fixture against wire and MCP stdio clients."""

import argparse
import asyncio
import json
import os
import shutil
import sys
from functools import partial
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest.mock import patch

from libgdx_mcp.bridge import LibGdxBridge
from libgdx_mcp.tools._generated_catalog import TOOL_SPECS
from live_3d import exercise
from mcp import ClientSession, StdioServerParameters
from mcp.client.stdio import stdio_client
from mcp_types import TextContent
from run_live import ROOT, client, desktop, exercise_settings

world_desktop = partial(
    desktop, fixture=ROOT / "test-project-3d",
    main_class="dev.biome.gdx.fixture3d.DesktopWorldFixture",
)


async def verify_identity(directory, port):
    wrong_project = LibGdxBridge(directory / "unrelated-project", port=port)
    with patch.dict(os.environ, {"LIBGDX_MCP_EXPECTED_BUILD_ID": "incompatible-3d-build"}):
        wrong_build = LibGdxBridge(directory)
    try:
        rejected_project = await wrong_project.probe_status()
        assert rejected_project["state"] == "Down", rejected_project
        rejected_build = await wrong_build.probe_status()
        assert rejected_build["state"] == "Down" and "build_id mismatch" in rejected_build["last_error"]
    finally:
        await wrong_project.disconnect()
        await wrong_build.disconnect()


async def verify_compact(directory):
    launcher = os.environ.get("LIBGDX_MCP_TEST_COMMAND") or shutil.which(
        "libgdx-mcp", path=str(Path(sys.executable).parent)
    ) or shutil.which("libgdx-mcp")
    if not launcher:
        raise RuntimeError("Install the libgdx-mcp CLI before running compact stdio checks")
    params = StdioServerParameters(command=launcher, args=["serve"], env={
        **os.environ, "LIBGDX_MCP_PROJECT_PATH": str(directory), "LIBGDX_MCP_PORT": "",
    })
    async with stdio_client(params) as (read, write), ClientSession(read, write, read_timeout_seconds=90) as session:
        await session.initialize()
        assert {tool.name for tool in (await session.list_tools()).tools} == {
            "discover_tools", "tool_help", "read_game_tool", "edit_game_tool",
        }

        async def read_text(**args):
            result = await session.call_tool("read_game_tool", args)
            assert not result.is_error and len(result.content) == 1, result.content
            item = result.content[0]
            assert isinstance(item, TextContent)
            return item.text

        text = await read_text(tool="get_world_tree", args={"root_id": "tower", "include_ids": True}, limit=2)
        assert '"Tower"' in text and '"Rotor"' in text and '"Beacon"' not in text and "tower" in text
        request = {
            "tool": "get_world_tree", "args": {"format": "summary", "root_id": "tower", "depth": 0},
            "output": "json", "fields": ["count", "eligible_count", "truncated"],
        }
        summary = json.loads(await read_text(**request, etag=True))
        assert summary["result"] == {
            "count": 3, "eligible_count": 1, "truncated": True,
            "tree_limits": {"reasons": ["depth"], "root_id": "tower", "depth": 0,
                            "max_nodes": 250, "resume_roots": ["tower"]},
        }
        unchanged = json.loads(await read_text(**request, if_none_match=summary["etag"]))
        assert unchanged == {"not_modified": True, "etag": summary["etag"]}
        stage = json.loads(await read_text(
            tool="get_scene_tree", args={"format": "summary", "depth": 0}, output="json",
            fields=["count", "child_count", "truncated"],
        ))
        limits = stage.pop("tree_limits")
        assert stage == {"count": 1, "child_count": 1, "truncated": True}
        assert limits["reasons"] == ["depth"] and limits["resume_roots"] == [limits["root_id"]]
    print("3D compact stdio: native text, summary field selection and conditional reads verified", flush=True)


async def run_lane(lane):
    with TemporaryDirectory(prefix=f"biome-libgdx-3d-{lane}-") as path:
        directory = Path(path).resolve()
        async with world_desktop(directory) as bridge, client(lane, directory, bridge) as send:
            status = await bridge.probe_status()
            assert status["state"] == "Up" and status["project_path"] == str(directory), status
            assert status["world_ready"], status
            await verify_identity(directory, status["port"])
            selected = await send("get_editor_status")
            assert selected["project_path"] == str(directory) and selected["world_ready"], selected
            await exercise_settings(send)
            covered = set()

            async def call(tool, **args):
                result = await send(tool, **args)
                covered.add(tool)
                return result

            await exercise(call, directory)
            expected = {name for name, spec in TOOL_SPECS.items() if "world_ready" in spec["tags"]}
            assert expected <= covered, f"Missing successful world calls: {sorted(expected - covered)}"
            print(f"3D {lane}: {len(expected)} world tools and framebuffer edits verified", flush=True)
            if lane == "stdio":
                await verify_compact(directory)


async def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--lane", choices=("wire", "stdio", "both"), default="both")
    args = parser.parse_args()
    for lane in ("wire", "stdio") if args.lane == "both" else (args.lane,):
        await run_lane(lane)


if __name__ == "__main__":
    asyncio.run(main())
