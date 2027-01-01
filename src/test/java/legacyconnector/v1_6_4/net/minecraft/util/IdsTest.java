package legacyconnector.v1_6_4.net.minecraft.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * The 1.6.4 id tables over a registry of their own ({@link Ids#useForTest}): claims by constructor id, the mirrored
 * {@code blocksList}/{@code itemsList} arrays, ids of unclaimed objects, nulling an entry to replace a vanilla block, and the
 * "is this config id free" checks mods make before choosing an id.
 */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class IdsTest {
    private static final IdRegistry.Resolver NO_OBJECTS = new IdRegistry.Resolver() {
        public Object block(String n) { return null; }
        public Object item(String n) { return null; }
        public Object biome(String f) { return null; }
        public Object potion(String f) { return null; }
        public Object enchantment(String f) { return null; }
    };

    private static final class TestBlock extends Block {
        TestBlock() {
            super(Material.rock);
        }
    }

    private List<String> log;

    /** Items and blocks need the game's registries: without them this class fails when it runs first, and every later test that needs a block with it. */
    @AfterAll
    static void leaveNoTables() {
        Ids.forgetForTest();
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void freshTables() {
        log = new ArrayList<>();
        IdRegistry r = IdRegistry.vanilla(NO_OBJECTS).logTo(log::add);
        Ids.useForTest(r, new Block[IdRegistry.Kind.BLOCK.size], new Item[IdRegistry.Kind.ITEM.size]);
    }

    @Test
    void savedStackNumbersOfBothFormatsResolveAgainstTheIdSpace() {
        Item mod = new Item();
        Ids.claimItem(mod, 7000 - 256); // new format: the number of the mod's own space
        assertEquals(7000, Ids.claimedItemId(mod));
        assertSame(mod, Ids.item(7000));
        assertEquals(-1, Ids.claimedItemId(new Item())); // unclaimed: the writer keeps the host's bridge id (the old format)
        assertNull(Ids.item(100)); // below 4096 and unclaimed: nothing (never the bridge)
    }

    @Test
    void aClaimedBlockIsAtItsRequestedIdInBothTables() {
        TestBlock b = new TestBlock();
        Ids.claimBlock(b, 500);
        assertEquals(500, Ids.blockId(b));
        assertSame(b, Ids.block(500));
        assertSame(b, Ids.blocksList()[500]);
        assertFalse(Ids.blockIdFree(500));
    }

    @Test
    void claimingTwiceKeepsTheFirstId() {
        TestBlock b = new TestBlock();
        Ids.claimBlock(b, 501);
        Ids.claimBlock(b, 502);
        assertEquals(501, Ids.blockId(b));
        assertTrue(Ids.blockIdFree(502));
    }

    @Test
    void aTakenIdMovesTheNewBlockAndLogs() {
        TestBlock first = new TestBlock();
        TestBlock second = new TestBlock();
        Ids.claimBlock(first, 600);
        Ids.claimBlock(second, 600);
        assertEquals(600, Ids.blockId(first));
        int moved = Ids.blockId(second);
        assertTrue(moved > 0 && moved != 600, "a free id was chosen: " + moved);
        assertSame(second, Ids.block(moved));
        assertFalse(log.isEmpty(), "the conflict is reported");
    }

    /** With mods of two old versions the list a mod reads is that of the version it names, without a phase running and without a look at the stack. */
    @Test
    void theListsOfAKnownVersionAreItsOwn() {
        TestBlock newer = new TestBlock(), older = new TestBlock();
        Item newerItem = new Item(), olderItem = new Item();
        Ids.claimBlock(newer, 500);
        Ids.claimItem(newerItem, 7000 - 256);
        String before = Ids.enter("1.4.7", null);
        try {
            Ids.claimBlock(older, 500);
            Ids.claimItem(olderItem, 7000 - 256);
        } finally {
            Ids.leave(before);
        }
        for (int i = 0; i < 2; i++) { // one after the other: the space in use changes each time
            assertSame(older, Ids.blocksList("1.4.7")[500]);
            assertSame(newer, Ids.blocksList("1.6.4")[500]);
            assertSame(olderItem, Ids.itemsList("1.4.7")[7000]);
            assertSame(newerItem, Ids.itemsList("1.6.4")[7000]);
        }
    }

    /** 1.4.7 ended at 145 and 403: a mod for it may have the numbers 1.5 and 1.6 gave to the comparator and the horse armour. */
    @Test
    void whatTheGameGotLaterMakesRoomForAnOldMod() {
        String before = Ids.enter("1.4.7", null);
        try {
            assertTrue(Ids.blockIdFree(151));
            assertFalse(Ids.blockIdFree(145));
            assertTrue(Ids.itemIdFree(417));
            assertFalse(Ids.itemIdFree(403));
            assertFalse(Ids.itemIdFree(2267), "records are counted on their own");
            TestBlock still = new TestBlock(), moving = new TestBlock(), late = new TestBlock();
            Ids.claimBlock(still, 151);
            Ids.claimBlock(moving, 150);
            Item armour = new Item();
            Ids.claimItem(armour, 417 - 256);
            assertEquals(151, Ids.blockId(still));
            assertEquals(150, Ids.blockId(moving));
            assertEquals(417, Ids.itemId(armour));
            Ids.claimBlock(late, 150);
            assertNotEquals(150, Ids.blockId(late), "another mod's number stays that mod's");
        } finally {
            Ids.leave(before);
        }
        freshTables();
        assertFalse(Ids.blockIdFree(151), "1.6.4 had it");
    }

    @Test
    void anUnclaimedBlockGetsTheNextFreeIdWhenAsked() {
        TestBlock b = new TestBlock();
        assertEquals(-1, Ids.claimedBlockId(b), "lookups never claim");
        int id = Ids.blockId(b);
        assertTrue(id > 0);
        assertEquals(id, Ids.claimedBlockId(b));
        assertSame(b, Ids.block(id));
    }

    @Test
    void nullAndOutOfRangeBlocksAreAir() {
        assertEquals(0, Ids.blockId(null));
        assertEquals(0, Ids.claimedBlockId(null));
        assertNull(Ids.block(0));
        assertNull(Ids.block(-1));
        assertNull(Ids.block(Ids.blockTableSize()));
        assertNull(Ids.block(Integer.MAX_VALUE));
    }

    @Test
    void anItemIsAt256PlusItsConstructorId() {
        Item item = new Item();
        Ids.claimItem(item, 3000 - 256);
        assertEquals(3000, Ids.itemId(item));
        assertSame(item, Ids.item(3000));
        assertSame(item, Ids.itemsList()[3000]);
        assertFalse(Ids.itemIdFree(3000));
        assertTrue(Ids.itemIdFree(3001));
    }

    @Test
    void itemIdsOutOfRangeAreNullAndNeverFree() {
        assertNull(Ids.item(-1));
        assertNull(Ids.item(Ids.itemTableSize()));
        assertFalse(Ids.itemIdFree(0));
        assertFalse(Ids.itemIdFree(-5));
        assertFalse(Ids.itemIdFree(Ids.itemTableSize()));
        assertFalse(Ids.blockIdFree(0));
        assertFalse(Ids.blockIdFree(Ids.blockTableSize()));
        assertEquals(0, Ids.itemId(null));
    }

    @Test
    void aModThatNullsABlocksListEntryFreesTheIdForItsOwnBlock() {
        TestBlock vanillaLike = new TestBlock();
        Ids.claimBlock(vanillaLike, 700);
        Ids.blocksList()[700] = null; // blocksList[700] = null before constructing the replacement
        assertTrue(Ids.blockIdFree(700), "a nulled entry counts as free");
        TestBlock replacement = new TestBlock();
        Ids.claimBlock(replacement, 700);
        assertEquals(700, Ids.blockId(replacement));
        assertSame(replacement, Ids.block(700));
    }

    @Test
    void typeFilterReturnsNullForForeignWrappers() {
        assertEquals("x", Ids.as(String.class, "x"));
        assertNull(Ids.as(Integer.class, "x"));
        assertNull(Ids.as(String.class, null));
    }

    @Test
    void theFirstTableIsOfAVersionThatIsHere() {
        assertEquals("1.4.7", Ids.newest(java.util.Set.of("1.4.7")));
        assertEquals("1.6.4", Ids.newest(java.util.Set.of("1.4.7", "1.6.4", "1.5.2")));
        assertEquals("1.6.4", Ids.newest(java.util.Set.of()));
    }

    /** The furnace asks for the number of an input with a damage value, for 1.7.10 mods too, and one of them may load before the first 1.4.7 mod. */
    @Test
    void aFurnaceRecipeBeforeTheFirstNumberedModMakesNoTableOfAnotherVersion() {
        Ids.forgetForTest();
        Ids.markJar(null, "numbered.jar", "1.4.7", null, "1.4.7");
        var furnace = legacyconnector.v1_7_10.net.minecraft.item.crafting.FurnaceRecipes.smelting();
        var input = new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.stick, 1, 3);
        try {
            furnace.addSmeltingRecipe(input, new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.coal), 0.1F);
            assertEquals(java.util.Set.of("1.4.7"), Ids.versions());
        } finally {
            furnace.getSmeltingList().remove(input);
        }
    }
}
