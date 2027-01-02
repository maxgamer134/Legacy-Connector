package org.kylebeep.legacyconnector.core.recipe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.world.item.crafting.ShapedRecipePattern;

/**
 * Whether a legacy recipe written as data has a form the game reads. The old games took a recipe of any size into their list, and one wider than the
 * crafting grid, or with more ingredients than it has cells, never matched; written as data it is a parsing error at every load, so it is not written.
 */
public final class CraftingSize {
    private CraftingSize() {}

    public static boolean fits(JsonObject recipe) {
        return fits(recipe, ShapedRecipePattern.getMaxWidth(), ShapedRecipePattern.getMaxHeight());
    }

    static boolean fits(JsonObject recipe, int width, int height) {
        if (recipe.get("pattern") instanceof JsonArray rows) {
            if (rows.size() > height) return false;
            for (var row : rows) if (row.getAsString().length() > width) return false;
            return true;
        }
        var type = recipe.get("type");
        return !(recipe.get("ingredients") instanceof JsonArray in) || type == null || !type.getAsString().contains("shapeless") || in.size() <= width * height;
    }
}
