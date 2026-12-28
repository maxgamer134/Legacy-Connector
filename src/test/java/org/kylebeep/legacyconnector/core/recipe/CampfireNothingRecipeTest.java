package org.kylebeep.legacyconnector.core.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

class CampfireNothingRecipeTest {
    @Test
    void anItemIsUsedUp() {
        GameForTests.boot();
        var json = JsonParser.parseString("{\"ingredient\":{\"item\":\"minecraft:stick\"},\"experience\":0.5,\"cookingtime\":40}").getAsJsonObject();
        var recipe = CampfireNothingRecipe.CODEC.codec().parse(JsonOps.INSTANCE, json).getOrThrow();
        assertEquals(RecipeType.CAMPFIRE_COOKING, recipe.getType());
        assertEquals(40, recipe.cookingTime());
        var input = new SingleRecipeInput(new ItemStack(Items.STICK));
        assertTrue(recipe.matches(input, null));
        assertTrue(recipe.assemble(input, net.minecraft.core.RegistryAccess.EMPTY).isEmpty());
    }
}
