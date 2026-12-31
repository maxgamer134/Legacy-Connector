package legacyconnector.v1_7_10.net.minecraftforge.oredict;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Iterator;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.inventory.InventoryCrafting;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Forge 1.7.10's ore lists and ore recipe inputs are the objects themselves: kept lists grow, a written input changes the recipe. */
class OreViews1710Test {
    @BeforeAll
    static void boot() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @AfterEach
    void reset() {
        OreDictionary.mcc$writable = null;
    }

    private static InventoryCrafting gridWith(ItemStack first) {
        InventoryCrafting grid = new InventoryCrafting(null, 3, 3);
        grid.setInventorySlotContents(0, first);
        return grid;
    }

    @Test
    void aKeptListIsTheListAndGrows() {
        ArrayList<ItemStack> kept = OreDictionary.getOres("viewTestKept");
        assertTrue(kept.isEmpty());
        OreDictionary.registerOre("viewTestKept", new ItemStack(Items.emerald));
        assertEquals(1, kept.size());
        assertSame(Items.emerald, kept.get(0).getItem());
        assertSame(kept, OreDictionary.getOres("viewTestKept"));
        assertSame(kept, OreDictionary.getOres("viewTestKept", false));
        assertSame(kept, OreDictionary.getOres(OreDictionary.getOreID("viewTestKept")));
    }

    @Test
    void anUnknownNameOrNumberGivesTheEmptyList() {
        assertSame(OreDictionary.EMPTY_LIST, OreDictionary.getOres("viewTestUnknown", false));
        assertFalse(OreDictionary.doesOreNameExist("viewTestUnknown"));
        assertSame(OreDictionary.EMPTY_LIST, OreDictionary.getOres(Integer.valueOf(1_000_000)));
    }

    @Test
    void aViewRefusesWrites() {
        OreDictionary.mcc$writable = false;
        OreDictionary.registerOre("viewTestRefuse", new ItemStack(Items.emerald));
        ArrayList<ItemStack> list = OreDictionary.getOres("viewTestRefuse");
        assertThrows(UnsupportedOperationException.class, () -> list.add(new ItemStack(Items.coal)));
        assertThrows(UnsupportedOperationException.class, () -> list.remove(0));
        assertThrows(UnsupportedOperationException.class, () -> list.set(0, new ItemStack(Items.coal)));
        assertThrows(UnsupportedOperationException.class, list::clear);
        Iterator<ItemStack> walk = list.iterator();
        walk.next();
        assertThrows(UnsupportedOperationException.class, walk::remove);
        assertEquals(1, list.size());
    }

    @Test
    void anOldVersionWritesTheDictionary() {
        OreDictionary.mcc$writable = true;
        ArrayList<ItemStack> list = OreDictionary.getOres("viewTestOld");
        list.add(new ItemStack(Items.coal));
        assertEquals(1, OreDictionary.getOres("viewTestOld").size());
        assertTrue(java.util.Arrays.stream(OreDictionary.getOreIDs(new ItemStack(Items.coal))).anyMatch(id -> id == OreDictionary.getOreID("viewTestOld")));
        list.clear();
        assertTrue(list.isEmpty());
    }

    @Test
    void registeringAnotherNameDoesNotBreakAWalk() {
        OreDictionary.registerOre("viewTestWalk", new ItemStack(Items.emerald));
        for (ItemStack s : OreDictionary.getOres("viewTestWalk")) {
            OreDictionary.registerOre("viewTestOther", s);
        }
        assertFalse(OreDictionary.getOres("viewTestOther").isEmpty());
    }

    @Test
    void writingAShapedInputChangesWhatItMatches() {
        var recipe = new ShapedOreRecipe(new ItemStack(Items.coal), "G", 'G', new ItemStack(Items.emerald));
        assertNull(recipe.mcc$writtenInput());
        int before = recipe.mcc$inputHash();
        recipe.getInput()[0] = new ItemStack(Items.diamond);
        assertFalse(recipe.matches(gridWith(new ItemStack(Items.emerald)), null));
        assertTrue(recipe.matches(gridWith(new ItemStack(Items.diamond)), null));
        assertNotNull(recipe.mcc$writtenInput());
        assertTrue(before != recipe.mcc$inputHash());
    }

    @Test
    void writingAShapelessInputChangesWhatItMatches() {
        var recipe = new ShapelessOreRecipe(new ItemStack(Items.coal), "viewTestShapeless");
        assertSame(recipe.getInput(), recipe.getInput());
        assertSame(OreDictionary.getOres("viewTestShapeless"), recipe.getInput().get(0));
        assertNull(recipe.mcc$writtenInput());
        recipe.getInput().add(new ItemStack(Items.diamond));
        assertEquals(2, recipe.getRecipeSize());
        assertEquals("viewTestShapeless", recipe.mcc$writtenInput().get(0));
        OreDictionary.registerOre("viewTestShapeless", new ItemStack(Items.emerald));
        InventoryCrafting grid = gridWith(new ItemStack(Items.emerald));
        assertFalse(recipe.matches(grid, null));
        grid.setInventorySlotContents(1, new ItemStack(Items.diamond));
        assertTrue(recipe.matches(grid, null));
    }
}
