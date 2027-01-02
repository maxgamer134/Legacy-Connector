package legacyconnector.v1_6_4.net.minecraft.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * A mod's lists have nothing where its own game had nothing: 1.4.7 had no comparator at item 404 and none at block 149, and mods stop when they find
 * something there (ImmibisCore). The layer still knows what has such a number, and a mod that takes it moves it.
 */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class LaterNumbers164Test {
    private static final class TestBlock extends Block {
        TestBlock() {
            super(Material.rock);
        }
    }

    private final Map<String, Object> games = new HashMap<>();

    private void tables(String version) {
        games.clear();
        IdRegistry r = IdRegistry.vanilla(new IdRegistry.Resolver() {
            public Object block(String n) { return games.computeIfAbsent("block " + n, k -> new TestBlock()); }
            public Object item(String n) { return games.computeIfAbsent("item " + n, k -> new Item()); }
            public Object biome(String f) { return null; }
            public Object potion(String f) { return null; }
            public Object enchantment(String f) { return null; }
        }).logTo(message -> {});
        Block[] blocks = new Block[IdRegistry.Kind.BLOCK.size];
        Item[] items = new Item[IdRegistry.Kind.ITEM.size];
        for (int id = 1; id < blocks.length; id++) blocks[id] = (Block) r.block(id);
        for (int id = 0; id < items.length; id++) items[id] = (Item) r.item(id);
        Ids.useForTest(version, r, blocks, items);
    }

    @AfterAll
    static void leaveNoTables() {
        Ids.forgetForTest();
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void whatCameLaterIsNotInTheListsUntilItsNumberIsAskedFor() {
        tables("1.4.7");
        Block comparator = (Block) games.get("block unpowered_comparator");
        assertNull(Ids.blocksList()[149]);
        assertNull(Ids.itemsList()[404]);
        assertNotNull(Ids.blocksList()[145]); // the anvil, 1.4's
        assertNotNull(Ids.itemsList()[403]); // the enchanted book, 1.4's
        assertFalse(Ids.blockIdFree(149) && Ids.blocksList()[149] != null);
        assertSame(comparator, Ids.block(149));
        assertSame(games.get("item comparator"), Ids.item(404));
        assertNull(Ids.blocksList()[149]);
        assertEquals(149, Ids.blockId(comparator));
        assertSame(comparator, Ids.blocksList()[149]);
    }

    @Test
    void eachVersionEndsWhereItsGameDid() {
        tables("1.5.2");
        assertNotNull(Ids.itemsList()[404]);
        assertNull(Ids.itemsList()[417]); // 1.6's horse armour
        assertNull(Ids.blocksList()[170]); // 1.6's hay
        tables("1.6.4");
        assertNotNull(Ids.itemsList()[417]);
        assertNotNull(Ids.blocksList()[170]);
    }

    @Test
    void aModsItemTakesTheNumberAndTheGamesOwnMoves() {
        tables("1.4.7");
        Item own = new Item();
        Ids.claimItem(own, 404 - 256);
        assertSame(own, Ids.itemsList()[404]);
        assertEquals(404, Ids.itemId(own));
        assertNotEquals(404, Ids.itemId((Item) games.get("item comparator")));
    }

    @Test
    void aModThatWritesIntoSuchAPlaceKeepsBoth() {
        tables("1.4.7");
        Block comparator = (Block) games.get("block unpowered_comparator");
        TestBlock own = new TestBlock();
        Ids.blocksList()[149] = own;
        Ids.reconcileBlocks();
        assertEquals(149, Ids.blockId(own));
        assertNotEquals(149, Ids.blockId(comparator));
    }
}
