package org.kylebeep.legacyconnector.core.recipe;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.core.data.CompatComponents;

/**
 * A metadata value an old item does not list has no modern item of its own: its stack is the first kind's item with the number beside it. An ingredient
 * names items and would take it for that first kind (a pack's wood without a recipe made the first wood's drawers), where the old recipe compared the
 * numbers. So the recipe a translated one was made from is asked as well, for such stacks alone.
 */
public final class UnlistedKinds {
    private static final int ANY = Short.MAX_VALUE;

    private record Ids(Object table, Map<Recipe<?>, ResourceLocation> of) {}

    private static final Map<RecipeManager, Ids> IDS = new WeakHashMap<>();

    private UnlistedKinds() {}

    /** Whether the stack carries its old metadata beside an item that stands for another one. */
    public static boolean carried(ItemStack stack) {
        if (stack.isEmpty()) return false;
        Integer meta = stack.get(CompatComponents.legacyMeta());
        return meta != null && meta != ANY;
    }

    /** Whether the old recipe refuses a grid the ingredients of {@code recipe} took. */
    public static boolean refused(Recipe<?> recipe, CraftingInput input, Level level) {
        boolean any = false;
        for (int i = 0; i < input.size() && !any; i++) any = carried(input.getItem(i));
        ResourceLocation id = any ? idOf(recipe, level) : null;
        if (id == null) return false;
        Boolean takes = org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyCraftingRecipe.oldTakes(id, input, level);
        if (takes == null) takes = org.kylebeep.legacyconnector.v1_12_2.adapter.LegacyRecipes1122.oldTakes(id, input, level);
        return takes != null && !takes;
    }

    /** The same for a furnace. */
    public static boolean refused(Recipe<?> recipe, SingleRecipeInput input, Level level) {
        ResourceLocation id = carried(input.item()) ? idOf(recipe, level) : null;
        if (id == null) return false;
        Boolean takes = org.kylebeep.legacyconnector.v1_7_10.bridge.RecipeBridge.oldSmelts(id, input.item());
        if (takes == null) takes = org.kylebeep.legacyconnector.v1_12_2.bridge.RecipeBridge1122.oldSmelts(id, input.item());
        return takes != null && !takes;
    }

    private static ResourceLocation idOf(Recipe<?> recipe, Level level) {
        RecipeManager manager = level == null ? null : level.getRecipeManager();
        if (manager == null) return null;
        synchronized (IDS) {
            Ids known = IDS.get(manager);
            if (known == null || known.table != manager.byName) {
                Map<Recipe<?>, ResourceLocation> of = new IdentityHashMap<>();
                manager.byName.forEach((id, holder) -> of.put(holder.value(), id));
                IDS.put(manager, known = new Ids(manager.byName, of));
            }
            return known.of.get(recipe);
        }
    }
}
