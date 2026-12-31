package org.kylebeep.legacyconnector.v1_7_10.bridge;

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
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.inventory.InventoryBasic;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.WeightedRandomChestContent;
import legacyconnector.v1_7_10.net.minecraftforge.common.ChestGenHooks;
import legacyconnector.v1_7_10.net.minecraftforge.common.DungeonHooks;
import net.minecraft.data.registries.VanillaRegistries;
import legacyconnector.v1_7_10.net.minecraft.world.gen.structure.StructureStrongholdPieces;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The chest lists a mod draws from itself: a Pech's goods, a flower or a loot bag that gives dungeon treasure. They held the mods' items only, so most gave nothing. */
class GameChests1710Test {
    /** Category, entries and their weight together, fewest and most draws: 1.7.10's structures with Forge's books. */
    private static final Object[][] LISTS = {
        {"mineshaftCorridor", 14, 80, 3, 7}, {"pyramidDesertyChest", 11, 73, 2, 7}, {"pyramidJungleChest", 11, 73, 2, 7}, {"pyramidJungleDispenser", 1, 30, 2, 2},
        {"strongholdCorridor", 19, 99, 2, 4}, {"strongholdLibrary", 5, 44, 1, 5}, {"strongholdCrossing", 8, 62, 1, 5}, {"villageBlacksmith", 17, 94, 3, 9},
        {"bonusChest", 10, 64, 10, 10}, {"dungeonChest", 16, 120, 8, 8}};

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

    private static int weight(WeightedRandomChestContent[] items) {
        int n = 0;
        for (var i : items) n += i.itemWeight;
        return n;
    }

    @Test
    void aModReadsTheGamesItemsOfEachStructure() {
        for (Object[] list : LISTS) {
            var info = ChestGenHooks.getInfo((String) list[0]);
            var items = info.getItems(new Random(1));
            assertEquals(list[1], items.length, list[0] + ": entries");
            assertEquals(list[2], weight(items), list[0] + ": weight");
            assertEquals(list[3], info.getMin(), list[0] + ": fewest draws");
            assertEquals(list[4], info.getMax(), list[0] + ": most draws");
            for (var i : items) assertNotNull(i.theItemId.getItem(), (String) list[0]);
        }
    }

    @Test
    void oneItemOfADungeonIsThere() {
        Set<Object> kinds = new HashSet<>();
        var random = new Random(3);
        for (int i = 0; i < 400; i++) {
            var one = DungeonHooks.getRandomDungeonLoot(random);
            assertNotNull(one);
            kinds.add(one.getItem());
        }
        assertTrue(kinds.size() >= 12, "kinds: " + kinds.size());
        assertTrue(kinds.contains(Items.saddle) && kinds.contains(Items.gunpowder));
    }

    /** The world's chests have the game's items from the modern tables: only the additions go into the pool beside them. */
    @Test
    void onlyAdditionsReachTheModernTables() {
        var registries = VanillaRegistries.createLookup();
        for (Object[] list : LISTS) {
            assertEquals(List.of(), ChestGenHooks.getInfo((String) list[0]).mcc$contents(), (String) list[0]);
            assertNull(ChestLootBridge1710.pool((String) list[0], registries), (String) list[0]);
        }
        var star = new WeightedRandomChestContent(new ItemStack(Items.nether_star), 1, 1, 7);
        ChestGenHooks.addItem(ChestGenHooks.DUNGEON_CHEST, star);
        var info = ChestGenHooks.getInfo(ChestGenHooks.DUNGEON_CHEST);
        assertEquals(List.of(star), info.mcc$contents());
        assertNotNull(ChestLootBridge1710.pool(ChestGenHooks.DUNGEON_CHEST, registries));
    }

    /** A mod that rewrites a list takes the game's entries out and puts new ones like them in: the modern table has those already. */
    @Test
    void whatIsPutBackIsNoAddition() {
        var info = ChestGenHooks.getInfo(ChestGenHooks.DUNGEON_CHEST);
        var items = info.getItems(new Random(1));
        assertEquals(16, items.length);
        for (var i : items) info.removeItem(i.theItemId);
        assertEquals(0, info.getItems(new Random(1)).length);
        for (var i : items) {
            info.addItem(new WeightedRandomChestContent(i.theItemId.copy(), i.theMinimumChanceToGenerateItem, i.theMaximumChanceToGenerateItem, i.itemWeight));
        }
        assertEquals(List.of(), info.mcc$contents());
        var second = new WeightedRandomChestContent(new ItemStack(Items.saddle), 1, 1, 10);
        info.addItem(second);
        assertEquals(List.of(), info.mcc$contents());
        assertEquals(1, info.mcc$changes().changed().size());
        assertEquals(2, info.mcc$changes().changed().get(0).share(), 1.0E-9, "a second one: twice as common");
        var rarer = new WeightedRandomChestContent(new ItemStack(Items.saddle), 1, 1, 2);
        info.addItem(rarer);
        assertEquals(List.of(), info.mcc$contents());
        assertEquals(2.2, info.mcc$changes().changed().get(0).share(), 1.0E-9, "and one of a fifth");
    }

