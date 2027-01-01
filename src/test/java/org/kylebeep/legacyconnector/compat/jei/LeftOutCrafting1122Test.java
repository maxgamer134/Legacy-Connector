package org.kylebeep.legacyconnector.compat.jei;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredients;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeWrapper;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.VanillaRecipeCategoryUid;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.ShapelessRecipes;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.FireworkRocketRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A mod's crafting recipe of its own class, which the game holds as a special recipe, is still given to the viewer (#732, the mummy bait). */
public class LeftOutCrafting1122Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        Jei1122HostTest.game();
    }

    static final class Own extends ShapelessRecipes {
        Own(String path) {
            super("", legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY, legacyconnector.v1_12_2.net.minecraft.util.NonNullList.create());
            setRegistryName(new ResourceLocation("mod", path));
        }
    }

    static final class Wrapped implements IRecipeWrapper {
        @Override
        public void getIngredients(IIngredients ingredients) {
        }
    }

    @Test
    void onlyTheRecipesTheViewerDoesNotListAreAdded() {
        var host = new Jei1122HostTest.Host();
        var wrapped = new Wrapped();
        host.registry.handleRecipes(Own.class, r -> wrapped, VanillaRecipeCategoryUid.CRAFTING);
        var manager = new RecipeManager(RegistryAccess.EMPTY);
        manager.replaceRecipes(List.of(new RecipeHolder<>(net.minecraft.resources.ResourceLocation.parse("mod:bait_code"),
                new FireworkRocketRecipe(CraftingBookCategory.MISC))));
        // the second has no recipe in the game: a data pack took it away
        List<IRecipe> recipes = List.of(new Own("bait"), new Own("removed"));
        var shown = host.leftOutCrafting(recipes, manager);
        assertEquals(1, shown.size());
        assertSame(wrapped, shown.get(0));
    }
}
