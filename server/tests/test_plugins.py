import pytest
from libgdx_mcp.plugins import CatalogPlugin, PluginConfig, PluginHost


def test_settings_are_typed_persistent_and_namespaced(tmp_path):
    a = PluginConfig(tmp_path, "one")
    for kind, value in [("string", "abc"), ("float", 2.5), ("bool", True), ("int", 9)]:
        getattr(a, f"set_{kind}")(kind, value)
        assert getattr(PluginConfig(tmp_path, "one"), f"get_{kind}")(kind) == value
    assert a.get_int("bool", -1) == -1
    assert PluginConfig(tmp_path, "two").get_int("int", -2) == -2
    with pytest.raises(TypeError):
        a.set_int("int", True)
    a.delete("int")
    assert a.get_int("int", -3) == -3


def test_domain_reload_and_registration_rollback():
    def first(registry, bridge):
        registry.tool()(lambda: None)

    def failing(registry, bridge):
        def partial():
            pass
        registry.tool()(partial)
        raise ValueError("aborted")

    host = PluginHost()
    for name, registrar in [("one", first), ("two", failing), ("three", first), ("one", failing)]:
        host.register(CatalogPlugin(name, registrar, None, host))
    for register in (host.register_all, host.on_domain_reload):
        register()
        assert host.get_owned_commands("one") == ["<lambda>"]
        assert host.get_owned_commands("two") == []
        assert [p.meta.name for p in host.get_all()] == ["one", "two", "three"]
        assert [name for name, _ in host.get_failed_plugins()] == ["two", "three"]
        assert "partial" not in host.commands

def test_core_plugin_uses_host_scoped_registration_and_receives_reload():
    from biome_editor.interfaces import IPlugin, PluginMeta

    host = PluginHost()

    class Extra(IPlugin):
        meta = PluginMeta(name="external", command_prefix="external")
        reloads = 0

        def register_commands(self):
            @host.tool(name="external_status")
            def status():
                return self.reloads

        def on_domain_reload(self):
            self.reloads += 1

    plugin = Extra()
    host.register(plugin)
    host.register_all()
    host.on_domain_reload()
    assert host.commands["external_status"][0]() == 1
    assert host.get_owned_commands("external") == ["external_status"]
    assert host.get_failed_plugins() == []
