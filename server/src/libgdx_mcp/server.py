"""Expose the generated libGDX tool catalog over MCP stdio."""

from contextlib import asynccontextmanager

from biome_mcp.mcp.compose import CompactMCP, strip_titles

from .bridge import LibGdxBridge
from .plugins import PluginHost, register_domains


def _close_argument_schema(_name: str, schema: dict) -> None:
    schema.setdefault("additionalProperties", False)


def create_server(bridge: LibGdxBridge | None = None, *, plugin_host: PluginHost | None = None) -> CompactMCP:
    bridge = bridge if bridge is not None else LibGdxBridge()

    @asynccontextmanager
    async def lifespan(_server):
        try:
            yield
        finally:
            await bridge.disconnect()

    server = CompactMCP(
        "biome-libgdx-mcp",
        schema_hooks=[strip_titles, _close_argument_schema],
        reject_unknown_args=True,
        lifespan=lifespan,
    )
    host = register_domains(server, bridge, plugin_host)
    bridge.on_domain_reload = host.on_domain_reload
    return server


def main() -> None:
    create_server().run(transport="stdio")


if __name__ == "__main__":
    main()
