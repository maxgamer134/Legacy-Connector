package legacyconnector.v1_7_10.net.minecraft.item.crafting;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.inventory.Container;
import legacyconnector.v1_7_10.net.minecraft.inventory.InventoryCrafting;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemDye;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.7.10's firework recipe, which recipe viewers and mods ask with grids of their own. */
class RecipeFireworks1710Test {
    private final RecipeFireworks recipe = new RecipeFireworks();

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static InventoryCrafting grid(Object... things) {
        var grid = new InventoryCrafting((Container) null, 3, 3);
        for (int i = 0; i < things.length; i++) grid.setInventorySlotContents(i, things[i] instanceof Item item ? new ItemStack(item) : (ItemStack) things[i]);
        return grid;
    }

    private static ItemStack dye(int damage) {
        return new ItemStack(Items.dye, 1, damage);
    }

    private ItemStack made(Object... things) {
        var grid = grid(things);
        assertTrue(recipe.matches(grid, null));
        return recipe.getCraftingResult(grid);
    }

    private static NBTTagCompound explosion(ItemStack star) {
        return star.getTagCompound().getCompoundTag("Explosion");
    }

    /** Recipe viewers show the first kind of an item that stands for all of its kinds: an ink sac. */
    @Test
    void everyDyeColoursAStar() {
        for (int damage = 0; damage < 16; damage++) {
            ItemStack star = made(Items.gunpowder, dye(damage));
            assertSame(Items.firework_charge, star.getItem());
            assertArrayEquals(new int[] {ItemDye.dyeColors[damage]}, explosion(star).getIntArray("Colors"), "dye " + damage);
        }
    }

    @Test
    void shapesAndEffects() {
        ItemStack star = made(Items.gunpowder, dye(0), dye(15), Items.glowstone_dust, Items.glowstone_dust, Items.diamond, Items.feather);
        assertArrayEquals(new int[] {ItemDye.dyeColors[0], ItemDye.dyeColors[15]}, explosion(star).getIntArray("Colors"));
        assertEquals(4, explosion(star).getByte("Type"));
        assertTrue(explosion(star).getBoolean("Flicker"));
        assertTrue(explosion(star).getBoolean("Trail"));
        assertFalse(recipe.matches(grid(Items.gunpowder, dye(0), Items.feather, Items.gold_nugget), null), "one shape");
        assertNull(recipe.getRecipeOutput());
        assertFalse(recipe.matches(grid(Items.gunpowder, Items.diamond), null), "no dye");
    }

    @Test
    void aStarFades() {
        ItemStack star = made(made(Items.gunpowder, dye(1)), dye(4));
        assertArrayEquals(new int[] {ItemDye.dyeColors[1]}, explosion(star).getIntArray("Colors"));
        assertArrayEquals(new int[] {ItemDye.dyeColors[4]}, explosion(star).getIntArray("FadeColors"));
        assertFalse(recipe.matches(grid(star, dye(4), Items.diamond), null));
    }

    @Test
    void rockets() {
        ItemStack star = made(Items.gunpowder, dye(3));
        ItemStack rocket = made(Items.paper, Items.gunpowder, Items.gunpowder, star);
        assertSame(Items.fireworks, rocket.getItem());
        assertEquals(1, ItemStack.mcc$get$stackSize(rocket), "1.7.10 made one");
        NBTTagCompound fireworks = rocket.getTagCompound().getCompoundTag("Fireworks");
        assertEquals(2, fireworks.getByte("Flight"));
        assertArrayEquals(new int[] {ItemDye.dyeColors[3]}, fireworks.getTagList("Explosions", 10).getCompoundTagAt(0).getIntArray("Colors"));
        assertTrue(recipe.matches(grid(Items.paper, Items.gunpowder), null));
        assertFalse(recipe.matches(grid(Items.paper, Items.gunpowder, dye(1)), null));
        assertFalse(recipe.matches(grid(Items.paper, Items.gunpowder, Items.gunpowder, Items.gunpowder, Items.gunpowder), null));
        assertFalse(recipe.matches(grid(), null));
    }
}
