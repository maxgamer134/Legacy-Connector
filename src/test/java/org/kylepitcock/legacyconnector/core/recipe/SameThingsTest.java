package org.kylepitcock.legacyconnector.core.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SameThingsTest {
    private static final Map<String, String> TAGS = Map.of("moda:tomato", "legacyconnector:same/food/tomato", "minecraft:apple", "legacyconnector:same/food/apple");

    private static JsonObject json(String s) {
        return JsonParser.parseString(s).getAsJsonObject();
    }

    @Test
    void normalizesCaseSpacesAndPunctuation() {
        assertEquals("bambooshoot", SameThings.normalize("Bamboo Shoot"));
        assertEquals("bambooshoot", SameThings.normalize("bamboo-shoot"));
        assertEquals("salt&pepper".replace("&", "and"), SameThings.normalize("Salt & Pepper"));
    }

    @Test
    void widensShapedKeysShapelessListsAndSmeltingButNeverTheResult() {
        JsonObject shaped = json("{\"type\":\"minecraft:crafting_shaped\",\"key\":{\"T\":{\"item\":\"moda:tomato\"},\"S\":{\"item\":\"minecraft:stick\"}},"
                + "\"result\":{\"id\":\"moda:tomato\"}}");
        assertTrue(SameThings.widen(shaped, TAGS));
        assertEquals("legacyconnector:same/food/tomato", shaped.getAsJsonObject("key").getAsJsonObject("T").get("tag").getAsString());
        assertEquals("minecraft:stick", shaped.getAsJsonObject("key").getAsJsonObject("S").get("item").getAsString());
        assertEquals("moda:tomato", shaped.getAsJsonObject("result").get("id").getAsString());

        JsonObject shapeless = json("{\"ingredients\":[{\"item\":\"minecraft:apple\"},[{\"item\":\"moda:tomato\"},{\"item\":\"minecraft:dirt\"}]]}");
        assertTrue(SameThings.widen(shapeless, TAGS));
        assertEquals("legacyconnector:same/food/apple", shapeless.getAsJsonArray("ingredients").get(0).getAsJsonObject().get("tag").getAsString());
        assertEquals("legacyconnector:same/food/tomato",
                shapeless.getAsJsonArray("ingredients").get(1).getAsJsonArray().get(0).getAsJsonObject().get("tag").getAsString());

        JsonObject smelting = json("{\"ingredient\":{\"item\":\"moda:tomato\"},\"result\":{\"id\":\"minecraft:dirt\"}}");
        assertTrue(SameThings.widen(smelting, TAGS));
        assertEquals("legacyconnector:same/food/tomato", smelting.getAsJsonObject("ingredient").get("tag").getAsString());
    }

    @Test
    void leavesSubtypeIngredientsAndUngroupedItemsAlone() {
        JsonObject withComponents = json("{\"ingredient\":{\"type\":\"neoforge:components\",\"items\":\"moda:tomato\",\"components\":{\"legacyconnector:legacy_meta\":3}}}");
        assertFalse(SameThings.widen(withComponents, TAGS));
        JsonObject other = json("{\"ingredients\":[{\"item\":\"minecraft:stick\"},{\"tag\":\"c:ingots/iron\"}]}");
        assertFalse(SameThings.widen(other, TAGS));
    }

    @Test
    void widensCompoundChildren() {
        JsonObject compound = json("{\"ingredient\":{\"type\":\"neoforge:compound\",\"children\":[{\"item\":\"moda:tomato\"},{\"item\":\"minecraft:stick\"}]}}");
        assertTrue(SameThings.widen(compound, TAGS));
        assertEquals("legacyconnector:same/food/tomato",
                compound.getAsJsonObject("ingredient").getAsJsonArray("children").get(0).getAsJsonObject().get("tag").getAsString());
    }
}
