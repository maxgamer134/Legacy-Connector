package legacyconnector.v1_6_4.net.minecraft.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Path;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraftforge.common.config.Configuration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;

/** The numbers of what the game got after a mod's release: 1.4.7 had nothing at item 404 and block 150, and mods look into the lists before they use a number. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class LaterNumbersTest {
    private static final class TestBlock extends Block {
        TestBlock() {
            super(Material.rock);
        }
    }

    @TempDir
    Path folder;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    @AfterEach
    void afresh() throws Exception {
        Ids.forgetForTest();
        for (String name : new String[] {"HANDED_OUT", "HANDED_BY"}) {
            var field = legacyconnector.v1_6_4.facade.net.minecraftforge.common.config.Configuration.class.getDeclaredField(name);
            field.setAccessible(true);
            ((Map<?, ?>) field.get(null)).clear();
        }
    }

    private static boolean empty(int id) {
        return Ids.itemsList()[id] == null && (id >= Ids.blocksList().length || Ids.blocksList()[id] == null);
    }

    private Configuration config(String name) {
        return new Configuration(new File(folder.toFile(), name + ".cfg"));
    }

    /** What every number is that the layer's search finds when the default is taken, as Immibis Core tests it before it makes its item. */
    private void theSearchFindsEmptyPlaces(String version) {
        Ids.enter(version, null);
        Configuration file = config(version);
        for (int i = 0; i < 24; i++) {
            int item = legacyconnector.v1_6_4.facade.net.minecraftforge.common.config.Configuration.getItem(file, "item", "i" + i, 397, null).getInt();
            assertTrue(empty(item), version + ": item " + item + " is " + Ids.itemsList()[item]);
            int block = legacyconnector.v1_6_4.facade.net.minecraftforge.common.config.Configuration.getTerrainBlock(file, "block", "b" + i, 50, null).getInt();
            assertTrue(empty(block), version + ": block " + block);
        }
    }

    @Test
    void theSearchFindsEmptyPlacesFor147() {
        theSearchFindsEmptyPlaces("1.4.7");
    }

    @Test
    void theSearchFindsEmptyPlacesFor152() {
        theSearchFindsEmptyPlaces("1.5.2");
    }

    @Test
    void theSearchFindsEmptyPlacesFor164() {
        theSearchFindsEmptyPlaces("1.6.4");
    }

    @Test
    void theSearchFindsEmptyPlacesFor125() {
        ClassLoader old = new ClassLoader() {};
        Ids.markSource("1.2.5", old, null);
        Ids.enter("1.4.7", old);
        assertTrue(empty(126));
        theSearchFindsEmptyPlaces("1.4.7");
    }

    @Test
    void theListsEndWithTheModsRelease() {
        Ids.enter("1.4.7", null);
        assertNotNull(Ids.blocksList()[145]);
        assertNotNull(Ids.itemsList()[403]);
        assertNotNull(Ids.itemsList()[2256], "records are counted on their own");
        for (int id : new int[] {146, 150, 159, 170, 404, 408, 417, 421}) assertTrue(empty(id), "1.4.7: " + id);
        Ids.enter("1.5.2", null);
        for (int id : new int[] {146, 158, 404, 408}) assertNotNull(Ids.itemsList()[id], "1.5.2: " + id);
        for (int id : new int[] {159, 170, 417, 421}) assertTrue(empty(id), "1.5.2: " + id);
        Ids.enter("1.6.4", null);
        for (int id : new int[] {150, 159, 170, 404, 417, 421}) assertNotNull(Ids.itemsList()[id], "1.6.4: " + id);
    }

    /** A 1.2.5 mod is hosted with those of 1.4.7: alone it sees its own game's list, beside one of them theirs. */
    @Test
    void theNewestModOfASpaceDecides() {
        ClassLoader old = new ClassLoader() {}, newer = new ClassLoader() {};
        Ids.markSource("1.2.5", old, null);
        Ids.enter("1.4.7", old);
        assertNotNull(Ids.blocksList()[124]);
        for (int id : new int[] {126, 137, 150, 388, 403, 404}) assertTrue(empty(id), "1.2.5: " + id);
        Ids.enter("1.4.7", newer);
        for (int id : new int[] {126, 137, 388, 403}) assertNotNull(Ids.itemsList()[id], "with 1.4.7: " + id);
        assertNotNull(Ids.blocksList()[137]);
        for (int id : new int[] {150, 404}) assertTrue(empty(id), "with 1.4.7: " + id);
    }

    /** A number in a config file of an earlier start: the mod finds the place empty, takes it, and what the game has there gets another. */
    @Test
    void aStoredNumberIsTheMods() {
        Ids.enter("1.4.7", null);
        Configuration file = config("stored");
        file.get("item", "machine", 404);
        int id = legacyconnector.v1_6_4.facade.net.minecraftforge.common.config.Configuration.getItem(file, "item", "machine", 397, null).getInt();
        assertEquals(404, id);
        assertTrue(empty(404));
        Item comparator = Ids.item(404), mods = new Item();
        assertNotNull(comparator, "a stack of a number still finds it");
        assertNull(Ids.itemsList()[404]);
        Ids.claimItem(mods, 404 - 256);
        assertEquals(404, Ids.itemId(mods));
        assertSame(mods, Ids.itemsList()[404]);
        int now = Ids.itemId(comparator);
        assertNotEquals(404, now);
        assertSame(comparator, Ids.itemsList()[now]);
    }

    /** A recipe's result or a block of the world: who asks for the number finds the thing in the list. */
    @Test
    void whatAModAsksForIsInTheList() {
        Ids.enter("1.4.7", null);
        Item comparator = Ids.item(404);
        Block block = Ids.block(150);
        assertEquals(404, Ids.itemId(comparator));
        assertSame(comparator, Ids.itemsList()[404]);
        assertEquals(150, Ids.blockId(block));
        assertSame(block, Ids.blocksList()[150]);
        TestBlock mods = new TestBlock();
        assertTrue(Ids.blockIdFree(150), "it still makes room for a mod's own");
        Ids.claimBlock(mods, 150);
        assertSame(mods, Ids.block(150));
        assertNotEquals(150, Ids.blockId(block));
    }

    /** A mod's block written into the list itself replaces nothing: there was nothing in its game. */
    @Test
    void aStoreIntoTheListTakesTheNumber() {
        Ids.enter("1.4.7", null);
        Block comparator = Ids.block(150);
        Item quartz = Ids.item(406);
        TestBlock mods = new TestBlock();
        Item item = new Item();
        Ids.blocksList()[150] = mods;
        Ids.itemsList()[406] = item;
        Ids.reconcileBlocks();
        Ids.reconcileItems();
        assertEquals(150, Ids.blockId(mods));
        assertSame(mods, Ids.blocksList()[150]);
        assertEquals(406, Ids.itemId(item));
        assertNotEquals(150, Ids.blockId(comparator));
        assertNotEquals(406, Ids.itemId(quartz));
    }

    @Test
    void anOpenedWorldKeepsThePlacesEmpty() {
        Ids.enter("1.4.7", null);
        assertTrue(empty(404));
        Ids.useWorld("1.4.7", null, null, Map.of());
        assertTrue(empty(404));
        assertEquals(404, Ids.itemId(Ids.item(404)));
        assertNotNull(Ids.itemsList()[404]);
    }
}
