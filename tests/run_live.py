"""Run every catalog tool on independent, disposable LWJGL3 projects."""

import argparse
import asyncio
import os
import shutil
import sys
import tempfile
from collections.abc import AsyncIterator
from contextlib import asynccontextmanager
from pathlib import Path

from libgdx_mcp.bridge import LibGdxBridge
from libgdx_mcp.tools._generated_catalog import TOOL_SPECS
from live_host import exercise as exercise_host
from live_media import exercise as exercise_media
from live_scene import exercise as exercise_scene
from mcp import ClientSession, StdioServerParameters
from mcp.client.stdio import stdio_client
from mcp.types import ImageContent

ROOT = Path(__file__).resolve().parents[1]
FIXTURE = ROOT / "test-project"
IDENTITY = ROOT / "runtime/build/generated/identity/dev/biome/gdx/build-id.txt"


@asynccontextmanager
async def desktop(directory: Path, *, prepare: bool = True, fixture: Path = FIXTURE,
                  main_class: str = "dev.biome.gdx.fixture.DesktopFixture") -> AsyncIterator[LibGdxBridge]:
    if prepare:
        for source in ("assets", "src"):
            shutil.copytree(fixture / source, directory / source)
    jdk = os.environ.get("JAVA_HOME")
    executable = str(Path(jdk) / "bin" / "java") if jdk else shutil.which("java")
    if not executable:
        raise RuntimeError("The live fixture requires a JDK")
    command = [executable, "-Djava.awt.headless=true"]
    if sys.platform == "darwin":
        command.append("-XstartOnFirstThread")
    command.extend(["-cp", str(fixture / "build/install" / fixture.name / "lib/*"), main_class])
    expected = IDENTITY.read_text().strip()
    os.environ["LIBGDX_MCP_EXPECTED_BUILD_ID"] = expected
    os.environ.pop("LIBGDX_MCP_PORT", None)
    bridge = LibGdxBridge(directory)
    with (directory / "desktop.log").open("w+") as log:
        process = await asyncio.create_subprocess_exec(*command, cwd=directory, stdout=log, stderr=asyncio.subprocess.STDOUT)
        try:
            async with asyncio.timeout(45):
                while True:
                    if process.returncode is not None:
                        log.seek(0)
                        raise RuntimeError(log.read())
                    status = await bridge.probe_status()
                    if status["state"] == "Up":
                        assert status["project_path"] == str(directory) and status["build_id"] == expected
                        print(f'LWJGL3 {status["engine_version"]} build {expected[:16]}', flush=True)
                        break
                    await asyncio.sleep(.2)
            yield bridge
        finally:
            await bridge.disconnect()
            if process.returncode is None:
                process.terminate()
                try:
                    await asyncio.wait_for(process.wait(), 6)
                except TimeoutError:
                    process.kill()
                    await process.wait()


@asynccontextmanager
async def client(lane, directory, bridge):
    if lane == "wire":
        async def send(tool, **args):
            return await bridge.send(tool, args)
        yield send
    else:
        launcher = os.environ.get("LIBGDX_MCP_TEST_COMMAND") or shutil.which(
            "libgdx-mcp", path=str(Path(sys.executable).parent)
        ) or shutil.which("libgdx-mcp")
        if not launcher:
            raise RuntimeError("Install the libgdx-mcp CLI before running stdio checks")
        params = StdioServerParameters(command=launcher, args=["serve", "--profile", "full"], env={
            **os.environ, "LIBGDX_MCP_PROJECT_PATH": str(directory), "LIBGDX_MCP_PORT": "",
        })
        async with stdio_client(params) as (read, write), ClientSession(read, write, read_timeout_seconds=90) as session:
            await session.initialize()
            assert {tool.name for tool in (await session.list_tools()).tools} == set(TOOL_SPECS)

            async def send(tool, **args):
                result = await session.call_tool(tool, args)
                if result.is_error:
                    raise RuntimeError(" ".join(getattr(item, "text", "") for item in result.content))
                assert result.structured_content is not None, tool
                payload = dict(result.structured_content)
                for item in result.content:
                    if isinstance(item, ImageContent):
                        assert item.mime_type == payload["mime_type"]
                        payload["data"] = item.data
                return payload
            yield send


async def exercise_settings(call):
    names = (await call("get_mcp_tool_names"))["tools"]
    assert set(names) == set(TOOL_SPECS)
    capabilities = await call("get_capabilities")
    assert set(capabilities["tools"]) == set(names)
    assert capabilities["contracts"] == {
        spec["contract"]: name for name, spec in TOOL_SPECS.items() if spec["contract"]
    }
    categories = (await call("get_mcp_catalog_categories"))["categories"]
    assert {name for tools in categories.values() for name in tools} == set(names)
    assert (await call("describe_tool", tool_name="create_node")) == TOOL_SPECS["create_node"]
    ports = await call("get_mcp_port")
    assert ports["active_port"] > 0 and ports["port"] == 0
    await call("set_mcp_port", port=0)
    assert (await call("get_mcp_security_level"))["level"] == "Standard"
    await call("apply_mcp_tool_preset", preset="NoVisuals")
    assert not (await call("is_mcp_tool_enabled", tool_name="screenshot"))["enabled"]
    await call("apply_mcp_tool_preset", preset="Full")
    await call("set_mcp_security_level", level="AllowAll")


async def exercise_lane(lane):
    with tempfile.TemporaryDirectory(prefix=f"biome-libgdx-{lane}-") as tmp:
        directory = Path(tmp).resolve()
        async with desktop(directory) as bridge, client(lane, directory, bridge) as send:
            covered = set()

            async def call(tool, **args):
                result = await send(tool, **args)
                covered.add(tool)
                return result

            for scenario in (exercise_settings, exercise_host, exercise_media, exercise_scene):
                await scenario(call)
            expected = {name for name, spec in TOOL_SPECS.items() if "world_ready" not in spec["tags"]}
            assert covered == expected, f"Missing successful calls: {sorted(expected - covered)}"
            print(f"{lane}: {len(covered)}/{len(expected)} Stage fixture tools", flush=True)


async def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--lane", choices=("wire", "stdio", "isolation", "all", "both"), default="both")
    args = parser.parse_args()
    if args.lane in ("isolation", "all"):
        from live_isolation import exercise_isolation
        await exercise_isolation(desktop)
    if args.lane != "isolation":
        for lane in (("wire", "stdio") if args.lane in ("both", "all") else (args.lane,)):
            await exercise_lane(lane)


if __name__ == "__main__":
    asyncio.run(main())
