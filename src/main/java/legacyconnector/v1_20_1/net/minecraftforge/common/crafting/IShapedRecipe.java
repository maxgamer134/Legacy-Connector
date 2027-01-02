package legacyconnector.v1_20_1.net.minecraftforge.common.crafting;

import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeInput;

/** Forge 1.20.1's marker for shaped recipes (recipe viewers read the size); NeoForge 1.21.1 reads {@code ShapedRecipe} directly. */
public interface IShapedRecipe<T extends RecipeInput> extends Recipe<T> {
    /*
     * Forge 1.20.1 named these getRecipeWidth/Height, NeoForge 20.4 getWidth/Height (ShapedRecipe's own names in 1.21.1). A mod's recipe declares one of the
     * two pairs, and each answers through the other.
     */
    default int getRecipeWidth() {
        return getWidth();
    }

    default int getRecipeHeight() {
        return getHeight();
    }

    default int getWidth() {
        return getRecipeWidth();
    }

    default int getHeight() {
        return getRecipeHeight();
    }
}
