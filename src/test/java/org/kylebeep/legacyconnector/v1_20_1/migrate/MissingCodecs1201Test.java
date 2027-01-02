package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

class MissingCodecs1201Test {
    @Test
    void aMissingCodecBuildsIntoAModsCodecAndFailsOnlyWhenUsed() {
        var field = MissingCodecs1201.codec("net/minecraft/world/item/crafting/CraftingRecipeCodecs.ITEMSTACK_OBJECT_CODEC").fieldOf("result");
        var result = field.codec().parse(JsonOps.INSTANCE, new JsonObject());
        assertTrue(result.error().isPresent());
        assertNotNull(MissingCodecs1201.mapCodec("a.B").codec());
        assertNotNull(MissingCodecs1201.streamCodec("a.C"));
    }
}
