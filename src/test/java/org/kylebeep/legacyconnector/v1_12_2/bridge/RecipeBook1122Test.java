package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe;
import legacyconnector.v1_12_2.net.minecraft.stats.RecipeBook;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A recipe a 1.12.2 mod made in code is another name in the game's recipe manager ("mod:a/b" is "mod:a_b_code"); the recipe book knows it by the mod's. */
class RecipeBook1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static IRecipe recipe(String path) {
        var out = new ShapedOreRecipe((ResourceLocation) null, new ItemStack(Items.DIAMOND), "I", 'I', Items.IRON_INGOT);
        out.setRegistryName(new ResourceLocation("booktest", path));
        return out;
    }

    private static RecipeHolder<?> holder(String path) {
        return new RecipeHolder<>(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("booktest", path),
                new ShapelessRecipe("", CraftingBookCategory.MISC, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND), net.minecraft.core.NonNullList.create()));
    }

    @Test
    void theGamesRecipeOfOneMadeInCodeIsFound() {
        var manager = new RecipeManager(RegistryAccess.EMPTY);
        var code = holder("parts_gear_code");
        var file = holder("parts/file");
        manager.replaceRecipes(List.of(code, file));
        assertEquals(code, RecipeViews1122.holder(manager, recipe("parts/gear")));
        assertEquals(file, RecipeViews1122.holder(manager, recipe("parts/file")), "one of the mod's files keeps its name");
        assertNull(RecipeViews1122.holder(manager, recipe("parts/other")));
        assertNull(RecipeViews1122.holder(manager, null));
        assertEquals(List.of(file, code), RecipeViews1122.holders(manager, java.util.Arrays.asList(recipe("parts/file"), null, recipe("parts/other"), recipe("parts/gear"))));
    }

    @Test
    void anUnlockedRecipeMadeInCodeIsUnlocked() {
        var modern = new net.minecraft.stats.RecipeBook();
        var book = RecipeBook.mcc$of(modern);
        IRecipe gear = recipe("parts/gear"), file = recipe("parts/file");
        assertFalse(book.isUnlocked(gear));
        modern.add(holder("parts_gear_code"));
        assertTrue(book.isUnlocked(gear));
        assertFalse(book.isUnlocked(file));
        modern.add(holder("parts/file"));
        assertTrue(book.isUnlocked(file));
        assertFalse(book.isUnlocked(null));
    }
}
