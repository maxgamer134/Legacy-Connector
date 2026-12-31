package testmod164;

import java.util.List;
import java.util.function.Function;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.CraftingManager;

/** Asks for the recipe list as a mod's class does; a test loads it once for each release. */
public class RecipeListCaller implements Function<CraftingManager, List<?>> {
    @Override
    public List<?> apply(CraftingManager manager) {
        return manager.getRecipeList();
    }
}
