import os
import sys
from contextlib import asynccontextmanager
from pathlib import Path

from mcp import ClientSession, StdioServerParameters
from mcp.client.stdio import stdio_client
from mcp_types import CallToolResult


@asynccontextmanager
async def tool_session(environment: dict[str, str]):
    params = StdioServerParameters(
        command=str(Path(sys.executable).with_name("libgdx-mcp")),
        args=["serve", "--profile", "full"],
        env={**os.environ, **environment},
    )
    async with (
        stdio_client(params) as (read, write),
        ClientSession(read, write, read_timeout_seconds=45.0) as session,
    ):
        await session.initialize()
        yield session


async def call(session, command, **args):
    result = await session.call_tool(command, args)
    assert isinstance(result, CallToolResult), result
    assert not result.is_error, result
    assert result.structured_content is not None, result
    return result.structured_content


async def expect_error(session, command, text, **args):
    result = await session.call_tool(command, args)
    assert isinstance(result, CallToolResult), result
    assert result.is_error, result
    assert any(text in getattr(content, "text", "") for content in result.content), result
