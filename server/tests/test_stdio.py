from libgdx_mcp.tools._generated_catalog import TOOL_SPECS

from .stdio import call, expect_error, tool_session


async def test_installed_server_supports_stdio_before_editor_connects(tmp_path):
    async with tool_session({"LIBGDX_MCP_PROJECT_PATH": str(tmp_path), "LIBGDX_MCP_PORT": ""}) as session:
        tools = {tool.name: tool for tool in (await session.list_tools()).tools}
        assert set(tools) == set(TOOL_SPECS)
        assert tools["delete_node"].annotations.destructive_hint is True
        assert tools["write_file"].annotations.destructive_hint is True
        assert tools["write_file"].annotations.idempotent_hint is True
        status = await call(session, "get_editor_status")
        assert status["state"] == "Down"
        assert status["project_path"] == str(tmp_path)
        await expect_error(session, "get_scene_tree", "depth", depth=True)
        await expect_error(session, "get_scene_tree", "depth", depth="3")
        await expect_error(session, "get_editor_status", "unknown", unknown=True)
