package dev.biome.gdx;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Path;
import java.util.HashMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

final class ToolCatalogTest {
    @TempDir Path project;

    @Test void accessAndPresetsSurviveReopen() throws Exception {
        var catalog = new ToolCatalog(project);
        var ops = new HashMap<String, Operation>();
        catalog.register(ops);
        assertFalse(catalog.enabled("delete_node"));
        JsonObject override = JsonParser.parseString("{\"tool_name\":\"delete_node\",\"enabled\":true}").getAsJsonObject();
        ops.get("set_mcp_tool_enabled").run(override);
        assertTrue(new ToolCatalog(project).enabled("delete_node"));
        ops.get("set_mcp_security_level").run(JsonParser.parseString("{\"level\":\"Strict\"}").getAsJsonObject());
        assertFalse(catalog.enabled("delete_node"));
        assertTrue(catalog.enabled("set_mcp_security_level"));
        assertEquals("tool_disabled", assertThrows(ToolException.class,
                () -> catalog.validate("delete_node", new JsonObject())).code());
        ops.get("apply_mcp_tool_preset").run(JsonParser.parseString("{\"preset\":\"NoVisuals\"}").getAsJsonObject());
        assertFalse(new ToolCatalog(project).enabled("screenshot"));
        assertTrue(catalog.enabled("get_scene_tree"));
        assertThrows(IllegalStateException.class, () -> catalog.verifyRoutes(ops));
    }

    @Test void rejectsInvalidArgumentsAndAppliesDeclaredDefaults() throws Exception {
        var catalog = new ToolCatalog(project);
        var normalized = catalog.validate("get_scene_tree", new JsonObject());
        assertTrue(normalized.has("depth"));
        for (String invalid : new String[]{"{\"bad\":0}", "{\"depth\":true}", "{\"depth\":2147483648}"}) {
            assertEquals("invalid_argument", assertThrows(ToolException.class, () ->
                    catalog.validate("get_scene_tree", JsonParser.parseString(invalid).getAsJsonObject())).code());
        }
    }
}
