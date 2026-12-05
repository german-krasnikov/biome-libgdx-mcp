"""Bind the libGDX tool catalog to the shared editor plugin host."""

from biome_editor.plugins import CatalogPlugin as EngineCatalogPlugin
from biome_editor.plugins import PluginConfig, PluginHost
from biome_editor.plugins import register_domains as register_engine_domains

from .tools._generated_catalog import TOOL_SPECS
from .tools._generated_server import DOMAIN_REGISTRARS

__all__ = ["CatalogPlugin", "PluginConfig", "PluginHost", "register_domains"]


class CatalogPlugin(EngineCatalogPlugin):
    def __init__(self, name, registrar, bridge, host):
        super().__init__(name, registrar, bridge, host, catalog=TOOL_SPECS, engine="libGDX")


def register_domains(server, bridge, host=None):
    return register_engine_domains(
        server, bridge, host, catalog=TOOL_SPECS, registrars=DOMAIN_REGISTRARS,
        engine="libGDX", plugin_factory=CatalogPlugin,
    )
