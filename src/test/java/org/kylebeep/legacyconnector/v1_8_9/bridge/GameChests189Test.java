package org.kylebeep.legacyconnector.v1_8_9.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryBasic;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.WeightedRandomChestContent;
import legacyconnector.v1_12_2.net.minecraftforge.common.ChestGenHooks;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The chest lists a 1.8.9 mod draws from itself; they held the mods' items only. */
class GameChests189Test {
    /** Category, entries and their weight together, fewest and most draws: Forge 1.8.9's lists with its books. */
    private static final Object[][] LISTS = {
        {"mineshaftCorridor", 14, 80, 8, 8}, {"pyramidDesertyChest", 11, 73, 2, 7}, {"pyramidJungleChest", 11, 73, 2, 7}, {"pyramidJungleDispenser", 1, 30, 2, 2},
        {"strongholdCorridor", 19, 99, 2, 4}, {"strongholdLibrary", 5, 44, 1, 5}, {"strongholdCrossing", 8, 62, 1, 5}, {"villageBlacksmith", 17, 94, 3, 8},
        {"bonusChest", 10, 64, 10, 10}, {"dungeonChest", 16, 108, 8, 8}, {"netherFortress", 12, 73, 2, 5}};

    private List<WeightedRandomChestContent> dungeon;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @SuppressWarnings("unchecked")
    private static List<WeightedRandomChestContent> live() throws Exception {
        var f = ChestGenHooks.class.getDeclaredField("contents");
        f.setAccessible(true);
        return (List<WeightedRandomChestContent>) f.get(ChestGenHooks.getInfo(ChestGenHooks.DUNGEON_CHEST));
    }

    @BeforeEach
    void keep() throws Exception {
        dungeon = new ArrayList<>(live());
    }

    @AfterEach
    void restore() throws Exception {
        live().clear();
        live().addAll(dungeon);
    }

    private static int weight(List<WeightedRandomChestContent> items) {
        int n = 0;
        for (var i : items) n += i.itemWeight;
        return n;
    }

    @Test
    void aModReadsTheGamesItemsOfEachStructure() {
        for (Object[] list : LISTS) {
            var info = ChestGenHooks.getInfo((String) list[0]);
            var items = info.getItems(new Random(1));
            assertEquals(list[1], items.size(), list[0] + ": entries");
            assertEquals(list[2], weight(items), list[0] + ": weight");
            assertEquals(list[3], info.getMin(), list[0] + ": fewest draws");
            assertEquals(list[4], info.getMax(), list[0] + ": most draws");
            for (var i : items) assertFalse(i.theItemId.isEmpty(), (String) list[0]);
        }
    }

    @Test
    void oneItemOfADungeonIsThere() {
        Set<Object> kinds = new HashSet<>();
        var random = new Random(3);
        for (int i = 0; i < 400; i++) {
            var one = ChestGenHooks.getOneItem(ChestGenHooks.DUNGEON_CHEST, random);
            assertFalse(one.isEmpty());
            kinds.add(one.getItem());
        }
        assertTrue(kinds.size() >= 12, "kinds: " + kinds.size());
        assertTrue(kinds.contains(Items.SADDLE) && kinds.contains(Items.GUNPOWDER));
    }

    /** The world's chests have the game's items from the modern tables: only the additions go into the pool beside them. */
    @Test
    void onlyAdditionsReachTheModernTables() {
        for (Object[] list : LISTS) {
            assertEquals(List.of(), ChestGenHooks.getInfo((String) list[0]).mcc$contents(), (String) list[0]);
            assertNull(ChestLoot189.pool((String) list[0]), (String) list[0]);
        }
        var star = new WeightedRandomChestContent(new ItemStack(Items.NETHER_STAR), 1, 1, 7);
        ChestGenHooks.addItem(ChestGenHooks.DUNGEON_CHEST, star);
        var info = ChestGenHooks.getInfo(ChestGenHooks.DUNGEON_CHEST);
        assertEquals(List.of(star), info.mcc$contents());
        assertNotNull(ChestLoot189.pool(ChestGenHooks.DUNGEON_CHEST));
    }

    /** A mod that rewrites a list takes the game's entries out and puts new ones like them in: the modern table has those already. */
    @Test
    void whatIsPutBackIsNoAddition() {
        var info = ChestGenHooks.getInfo(ChestGenHooks.DUNGEON_CHEST);
        var items = info.getItems(new Random(1));
        for (var i : items) info.removeItem(i.theItemId);
        assertEquals(0, info.getItems(new Random(1)).size());
        for (var i : items) info.addItem(new WeightedRandomChestContent(i.theItemId.copy(), i.minStackSize, i.maxStackSize, i.itemWeight));
        assertEquals(List.of(), info.mcc$contents());
        var second = new WeightedRandomChestContent(new ItemStack(Items.SADDLE), 1, 1, 10);
        info.addItem(second);
        assertEquals(List.of(), info.mcc$contents());
        assertEquals(1, info.mcc$changes().changed().size());
        assertEquals(2, info.mcc$changes().changed().get(0).share(), 1.0E-9, "a second one: twice as common");
    }

