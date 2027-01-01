package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundUpdateRecipesPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A 1.20.1 mod fills the game's recipe packet with recipes; 1.21.1 sends recipe holders. */
class RecipePacket1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static ShapelessRecipe recipe(String id, ItemStack result) {
        ShapelessRecipe recipe = new ShapelessRecipe("", CraftingBookCategory.MISC, result, NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.STICK)));
        RecipeCompat.rememberId(recipe, ResourceLocation.parse(id));
        return recipe;
    }

    @Test
    void aPacketOfRecipesIsSentWithTheirIds() {
        ShapelessRecipe one = recipe("a:one", new ItemStack(Items.APPLE)), two = recipe("a:two", new ItemStack(Items.BOWL));
        RecipeHolder<?> held = new RecipeHolder<>(ResourceLocation.parse("a:held"), two);
        ClientboundUpdateRecipesPacket packet = RecipeCompat.updateRecipes(List.of(one, two, held));
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        ClientboundUpdateRecipesPacket.STREAM_CODEC.encode(buf, packet);
        ClientboundUpdateRecipesPacket read = ClientboundUpdateRecipesPacket.STREAM_CODEC.decode(buf);
        assertEquals(List.of("a:one", "a:two", "a:held"), read.getRecipes().stream().map(h -> h.id().toString()).toList());
        assertSame(one, RecipeCompat.updatedRecipes(packet).get(0));
        assertEquals("a:one", RecipeCompat.getId(RecipeCompat.updatedRecipes(read).get(0)).toString(), "the client's mod asks the recipe for its id");
    }
}
