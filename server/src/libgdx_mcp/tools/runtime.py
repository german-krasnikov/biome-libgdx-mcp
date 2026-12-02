"""Translate editor protocol outcomes to MCP tool results."""

import json

from mcp.server.mcpserver.exceptions import ToolError
from mcp.types import CallToolResult, ImageContent, TextContent

from ..bridge import EditorCommandError, LibGdxBridge


async def call_editor(bridge: LibGdxBridge, cmd: str, args: dict) -> CallToolResult:
    try:
        if cmd == "get_editor_status":
            result = await bridge.probe_status()
        else:
            result = await bridge.send(cmd, args)
    except (ConnectionError, EditorCommandError, ValueError) as exc:
        raise ToolError(str(exc)) from exc
    if result.get("mime_type") == "image/png" and isinstance(result.get("data"), str):
        return CallToolResult(
            content=[ImageContent(type="image", mime_type="image/png", data=result["data"])],
            structured_content={key: value for key, value in result.items() if key != "data"},
        )
    return CallToolResult(
        content=[TextContent(type="text", text=json.dumps(result, ensure_ascii=False, separators=(",", ":")))],
        structured_content=result,
    )
