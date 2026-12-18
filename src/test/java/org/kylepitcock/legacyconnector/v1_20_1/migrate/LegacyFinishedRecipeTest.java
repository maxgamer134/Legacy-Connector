package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.google.gson.JsonObject;
import net.minecraft.world.item.crafting.RecipeSerializer;
import org.junit.jupiter.api.Test;

/** 1.20.1's FinishedRecipe.serializeRecipe(): the serializer's id as "type", then the recipe's own data (GTCEu parses these back at run time). */
class LegacyFinishedRecipeTest {
    @org.junit.jupiter.api.BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void serializeRecipeWritesTheTypeAndTheRecipesData() {
        LegacyFinishedRecipe recipe = new LegacyFinishedRecipe() {
            @Override
            public RecipeSerializer<?> getType() {
                return RecipeSerializer.SHAPELESS_RECIPE;
            }

            @Override
            public void serializeRecipeData(JsonObject json) {
                json.addProperty("duration", 20);
            }
        };
        JsonObject json = recipe.serializeRecipe();
        assertEquals("minecraft:crafting_shapeless", json.get("type").getAsString());
        assertEquals(20, json.get("duration").getAsInt());
    }

    @Test
    void noSerializerWritesOnlyTheData() {
        LegacyFinishedRecipe recipe = new LegacyFinishedRecipe() {
            @Override
            public void serializeRecipeData(JsonObject json) {
                json.addProperty("x", 1);
            }
        };
        JsonObject json = recipe.serializeRecipe();
        assertFalse(json.has("type"));
        assertEquals(1, json.get("x").getAsInt());
    }
}
