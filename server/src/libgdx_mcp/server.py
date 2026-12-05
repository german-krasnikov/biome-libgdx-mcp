"""Expose the generated libGDX tool catalog over MCP stdio."""

from contextlib import asynccontextmanager

from biome_editor.engine_profile import create_engine_server, register_engine_surface
from biome_mcp.mcp.agent_surface import AgentMCP

from .bridge import LibGdxBridge
from .skills import BATCH_SKILL
from .plugins import PluginHost, register_domains
from .tools._generated_catalog import TOOL_SPECS


def create_server(bridge: LibGdxBridge | None = None, *, plugin_host: PluginHost | None = None,
                  compact: bool = False) -> AgentMCP:
    bridge = bridge if bridge is not None else LibGdxBridge()

    @asynccontextmanager
    async def lifespan(_server):
        try:
            yield
        finally:
            await bridge.disconnect()

    server = create_engine_server(
        "biome-libgdx-mcp",
        catalog=TOOL_SPECS, compact=compact,
        lifespan=lifespan,
    )
    host = register_domains(server, bridge, plugin_host)
    bridge.on_domain_reload = host.on_domain_reload
    register_engine_surface(server, batch=BATCH_SKILL)
    return server


def main() -> None:
    create_server(compact=True).run(transport="stdio", show_banner=False)


if __name__ == "__main__":
    main()