    /** The same with a list a mod wrote into the structure's own array. */
    @Test
    void theGamesItemsInAPiecesArrayAreNoAddition() {
        var before = StructureStrongholdPieces.ChestCorridor.strongholdChestContents;
        try {
            StructureStrongholdPieces.ChestCorridor.strongholdChestContents = ChestGenHooks.getItems(ChestGenHooks.STRONGHOLD_CORRIDOR, new Random(1));
            assertNull(ChestLootBridge1710.pool(ChestGenHooks.STRONGHOLD_CORRIDOR, VanillaRegistries.createLookup()));
        } finally {
            StructureStrongholdPieces.ChestCorridor.strongholdChestContents = before;
        }
    }

    /** 1.7.10 asked for the entry's item alone. */
    @Test
    void aTemplateOfSizeZeroIsAnEntry() {
        var info = ChestGenHooks.getInfo(ChestGenHooks.DUNGEON_CHEST);
        info.addItem(new WeightedRandomChestContent(new ItemStack(Items.nether_star, 0), 2, 2, 7));
        assertEquals(17, info.getItems(new Random(1)).length);
        assertEquals(2, ChestGenHooks.generateStacks(new Random(1), new ItemStack(Items.nether_star, 0), 2, 2)[0].mcc$count());
        assertNotNull(ChestLootBridge1710.pool(ChestGenHooks.DUNGEON_CHEST, VanillaRegistries.createLookup()));
    }

    /** Without a mod that asks, a loot table is built without the old lists. */
    @Test
    void readingATableMakesNoList() throws Exception {
        var f = ChestGenHooks.class.getDeclaredField("chestInfo");
        f.setAccessible(true);
        var all = (java.util.Map<?, ?>) f.get(null);
        var kept = new java.util.HashMap<Object, Object>(all);
        all.clear();
        try {
            assertNull(ChestLootBridge1710.pool(ChestGenHooks.MINESHAFT_CORRIDOR, VanillaRegistries.createLookup()));
            assertEquals(java.util.Set.of(), all.keySet());
        } finally {
            @SuppressWarnings("unchecked") var back = (java.util.Map<Object, Object>) all;
            back.putAll(kept);
        }
    }

    @Test
    void anAdditionComesOnTopOfTheGamesItems() {
        var info = ChestGenHooks.getInfo(ChestGenHooks.DUNGEON_CHEST);
        info.addItem(new WeightedRandomChestContent(new ItemStack(Items.nether_star), 1, 1, 7));
        var items = info.getItems(new Random(1));
        assertEquals(17, items.length);
        assertEquals(127, weight(items));
        assertEquals(Items.nether_star, items[16].theItemId.getItem());
    }

    @Test
    void aModTakesOutAnItemOfTheGame() {
        var info = ChestGenHooks.getInfo(ChestGenHooks.DUNGEON_CHEST);
        info.removeItem(new ItemStack(Items.saddle));
        assertEquals(15, info.getItems(new Random(1)).length);
        info.removeItem(new ItemStack(Items.wheat, 1, 3));
        assertEquals(15, info.getItems(new Random(1)).length, "another damage value");
        info.removeItem(new ItemStack(Items.wheat, 1, 32767));
        assertEquals(14, info.getItems(new Random(1)).length, "any damage value");
        assertEquals(100, weight(info.getItems(new Random(1))));
    }

    @Test
    void anInventoryOfTheModsOwnIsFilled() {
        var bag = new InventoryBasic("bag", false, 27);
        WeightedRandomChestContent.generateChestContents(new Random(4), ChestGenHooks.getItems(ChestGenHooks.DUNGEON_CHEST, new Random(4)), bag,
                ChestGenHooks.getCount(ChestGenHooks.DUNGEON_CHEST, new Random(4)));
        int filled = 0;
        for (int i = 0; i < 27; i++) if (bag.getStackInSlot(i) != null) filled++;
        assertTrue(filled >= 4 && filled <= 8, "eight draws, some into the same slot: " + filled);
    }

    @Test
    void moreThanAStackHoldsComesOneByOne() {
        var saddles = ChestGenHooks.generateStacks(new Random(1), new ItemStack(Items.saddle), 3, 3);
        assertEquals(3, saddles.length);
        for (var s : saddles) assertEquals(1, ItemStack.mcc$get$stackSize(s));
        assertEquals(1, ChestGenHooks.generateStacks(new Random(1), new ItemStack(Items.wheat), 3, 3).length);
    }

    /** A fixed amount took a random number as well; without it everything a structure draws after its chest is another. */
    @Test
    void aFixedAmountTakesARandomNumberToo() {
        Random ours = new Random(9), original = new Random(9);
        ChestGenHooks.generateStacks(ours, new ItemStack(Items.wheat), 1, 1);
        original.nextInt(1);
        assertEquals(original.nextLong(), ours.nextLong());
        new WeightedRandomChestContent(new ItemStack(Items.wheat), 1, 1, 1) {
            void draw() {
                generateChestContent(ours, null);
            }
        }.draw();
        original.nextInt(1);
        assertEquals(original.nextLong(), ours.nextLong());
    }

    @Test
    void aCategoryOfAModStartsEmpty() {
        var own = ChestGenHooks.getInfo("lcGameChestsTest");
        assertEquals(0, own.getMin());
        assertEquals(0, own.getMax());
        assertEquals(0, own.getItems(new Random(1)).length);
        assertFalse(own.getCount(new Random(1)) > 0);
        assertNull(own.getOneItem(new Random(1)));
    }
}
