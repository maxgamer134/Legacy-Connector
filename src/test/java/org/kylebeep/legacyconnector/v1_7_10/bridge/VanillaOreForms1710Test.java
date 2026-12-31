package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.inventory.InventoryCrafting;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.IRecipe;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.ShapedRecipes;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.ShapelessRecipes;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.ShapedOreRecipe;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.ShapelessOreRecipe;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The game's recipes in CraftingManager's list have the classes and inputs Forge 1.7.10's {@code initVanillaEntries} left there. */
class VanillaOreForms1710Test {
    @BeforeAll
    static void boot() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static List<IRecipe> making(Item item) {
        List<IRecipe> out = VanillaRecipes1710.views().stream().filter(r -> r.getRecipeOutput().getItem() == item).toList();
        assertFalse(out.isEmpty(), "no recipe for " + item);
        return out;
    }

    private static IRecipe one(Item item) {
        return making(item).get(0);
    }

    private static boolean lists(Object cell, Item item, int damage) {
        return cell instanceof List<?> l && l.stream().anyMatch(o -> o instanceof ItemStack s && s.getItem() == item && s.getItemDamage() == damage);
    }

    @Test
    void theChestTakesTheOreListOfPlanks() {
        ShapedOreRecipe chest = assertInstanceOf(ShapedOreRecipe.class, one(Item.getItemFromBlock(Blocks.chest)));
        assertEquals(9, chest.getInput().length);
        for (int i = 0; i < 9; i++) {
            if (i == 4) assertEquals(null, chest.getInput()[i]);
            else assertTrue(lists(chest.getInput()[i], Item.getItemFromBlock(Blocks.planks), 32767), "cell " + i);
        }
        InventoryCrafting grid = new InventoryCrafting(null, 3, 3);
        for (int i = 0; i < 9; i++) if (i != 4) grid.setInventorySlotContents(i, new ItemStack(Blocks.planks, 1, i % 6));
        assertTrue(chest.matches(grid, null));
        grid.setInventorySlotContents(4, new ItemStack(Items.stick));
        assertFalse(chest.matches(grid, null));
    }

    @Test
    void theGamesNewWoodsStillMatch() {
        ItemStack cherry = ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CHERRY_PLANKS));
        InventoryCrafting grid = new InventoryCrafting(null, 3, 3);
        for (int i = 0; i < 9; i++) if (i != 4) grid.setInventorySlotContents(i, cherry.copy());
        assertTrue(one(Item.getItemFromBlock(Blocks.chest)).matches(grid, null));
    }

    @Test
    void aMixedRecipeKeepsItsOtherStacks() {
        ShapedOreRecipe rail = assertInstanceOf(ShapedOreRecipe.class, one(Item.getItemFromBlock(Blocks.golden_rail)));
        int gold = 0, sticks = 0, redstone = 0;
        for (Object cell : rail.getInput()) {
            if (lists(cell, Items.gold_ingot, 0)) gold++;
            if (lists(cell, Items.stick, 0)) sticks++;
            if (lists(cell, Items.redstone, 0)) redstone++;
        }
        assertEquals(List.of(6, 1, 1), List.of(gold, sticks, redstone));

        ShapedOreRecipe bow = assertInstanceOf(ShapedOreRecipe.class, one(Items.bow));
        long strings = java.util.Arrays.stream(bow.getInput()).filter(c -> c instanceof ItemStack s && s.getItem() == Items.string).count();
        assertEquals(3, strings, "string is no ingredient Forge replaced");
    }

    @Test
    void shapelessOnesBecomeShapelessOreRecipes() {
        ShapelessOreRecipe flint = assertInstanceOf(ShapelessOreRecipe.class, one(Items.flint_and_steel));
        assertTrue(flint.getInput().stream().anyMatch(c -> lists(c, Items.iron_ingot, 0)));
        assertTrue(flint.getInput().stream().anyMatch(c -> c instanceof ItemStack s && s.getItem() == Items.flint));
    }

    /** Stairs, stone slabs, glass panes... are excluded; planks from logs, bread and paper have no such ingredient. */
    @Test
    void whatForgeLeftAloneStaysPlain() {
        for (var block : List.of(Blocks.oak_stairs, Blocks.dark_oak_stairs, Blocks.stone_stairs, Blocks.cobblestone_wall, Blocks.glass_pane, Blocks.lapis_block)) {
            for (IRecipe r : making(Item.getItemFromBlock(block))) assertTrue(r instanceof ShapedRecipes || r instanceof ShapelessRecipes, block + ": " + r.getClass());
        }
        for (Item item : List.of(Items.bread, Items.paper, Items.cookie)) assertTrue(one(item) instanceof ShapedRecipes || one(item) instanceof ShapelessRecipes);
        for (IRecipe r : making(Item.getItemFromBlock(Blocks.planks))) assertFalse(r instanceof ShapedOreRecipe || r instanceof ShapelessOreRecipe);
    }

    /** Forge took the replaced recipes out and added the ore recipes at the end: a walk meets the slab of spruce planks before the oak one, which takes any planks. */
    @Test
    void theReplacedOnesStandBehindTheOthers() {
        boolean ore = false;
        for (IRecipe r : VanillaRecipes1710.views()) {
            boolean now = r instanceof ShapedOreRecipe || r instanceof ShapelessOreRecipe;
            assertTrue(now || !ore, "a plain recipe behind an ore recipe: " + r.getRecipeOutput());
            ore = now;
        }
        assertTrue(ore);
        InventoryCrafting grid = new InventoryCrafting(null, 3, 3);
        for (int i = 0; i < 3; i++) grid.setInventorySlotContents(i, new ItemStack(Blocks.planks, 1, 1));
        IRecipe first = VanillaRecipes1710.views().stream().filter(r -> r.matches(grid, null)).findFirst().orElseThrow();
        assertSame(Item.getItemFromBlock(Blocks.wooden_slab), first.getRecipeOutput().getItem());
        assertEquals(1, first.getRecipeOutput().getItemDamage());
    }
}
