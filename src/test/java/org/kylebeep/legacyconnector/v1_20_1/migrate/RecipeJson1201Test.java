package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.serialization.DataResult;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.neoforged.neoforge.common.conditions.WithConditions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What a 1.20.1 mod's hook of {@code RecipeManager.fromJson} answers goes on to the game. */
class RecipeJson1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static Recipe<?> recipe() {
        return new ShapelessRecipe("", CraftingBookCategory.MISC, ItemStack.EMPTY, NonNullList.create());
    }

    private static DataResult<?> read(Recipe<?> recipe) {
        return DataResult.success(Optional.of(new WithConditions<Object>(List.of(), recipe)));
    }

    @Test
    void aRecipeTheHookDropsIsLeftOut() {
        assertEquals(Optional.empty(), RecipeJson1201.answered(read(recipe()), r -> null).result().orElseThrow());
    }

    @Test
    void theHooksRecipeTakesThePlaceOfTheOneRead() {
        Recipe<?> first = recipe(), own = recipe();
        var answer = (Optional<?>) RecipeJson1201.answered(read(first), r -> {
            assertSame(first, r);
            return own;
        }).result().orElseThrow();
        assertSame(own, ((WithConditions<?>) answer.orElseThrow()).carrier());
    }

    @Test
    void oneAlreadyLeftOutIsNotAsked() {
        DataResult<?> none = DataResult.success(Optional.empty());
        assertEquals(Optional.empty(), RecipeJson1201.answered(none, r -> {
            throw new AssertionError("asked");
        }).result().orElseThrow());
    }

    /** The Midnight asks the recipe it is handed for its id: a null there ended the server. */
    @Test
    void aRecipeBeingReadKnowsItsFilesId() {
        var id = net.minecraft.resources.ResourceLocation.parse("minecraft:chest");
        Recipe<?> read = recipe();
        assertEquals(id, RecipeCompat.parsingRecipe(id, () -> RecipeCompat.getId(read)));
    }
}
