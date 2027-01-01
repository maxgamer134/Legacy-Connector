package legacyconnector.v1_6_4.facade.net.minecraft.item.crafting;

import java.util.List;
import legacyconnector.v1_6_4.net.minecraft.util.Ids;

/** Facade of the 1.7.10 shim's {@code CraftingManager} for older mods: the recipes of the things their game had. See {@code Hierarchy.facadeOf}. */
public final class CraftingManager {
    private CraftingManager() {}

    /** {@code getRecipeList()}: the same list, with nothing in the places of recipes the mod's release did not have yet while mods load. */
    @SuppressWarnings("rawtypes")
    public static List mcc$legacy$getRecipeList(legacyconnector.v1_7_10.net.minecraft.item.crafting.CraftingManager self) {
        String space = Ids.lacking();
        return space == null ? self.getRecipeList() : self.mcc$recipeList(Ids.newest(space), Ids.beforeSpecialRecipes(Ids.sourceVersionOnStack()), () -> Ids.leavesOut(space), stack -> Ids.lacks(space, stack));
    }
}
