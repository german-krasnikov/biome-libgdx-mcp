"""Check the DSL mappings against the installed core, including new abstract methods."""
import inspect
import re

from biome_editor import interfaces
from biome_editor.public_names import validate_public_catalog
from libgdx_mcp.bridge import LibGdxBridge
from libgdx_mcp.plugins import CatalogPlugin, PluginConfig, PluginHost
from libgdx_mcp.tools._generated_catalog import TOOL_SPECS


def test_all_abstract_core_members_have_one_owner():
    implementations = {
        interfaces.IEditorBridge: LibGdxBridge, interfaces.IPlugin: CatalogPlugin,
        interfaces.IPluginConfig: PluginConfig, interfaces.IPluginHost: PluginHost,
    }
    expected = set()
    for symbol in interfaces.__all__:
        cls = getattr(interfaces, symbol)
        if not inspect.isabstract(cls):
            continue
        if cls in implementations:
            implementation = implementations[cls]
            assert issubclass(implementation, cls) and not inspect.isabstract(implementation)
            continue
        name = re.sub(r"([A-Z]+)([A-Z][a-z])", r"\1_\2", symbol[1:])
        name = re.sub(r"([a-z0-9])([A-Z])", r"\1_\2", name).lower()
        expected.update(f"{name}.{method}" for method in cls.__abstractmethods__)
    claims = [spec["contract"] for spec in TOOL_SPECS.values() if spec["contract"]]
    assert len(claims) == len(set(claims))
    assert set(claims) == expected


def test_public_catalog_uses_shared_names():
    validate_public_catalog("libgdx", TOOL_SPECS)
