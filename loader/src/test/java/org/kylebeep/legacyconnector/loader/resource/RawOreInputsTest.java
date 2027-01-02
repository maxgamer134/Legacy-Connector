package org.kylebeep.legacyconnector.loader.resource;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 1.17 made iron ore drop raw iron: the recipes of older mods take it where they took the ore, and nothing else changes. */
class RawOreInputsTest {
    private static final String RECIPE = """
            {"type":"somemod:crushing","input":{"tag":"forge:ores/iron"},"output":{"tag":"forge:ores/iron"},
             "conditions":[{"type":"forge:not","value":{"type":"forge:tag_empty","tag":"forge:ores/gold"}}]}""";

    private static JsonObject converted(boolean before117) {
        var out = DataConverter1201.convertJar(Map.of("data/somemod/recipes/crush.json", RECIPE.getBytes(StandardCharsets.UTF_8)),
                new DataConverter1201.Stats(), before117);
        return JsonParser.parseString(new String(out.get("data/somemod/recipe/crush.json"), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static String tag(JsonObject o, String key) {
        return o.getAsJsonObject(key).get("tag").getAsString();
    }

    @Test
    void anOlderRecipeTakesTheRawMetalToo() {
        JsonObject o = converted(true);
        assertEquals("legacyconnector:old_ores/iron", tag(o, "input"));
        assertEquals("c:ores/iron", tag(o, "output"));
        assertEquals(false, o.get("neoforge:conditions").toString().contains("old_ores"));
    }

    @Test
    void aNewerRecipeKeepsTheOreTag() {
        assertEquals("c:ores/iron", tag(converted(false), "input"));
    }
}
