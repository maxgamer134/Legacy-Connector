package org.kylebeep.legacyconnector.loader.resource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

/** The keys 1.20.1's predicates were read by, converted for a mod's own reader. */
class LegacyPredicate1201Test {
    private static JsonObject converted(String kind, String json) {
        return JsonParser.parseString(DataConverter1201.legacyPredicate(kind, json)).getAsJsonObject();
    }

    private static void same(String expected, String kind, String json) {
        assertEquals(JsonParser.parseString(expected), JsonParser.parseString(DataConverter1201.legacyPredicate(kind, json)));
    }

    @Test
    void anItemsTagIsKept() {
        same("{\"items\":\"#kaleidoscope_cookery:kitchen_knife\"}", "item", "{\"tag\":\"kaleidoscope_cookery:kitchen_knife\"}");
        same("{\"predicates\":{\"minecraft:damage\":{\"durability\":{\"min\":1}}}}", "item", "{\"durability\":{\"min\":1}}");
        JsonObject own = converted("item", "{\"nbt\":\"{mymod:1}\"}");
        assertFalse(own.has("nbt"));
        assertTrue(own.getAsJsonObject("predicates").has("minecraft:custom_data"));
    }

    @Test
    void theItemsAnEntityWearsToo() {
        same("{\"type\":\"minecraft:pig\",\"equipment\":{\"mainhand\":{\"items\":\"#test:knives\"}}}", "entity",
                "{\"type\":\"minecraft:pig\",\"equipment\":{\"mainhand\":{\"tag\":\"test:knives\"}}}");
        same("{\"source_entity\":{\"equipment\":{\"mainhand\":{\"items\":\"#test:knives\"}}}}", "damage",
                "{\"source_entity\":{\"equipment\":{\"mainhand\":{\"tag\":\"test:knives\"}}}}");
        same("[{\"condition\":\"minecraft:entity_properties\",\"entity\":\"this\",\"predicate\":{\"equipment\":{\"mainhand\":{\"items\":\"#test:knives\"}}}}]", "entity",
                "[{\"condition\":\"minecraft:entity_properties\",\"entity\":\"this\",\"predicate\":{\"equipment\":{\"mainhand\":{\"tag\":\"test:knives\"}}}}]");
    }

    @Test
    void aPlaceAndItsBlock() {
        same("{\"biomes\":\"minecraft:plains\",\"block\":{\"blocks\":\"#test:stoves\"}}", "location",
                "{\"biome\":\"minecraft:plains\",\"block\":{\"tag\":\"test:stoves\"}}");
        same("{\"blocks\":\"#test:stoves\"}", "block", "{\"tag\":\"test:stoves\"}");
    }

    @Test
    void forgesTagsHaveTheirPresentNames() {
        same("{\"blocks\":\"#c:stones\"}", "block", "{\"tag\":\"forge:stone\"}");
        same("{\"block\":{\"blocks\":\"#c:stones\"}}", "location", "{\"block\":{\"tag\":\"forge:stone\"}}");
        same("{\"fluid\":{\"fluids\":\"" + DataConverter1201.mapTag("#forge:milk") + "\"}}", "location", "{\"fluid\":{\"tag\":\"forge:milk\"}}");
        same("{\"type\":\"" + DataConverter1201.mapTag("#forge:bosses") + "\",\"location\":{\"block\":{\"blocks\":\"#c:stones\"}}}", "entity",
                "{\"type\":\"#forge:bosses\",\"location\":{\"block\":{\"tag\":\"forge:stone\"}}}");
        assertFalse(DataConverter1201.legacyPredicate("damage", "{\"source_entity\":{\"type\":\"#forge:bosses\"}}").contains("forge:"));
        same("{\"blocks\":\"#minecraft:logs\"}", "block", "{\"tag\":\"minecraft:logs\"}");
    }

    @Test
    void theNewShapeIsUnchanged() {
        String item = "{\"items\":[\"minecraft:stick\"],\"count\":{\"min\":2}}";
        same(item, "item", item);
        same("{\"items\":\"#c:tools\"}", "item", "{\"items\":\"#c:tools\"}");
        same("{\"blocks\":\"#test:stoves\"}", "block", "{\"blocks\":\"#test:stoves\"}");
    }
}
