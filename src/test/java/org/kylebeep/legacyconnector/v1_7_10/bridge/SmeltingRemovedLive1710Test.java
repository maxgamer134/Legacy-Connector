package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.7.10's furnaces read the very smelting map: an entry a mod takes out while a world runs is gone at once, though the game's recipe is still there. */
class SmeltingRemovedLive1710Test {
    private static Object serverBefore;
    private static BlocksLevel level;

    private static java.lang.reflect.Field field(Class<?> owner, String name) throws ReflectiveOperationException {
        var f = owner.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    @BeforeAll
    static void world() throws ReflectiveOperationException {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        level = BlocksLevel.of(Map.of()).withServer();
        var server = level.getServer();
        Allocated.set(server, MinecraftServer.class, "levels", Map.of(net.minecraft.world.level.Level.OVERWORLD, level));
        var current = field(net.neoforged.neoforge.server.ServerLifecycleHooks.class, "currentServer");
        serverBefore = current.get(null);
        current.set(null, server);
    }

    @AfterAll
    static void noWorld() throws ReflectiveOperationException {
        field(net.neoforged.neoforge.server.ServerLifecycleHooks.class, "currentServer").set(null, serverBefore);
    }

    private static void recipes(ResourceLocation id, net.minecraft.world.item.Item in, net.minecraft.world.item.Item out) {
        level.recipes = new RecipeManager(RegistryAccess.EMPTY);
        level.recipes.replaceRecipes(List.of(new RecipeHolder<>(id, new SmeltingRecipe("", CookingBookCategory.MISC, Ingredient.of(in),
                new net.minecraft.world.item.ItemStack(out), 0.1F, 200))));
    }

    @Test
    void aVanillaEntry() {
        recipes(ResourceLocation.withDefaultNamespace("glass"), net.minecraft.world.item.Items.SAND, net.minecraft.world.item.Items.GLASS);
        var furnace = FurnaceRecipes.smelting();
        ItemStack sand = new ItemStack(Blocks.sand);
        assertEquals(Item.getItemFromBlock(Blocks.glass), furnace.getSmeltingResult(sand).getItem());
        @SuppressWarnings("unchecked") Map<Object, Object> list = furnace.getSmeltingList();
        Object key = list.keySet().stream().filter(k -> ((ItemStack) k).getItem() == sand.getItem()).findFirst().orElseThrow();
        Object glass = list.remove(key);
        try {
            assertNull(furnace.getSmeltingResult(sand));
        } finally {
            list.put(key, glass);
        }
        assertNotNull(furnace.getSmeltingResult(sand), "put back, it smelts again");
    }

    @Test
    void aModsEntry() throws ReflectiveOperationException {
        var furnace = FurnaceRecipes.smelting();
        ItemStack in = new ItemStack(Items.saddle), out = new ItemStack(Items.leather);
        @SuppressWarnings("unchecked") var registered = (List<Object>) field(RecipeBridge.class, "RECIPES").get(null);
        var before = List.copyOf(registered);
        var specs = field(RecipeBridge.class, "specOf");
        Object specsBefore = specs.get(null);
        try {
            furnace.addSmeltingRecipe(in, out, 0.1F);
            // as the generated pack leaves it
            var id = ResourceLocation.fromNamespaceAndPath("smeltinglive", "leather");
            specs.set(null, Map.of(id, registered.get(registered.size() - 1)));
            recipes(id, net.minecraft.world.item.Items.SADDLE, net.minecraft.world.item.Items.LEATHER);
            assertEquals(Items.leather, furnace.getSmeltingResult(new ItemStack(Items.saddle)).getItem());
            furnace.getSmeltingList().remove(in);
            assertNull(furnace.getSmeltingResult(new ItemStack(Items.saddle)));
        } finally {
            furnace.getSmeltingList().remove(in);
            registered.retainAll(before);
            specs.set(null, specsBefore);
        }
    }
}