    /** 1.8's init replaces a category's whole list: only what the game did not have is an addition. */
    @Test
    void aListGivenWholeHasTheGamesItemsToo() throws Exception {
        var f = ChestGenHooks.class.getDeclaredField("CHEST_INFO");
        f.setAccessible(true);
        @SuppressWarnings("unchecked") var all = (java.util.Map<String, ChestGenHooks>) f.get(null);
        var before = ChestGenHooks.getInfo(ChestGenHooks.STRONGHOLD_LIBRARY);
        try {
            var items = ChestGenHooks.getItems(ChestGenHooks.STRONGHOLD_LIBRARY, new Random(1));
            ChestGenHooks.init(ChestGenHooks.STRONGHOLD_LIBRARY, items, 1, 5);
            assertEquals(List.of(), ChestGenHooks.getInfo(ChestGenHooks.STRONGHOLD_LIBRARY).mcc$contents());
            assertNull(ChestLoot189.pool(ChestGenHooks.STRONGHOLD_LIBRARY));
            var star = new WeightedRandomChestContent(new ItemStack(Items.NETHER_STAR), 1, 1, 7);
            items.add(star);
            ChestGenHooks.init(ChestGenHooks.STRONGHOLD_LIBRARY, items, 1, 5);
            assertEquals(List.of(star), ChestGenHooks.getInfo(ChestGenHooks.STRONGHOLD_LIBRARY).mcc$contents());
        } finally {
            all.put(ChestGenHooks.STRONGHOLD_LIBRARY, before);
        }
    }

    /** 1.8.9 asked for the entry's item alone: a template stack of size 0 counts, and the chest gets the entry's amount. */
    @Test
    void aTemplateOfSizeZeroIsAnEntry() {
        var info = ChestGenHooks.getInfo(ChestGenHooks.DUNGEON_CHEST);
        info.addItem(new WeightedRandomChestContent(new ItemStack(Items.NETHER_STAR, 0), 2, 2, 7));
        assertEquals(17, info.getItems(new Random(1)).size());
        var made = ChestGenHooks.generateStacks(new Random(1), new ItemStack(Items.NETHER_STAR, 0), 2, 2);
        assertEquals(1, made.length);
        assertEquals(2, made[0].getCount());
        assertEquals(Items.NETHER_STAR, made[0].getItem());
        assertNotNull(ChestLoot189.pool(ChestGenHooks.DUNGEON_CHEST));
        info.removeItem(new ItemStack(Items.NETHER_STAR));
        assertEquals(16, info.getItems(new Random(1)).size());
    }

    @Test
    void anAdditionComesOnTopOfTheGamesItems() {
        var info = ChestGenHooks.getInfo(ChestGenHooks.DUNGEON_CHEST);
        info.addItem(new WeightedRandomChestContent(new ItemStack(Items.NETHER_STAR), 1, 1, 7));
        var items = info.getItems(new Random(1));
        assertEquals(17, items.size());
        assertEquals(115, weight(items));
        assertEquals(Items.NETHER_STAR, items.get(16).theItemId.getItem());
    }

    @Test
    void aModTakesOutAnItemOfTheGame() {
        var info = ChestGenHooks.getInfo(ChestGenHooks.DUNGEON_CHEST);
        info.removeItem(new ItemStack(Items.SADDLE));
        assertEquals(15, info.getItems(new Random(1)).size());
        info.removeItem(new ItemStack(Items.WHEAT, 1, 3));
        assertEquals(15, info.getItems(new Random(1)).size(), "another damage value");
        info.removeItem(new ItemStack(Items.WHEAT, 1, 32767));
        assertEquals(14, info.getItems(new Random(1)).size(), "any damage value");
        assertEquals(88, weight(info.getItems(new Random(1))));
    }

    @Test
    void anInventoryOfTheModsOwnIsFilled() {
        var bag = new InventoryBasic("bag", false, 27);
        WeightedRandomChestContent.generateChestContents(new Random(4), ChestGenHooks.getItems(ChestGenHooks.DUNGEON_CHEST, new Random(4)), bag,
                ChestGenHooks.getCount(ChestGenHooks.DUNGEON_CHEST, new Random(4)));
        int filled = 0;
        for (int i = 0; i < 27; i++) if (!bag.getStackInSlot(i).isEmpty()) filled++;
        assertTrue(filled >= 4 && filled <= 8, "eight draws, some into the same slot: " + filled);
    }

    @Test
    void moreThanAStackHoldsComesOneByOne() {
        var saddles = ChestGenHooks.generateStacks(new Random(1), new ItemStack(Items.SADDLE), 3, 3);
        assertEquals(3, saddles.length);
        for (var s : saddles) assertEquals(1, s.getCount());
        assertEquals(1, ChestGenHooks.generateStacks(new Random(1), new ItemStack(Items.WHEAT), 3, 3).length);
    }

    /** A fixed amount took a random number as well; without it everything a structure draws after its chest is another. */
    @Test
    void aFixedAmountTakesARandomNumberToo() {
        Random ours = new Random(9), original = new Random(9);
        ChestGenHooks.generateStacks(ours, new ItemStack(Items.WHEAT), 1, 1);
        original.nextInt(1);
        assertEquals(original.nextLong(), ours.nextLong());
        new WeightedRandomChestContent(new ItemStack(Items.WHEAT), 1, 1, 1) {
            void draw() {
                generateChestContent(ours, null);
            }
        }.draw();
        original.nextInt(1);
        assertEquals(original.nextLong(), ours.nextLong());
    }

    @Test
    void aCategoryOfAModStartsEmpty() {
        var own = ChestGenHooks.getInfo("lcGameChests189Test");
        assertEquals(0, own.getMin());
        assertEquals(0, own.getMax());
        assertEquals(0, own.getItems(new Random(1)).size());
        assertFalse(own.getCount(new Random(1)) > 0);
        assertTrue(own.getOneItem(new Random(1)).isEmpty());
    }
}
