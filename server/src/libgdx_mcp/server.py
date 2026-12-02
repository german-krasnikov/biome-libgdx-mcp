"""Expose the generated libGDX tool catalog over MCP stdio."""

from contextlib import asynccontextmanager

from biome_mcp.mcp.agent_surface import AgentMCP
from biome_mcp.mcp.compose import strip_titles

from .bridge import LibGdxBridge
from .plugins import PluginHost, register_domains
from .tools._generated_catalog import TOOL_SPECS


def _close_argument_schema(_name: str, schema: dict) -> None:
    schema.setdefault("additionalProperties", False)


def create_server(bridge: LibGdxBridge | None = None, *, plugin_host: PluginHost | None = None,
                  compact: bool = False) -> AgentMCP:
    bridge = bridge if bridge is not None else LibGdxBridge()

    @asynccontextmanager
    async def lifespan(_server):
        try:
            yield
        finally:
            await bridge.disconnect()

    server = AgentMCP(
        "biome-libgdx-mcp",
        catalog=TOOL_SPECS, compact=compact,
        schema_hooks=[strip_titles, _close_argument_schema],
        reject_unknown_args=True,
        lifespan=lifespan,
    )
    host = register_domains(server, bridge, plugin_host)
    bridge.on_domain_reload = host.on_domain_reload
    server.register_agent_tools()
    return server


def main() -> None:
    create_server(compact=True).run(transport="stdio")


if __name__ == "__main__":
    main()
