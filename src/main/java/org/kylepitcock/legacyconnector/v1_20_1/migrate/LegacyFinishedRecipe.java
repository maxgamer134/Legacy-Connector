package org.kylepitcock.legacyconnector.v1_20_1.migrate;

/**
 * Stands in for {@code net.minecraft.data.recipes.FinishedRecipe} (1.20.1), the data generator's recipe output. Data generation does not run, but mods
 * also build recipes with it at run time and read them back as JSON (GTCEu's KubeJS integration parses each recipe its builders save), so
 * {@link #serializeRecipe()} is 1.20.1's: the serializer's id as {@code type}, then the recipe's own {@link #serializeRecipeData}.
 */
public interface LegacyFinishedRecipe {
    default com.google.gson.JsonObject serializeRecipe() {
        com.google.gson.JsonObject json = new com.google.gson.JsonObject();
        net.minecraft.world.item.crafting.RecipeSerializer<?> type = getType();
        net.minecraft.resources.ResourceLocation typeId = type == null ? null : net.minecraft.core.registries.BuiltInRegistries.RECIPE_SERIALIZER.getKey(type);
        if (typeId != null) json.addProperty("type", typeId.toString());
        serializeRecipeData(json);
        return json;
    }

    default void serializeRecipeData(com.google.gson.JsonObject json) {}

    default net.minecraft.resources.ResourceLocation id() {
        return null;
    }

    /** The other members of the 1.20.1 interface a data generator reads; their defaults only keep callers linking. */
    default net.minecraft.resources.ResourceLocation getId() {
        return id();
    }

    default net.minecraft.world.item.crafting.RecipeSerializer<?> getType() {
        return null;
    }

    default com.google.gson.JsonObject serializeAdvancement() {
        return null;
    }

    default net.minecraft.resources.ResourceLocation getAdvancementId() {
        return null;
    }
}
