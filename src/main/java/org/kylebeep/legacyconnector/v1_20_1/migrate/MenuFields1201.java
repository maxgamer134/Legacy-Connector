package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SmithingRecipe;

/**
 * Menu fields whose type 1.21.1 changed, for mods' mixins that {@code @Shadow} them ({@code $get$} rows of {@code mc-calls.tsv}). 1.20.1's
 * {@code SmithingMenu.selectedRecipe} was the recipe; 1.21.1 keeps a {@code RecipeHolder} of it, so a shadow of the old type reads the holder's recipe.
 */
public final class MenuFields1201 {
    private MenuFields1201() {
    }

    private static final VarHandle SELECTED_RECIPE = handle();

    private static VarHandle handle() {
        try {
            return MethodHandles.privateLookupIn(SmithingMenu.class, MethodHandles.lookup()).findVarHandle(SmithingMenu.class, "selectedRecipe", RecipeHolder.class);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static final VarHandle LEVEL = levelHandle();

    private static VarHandle levelHandle() {
        try {
            return MethodHandles.privateLookupIn(SmithingMenu.class, MethodHandles.lookup()).findVarHandle(SmithingMenu.class, "level",
                    net.minecraft.world.level.Level.class);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /**
     * A write of 1.20.1 {@code SmithingMenu.selectedRecipe} (Polymorph puts the player's chosen recipe there before the result is made): the recipe's
     * holder from the menu's recipe manager, or a holder of its own when the manager does not list it.
     */
    @SuppressWarnings("unchecked")
    public static void setSelectedRecipe(SmithingMenu menu, net.minecraft.world.item.crafting.SmithingRecipe recipe) {
        if (menu == null || SELECTED_RECIPE == null) return;
        if (recipe == null) {
            SELECTED_RECIPE.set(menu, (RecipeHolder<?>) null);
            return;
        }
        RecipeHolder<?> found = null;
        Object level = LEVEL == null ? null : LEVEL.get(menu);
        if (level instanceof net.minecraft.world.level.Level l) {
            for (RecipeHolder<?> holder : l.getRecipeManager().getAllRecipesFor(net.minecraft.world.item.crafting.RecipeType.SMITHING)) {
                if (holder.value() == recipe) {
                    found = holder;
                    break;
                }
            }
        }
        if (found == null) found = new RecipeHolder<>(net.minecraft.resources.Identifier.fromNamespaceAndPath("legacyconnector", "selected_smithing"), recipe);
        SELECTED_RECIPE.set(menu, found);
    }

    /** The recipe the smithing menu shows a result of (1.20.1 {@code SmithingMenu.selectedRecipe}), null when none. */
    public static SmithingRecipe selectedRecipe(SmithingMenu menu) {
        if (menu == null || SELECTED_RECIPE == null) return null;
        return SELECTED_RECIPE.get(menu) instanceof RecipeHolder<?> holder && holder.value() instanceof SmithingRecipe recipe ? recipe : null;
    }

    /**
     * The recipe the smithing menu makes: what a mod wrote to the field after {@code first} was put there, else the method's own local (which a mod of
     * 1.20.1 changes instead). See {@code SmithingMenuSelectedRecipeLegacyMixin}. Without {@code first} the layer put
     * nothing into the field (another mod picks the recipe its own way): what is there is the last recipe made, not a mod's choice.
     */
    public static <T> T chosen(T local, T field, Object first) {
        return first != null && field != null && field != first ? field : local;
    }
}
