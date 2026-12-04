"""Expose the generated libGDX tool catalog over MCP stdio."""

from contextlib import asynccontextmanager

from biome_mcp.mcp.agent_surface import AgentMCP
from biome_mcp.mcp.compose import strip_titles
from biome_mcp.mcp.skills import register_skills

from .bridge import LibGdxBridge
from .skills import BATCH_SKILL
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
    namespaces = sorted({spec["category"] for spec in TOOL_SPECS.values()})
    namespace_help = {
        category: "\n".join(
            f"{name} [{spec['effect']}] {spec['summary']}"
            for name, spec in sorted(TOOL_SPECS.items()) if spec["category"] == category
        )
        for category in namespaces
    }
    register_skills(
        server, batch=BATCH_SKILL, namespace_help=namespace_help,
        catalog_text="\n\n".join(f"{key}\n{value}" for key, value in namespace_help.items()),
    )
    return server


def main() -> None:
    create_server(compact=True).run(transport="stdio", show_banner=False)


if __name__ == "__main__":
    main()
