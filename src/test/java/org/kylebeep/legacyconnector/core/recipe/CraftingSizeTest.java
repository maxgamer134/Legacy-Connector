package org.kylebeep.legacyconnector.core.recipe;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

class CraftingSizeTest {
    private static boolean fits(String json) {
        return CraftingSize.fits(JsonParser.parseString(json).getAsJsonObject(), 3, 3);
    }

    @Test
    void aRecipeTheGridCannotHoldIsNotWritten() {
        assertFalse(fits("{\"type\":\"minecraft:crafting_shaped\",\"pattern\":[\"AAAA\"]}"));
        assertFalse(fits("{\"type\":\"minecraft:crafting_shaped\",\"pattern\":[\"A\",\"A\",\"A\",\"A\"]}"));
        assertFalse(fits("{\"type\":\"minecraft:crafting_shapeless\",\"ingredients\":[1,2,3,4,5,6,7,8,9,10]}"));
    }

    @Test
    void theRestIs() {
        assertTrue(fits("{\"type\":\"minecraft:crafting_shaped\",\"pattern\":[\"AAA\",\"AAA\",\"AAA\"]}"));
        assertTrue(fits("{\"type\":\"minecraft:crafting_shapeless\",\"ingredients\":[1,2,3,4,5,6,7,8,9]}"));
        assertTrue(fits("{\"type\":\"mod:machine\",\"ingredients\":[1,2,3,4,5,6,7,8,9,10]}"), "another kind of recipe has its own limits");
    }
}
