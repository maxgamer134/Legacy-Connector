package legacyconnector.v1_7_10.net.minecraftforge.oredict;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Ore lookups keep what they found (a pack's recipe index asks millions of times) and still see every change, also those made behind the dictionary's back. */
class OreListsKept1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @SuppressWarnings("unchecked")
    private static ArrayList<ItemStack> backing(String name) throws ReflectiveOperationException {
        var field = OreDictionary.class.getDeclaredField("idToStack");
        field.setAccessible(true);
        return ((List<ArrayList<ItemStack>>) field.get(null)).get(OreDictionary.getOreID(name));
    }

    @Test
    void aRegistrationIsSeenInTheOneListANameHas() {
        String name = "keptTestOne";
        OreDictionary.registerOre(name, new ItemStack(Items.stick));
        List<ItemStack> first = OreDictionary.getOres(name);
        assertEquals(1, first.size());
        List<ItemStack> again = OreDictionary.getOres(name);
        assertSame(first, again); // Forge's getOres answers the stored view
        assertThrows(UnsupportedOperationException.class, again::clear);
        assertEquals(1, OreDictionary.getOres(name).size());
        OreDictionary.registerOre(name, new ItemStack(Items.coal));
        assertEquals(2, OreDictionary.getOres(name).size());
        assertEquals(name, OreDictionary.oreNameOf(OreDictionary.getOres(name)));
    }

    @Test
    void keptIdsFollowRegistrationsAndMetadataAndACallersArrayIsItsOwn() {
        org.kylebeep.legacyconnector.v1_7_10.bridge.OreDictBridge.tagsChanged(); // answers are kept once the tags are bound
        int first = OreDictionary.getOreID("keptTestThree"), second = OreDictionary.getOreID("keptTestFour");
        assertEquals(-1, OreDictionary.getOreID(new ItemStack(Items.skull, 1, 3)));
        OreDictionary.registerOre("keptTestThree", new ItemStack(Items.skull, 1, 3));
        int[] ids = OreDictionary.getOreIDs(new ItemStack(Items.skull, 1, 3));
        assertArrayEquals(new int[] {first}, ids);
        ids[0] = -5;
        assertArrayEquals(new int[] {first}, OreDictionary.getOreIDs(new ItemStack(Items.skull, 1, 3)));
        assertEquals(first, OreDictionary.getOreID(new ItemStack(Items.skull, 1, 3)));
        assertEquals(0, OreDictionary.getOreIDs(new ItemStack(Items.skull, 1, 2)).length);
        OreDictionary.registerOre("keptTestFour", new ItemStack(Items.skull, 1, OreDictionary.WILDCARD_VALUE));
        assertArrayEquals(new int[] {first, second}, OreDictionary.getOreIDs(new ItemStack(Items.skull, 1, 3)));
        assertArrayEquals(new int[] {second}, OreDictionary.getOreIDs(new ItemStack(Items.skull, 1, 2)));
    }

    @Test
    void aListAModChangedCountsAsItIsNow() throws ReflectiveOperationException {
        String name = "keptTestTwo";
        int id = OreDictionary.getOreID(name);
        OreDictionary.registerOre(name, new ItemStack(Items.bone));
        assertArrayEquals(new int[] {id}, OreDictionary.getOreIDs(new ItemStack(Items.bone)));
        backing(name).clear();
        assertEquals(0, OreDictionary.getOreIDs(new ItemStack(Items.bone)).length);
        assertEquals(0, OreDictionary.getOres(name).size());
        backing(name).add(new ItemStack(Items.string));
        backing(name).add(new ItemStack(Items.feather));
        assertArrayEquals(new int[] {id}, OreDictionary.getOreIDs(new ItemStack(Items.feather)));
        assertEquals(2, OreDictionary.getOres(name).size());
    }
}
