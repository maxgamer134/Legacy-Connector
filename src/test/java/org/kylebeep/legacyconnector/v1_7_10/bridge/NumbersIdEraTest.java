package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_6_4.net.minecraft.util.Ids;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.numbers.WorldNumbers;

/** What mods of 1.6.4 and older save by number and did not number themselves: the world keeps it. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class NumbersIdEraTest {
    private static final class TestBlock extends Block {
        TestBlock() {
            super(Material.rock);
        }
    }

    private final NumbersIdEra lane = new NumbersIdEra("1.6.4");

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    void afresh() throws Exception {
        forget();
        Ids.enter("1.6.4", null);
    }

    @AfterEach
    void forgetAll() throws Exception {
        forget();
    }

    private static void forget() throws Exception {
        var m = Ids.class.getDeclaredMethod("forgetForTest");
        m.setAccessible(true);
        m.invoke(null);
    }

    private static Item item(net.minecraft.world.item.Item modern) {
        return ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(modern)).getItem();
    }

    private static Block block(net.minecraft.world.level.block.Block modern) {
        return BlockBridge.legacyBlock(modern.defaultBlockState());
    }

    /** The tables as they are saved and read again. */
    private Map<String, WorldNumbers.Saved> saved(Map<String, WorldNumbers> tables) {
        Map<String, WorldNumbers.Saved> out = new HashMap<>();
        tables.forEach((name, t) -> out.put(name, t.saved()));
        lane.growing().forEach((name, numbers) -> out.put(name, new WorldNumbers.Saved(numbers, Map.of())));
        return out;
    }

    private static WorldNumbers.Saved one(String name, int number) {
        return new WorldNumbers.Saved(Map.of(name, number), Map.of());
    }

    @Test
    void theOrderOfAskingDoesNotMatter() throws Exception {
        int elytra = Ids.itemId(item(Items.ELYTRA)), trident = Ids.itemId(item(Items.TRIDENT)), calcite = Ids.blockId(block(Blocks.CALCITE));
        afresh();
        assertEquals(calcite, Ids.blockId(block(Blocks.CALCITE)));
        assertEquals(trident, Ids.itemId(item(Items.TRIDENT)));
        assertEquals(elytra, Ids.itemId(item(Items.ELYTRA)));
        lane.use(lane.build(Map.of(), false), true);
        assertEquals(elytra, Ids.itemId(item(Items.ELYTRA)), "what a mod was told while it loaded");
        assertEquals(calcite, Ids.blockId(block(Blocks.CALCITE)));
    }

    @Test
    void theWorldsNumberCountsWhileItIsOpen() {
        Item elytra = item(Items.ELYTRA);
        int start = Ids.itemId(elytra);
        assertNotEquals(9000, start);
        var tables = lane.build(Map.of("item", one("minecraft:elytra", 9000)), false);
        lane.use(tables, true);
        assertEquals(9000, Ids.itemId(elytra));
        assertSame(elytra, Ids.item(9000));
        assertSame(elytra, Ids.itemsList()[9000]);
        assertNull(Ids.itemsList()[start]);
        lane.use(null, true);
        assertEquals(start, Ids.itemId(elytra));
        assertSame(elytra, Ids.itemsList()[start]);
        assertNull(Ids.itemsList()[9000]);
    }

    @Test
    void whatAModAskedForIsInTheListsAfterARestart() throws Exception {
        var tables = lane.build(Map.of(), false);
        lane.use(tables, true);
        int trident = tables.get("item").saved().numbers().get("minecraft:trident"), elytra = tables.get("item").saved().numbers().get("minecraft:elytra");
        assertNull(Ids.itemsList()[trident], "mods walk the list: only what one asked for");
        assertEquals(trident, Ids.itemId(item(Items.TRIDENT)));
        var file = saved(tables);
        afresh();
        lane.use(lane.build(file, false), true);
        assertSame(item(Items.TRIDENT), Ids.itemsList()[trident]);
        assertNull(Ids.itemsList()[elytra]);
        assertSame(item(Items.ELYTRA), Ids.item(elytra), "a number read from a tag");
    }

    @Test
    void aModsConfigGoesBeforeTheWorld() {
        Item mods = new Item();
        Ids.claimItem(mods, 9000 - 256);
        var tables = lane.build(Map.of("item", one("minecraft:elytra", 9000)), false);
        lane.use(tables, true);
        assertSame(mods, Ids.item(9000));
        int elytra = Ids.itemId(item(Items.ELYTRA));
        assertNotEquals(9000, elytra);
        assertEquals(elytra, tables.get("item").saved().numbers().get("minecraft:elytra"));
        assertFalse(tables.get("item").saved().numbers().containsValue(9000));
    }

    @Test
    void whatTheLayerNumberedMakesRoomForAMod() {
        Block calcite = block(Blocks.CALCITE);
        int id = Ids.blockId(calcite);
        assertTrue(Ids.blockIdFree(id), "for a mod it is free");
        var mods = new TestBlock();
        Ids.claimBlock(mods, id);
        assertSame(mods, Ids.block(id));
        int now = Ids.blockId(calcite);
        assertTrue(now > 0 && now != id);
        assertSame(calcite, Ids.block(now));
    }

    @Test
    void aBlockAndItsItemShareANumber() {
        var tables = lane.build(Map.of(), false);
        lane.use(tables, true);
        for (var modern : BuiltInRegistries.BLOCK) {
            // (another test's blocks stay in the registry and were never numbered)
            if (!BuiltInRegistries.BLOCK.getKey(modern).getNamespace().equals("minecraft")) continue;
            Block b = block(modern);
            if (b == legacyconnector.v1_7_10.net.minecraft.init.Blocks.air) continue;
            int id = Ids.blockId(b);
            assertTrue(id > 0 && id < 4096, modern + " " + id);
            assertSame(b, Ids.block(id), modern + " " + id);
        }
        Item calcite = item(Items.CALCITE);
        assertEquals(Ids.blockId(block(Blocks.CALCITE)), Ids.itemId(calcite));
        assertSame(calcite, Ids.item(Ids.itemId(calcite)));
    }

    @Test
    void theNumberOfAGoneItemIsNobodys() {
        int free = NumbersIdEra.first("minecraft:elytra", BuiltInRegistries.ITEM.getId(Items.ELYTRA), false);
        var tables = lane.build(Map.of("item", one("gone:thing", free)), false);
        assertEquals(free, tables.get("item").saved().numbers().get("gone:thing"));
        lane.use(tables, true);
        assertNotEquals(free, Ids.itemId(item(Items.ELYTRA)));
        assertNull(Ids.item(free));
    }

    /** Builds from before the tables: the highest free number for whatever was asked for next. */
    @Test
    void aWorldOfAnEarlierBuildKeepsWhatWasAskedForWhileLoading() throws Exception {
        Item trident = item(Items.TRIDENT), elytra = item(Items.ELYTRA);
        Block calcite = block(Blocks.CALCITE), tuff = block(Blocks.TUFF);
        Ids.itemId(trident);
        Ids.blockId(tuff);
        Ids.itemId(elytra);
        Ids.blockId(calcite);
        lane.use(lane.build(Map.of(), true), true);
        assertEquals(31999, Ids.itemId(trident));
        assertEquals(31998, Ids.itemId(elytra));
        assertEquals(4095, Ids.blockId(tuff));
        assertEquals(4094, Ids.blockId(calcite));
        assertSame(calcite, Ids.block(4094));
        assertSame(elytra, Ids.item(31998));
        // asked for in play and in the next start in another order: the same
        var file = saved(lane.build(Map.of(), true));
        afresh();
        Ids.blockId(calcite);
        Ids.itemId(elytra);
        lane.use(lane.build(file, false), true);
        assertEquals(4094, Ids.blockId(calcite));
        assertEquals(31999, Ids.itemId(trident));
    }

    /** Bark is a second item of the logs' block: the block's number belongs to the block's own item, whichever joins first. */
    @Test
    void aSecondItemOfABlockKeepsItsOwnNumber() throws Exception {
        Item bark = item(Items.ACACIA_WOOD);
        Block log = block(Blocks.ACACIA_LOG);
        assertSame(log, ((legacyconnector.v1_7_10.net.minecraft.item.ItemBlock) bark).mcc$block());
        Item logs = ItemBridge.fromBlock(log);
        assertNotSame(logs, bark);
        var tables = lane.build(Map.of("block", one("minecraft:log2", 4000), "item", one("minecraft:acacia_wood", 9000)), false);
        lane.use(tables, true);
        assertEquals(9000, Ids.itemId(bark), "asked for in play");
        assertEquals(4000, Ids.blockId(log));
        assertSame(logs, Ids.item(4000));
        var file = saved(tables);
        afresh();
        lane.use(lane.build(file, false), true);
        assertSame(logs, Ids.item(4000), "as the world opens");
        assertSame(bark, Ids.item(9000));
        assertEquals(4000, Ids.itemId(logs));
    }

    @Test
    void aSecondItemOfABlockNeverTakesTheBlocksNumber() {
        Item bark = item(Items.ACACIA_WOOD);
        Block log = block(Blocks.ACACIA_LOG);
        int second = Ids.itemId(bark), number = Ids.blockId(log);
        assertNotEquals(number, second);
        assertEquals(number, Ids.itemId(ItemBridge.fromBlock(log)), "though it was asked for later");
        assertSame(ItemBridge.fromBlock(log), Ids.item(number));
        assertSame(bark, Ids.item(second));
    }

    /** Builds from before the tables gave the block's number to the first of its items that was asked for. */
    @Test
    void anEarlierWorldKeepsWhicheverItemHadTheBlocksNumber() throws Exception {
        Item bark = item(Items.ACACIA_WOOD);
        Block log = block(Blocks.ACACIA_LOG);
        Ids.itemId(bark);
        Ids.itemId(ItemBridge.fromBlock(log));
        Item logs = ItemBridge.fromBlock(log);
        assertEquals(Map.of(log, 4095, bark, 4095, logs, 31999), new HashMap<>(Ids.earlier("1.6.4", true)));
        var tables = lane.build(Map.of(), true);
        lane.use(tables, true);
        for (int start = 0; start < 3; start++) {
            assertSame(bark, Ids.item(4095), "start " + start);
            assertSame(bark, Ids.itemsList()[4095], "start " + start);
            assertSame(log, Ids.block(4095), "start " + start);
            assertSame(logs, Ids.item(31999), "start " + start);
            assertEquals(31999, Ids.itemId(logs), "start " + start);
            assertEquals(4095, Ids.itemId(bark), "start " + start);
            var file = saved(tables);
            afresh();
            if (start == 1) Ids.itemsList(); // walked before the world opens
            if (start == 1) Ids.itemId(logs);
            lane.use(tables = lane.build(file, false), true);
        }
    }

    /** What 1.7.10 had and this version did not is in the world's table like the present game's own: found by its number before anyone asks for it. */
    @Test
    void whatCameBetweenThisVersionAnd1710IsInTheTable() throws Exception {
        var tables = lane.build(Map.of(), false);
        lane.use(tables, true);
        Map<Integer, Object> all = new HashMap<>();
        Map<Object, Object> today = new java.util.IdentityHashMap<>();
        for (var modern : BuiltInRegistries.BLOCK) {
            // (another test's blocks stay in the registry and were never numbered)
            if (!BuiltInRegistries.BLOCK.getKey(modern).getNamespace().equals("minecraft")) continue;
            all.put(Ids.blockId(block(modern)), block(modern));
            today.putIfAbsent(block(modern), modern);
        }
        for (var modern : BuiltInRegistries.ITEM) {
            // (another test's items stay in the registry too; some were registered past the bridge and have no name)
            if (modern == Items.AIR || item(modern) == null || !BuiltInRegistries.ITEM.getKey(modern).getNamespace().equals("minecraft")) continue;
            all.put(1_000_000 + Ids.itemId(item(modern)), item(modern));
            today.putIfAbsent(item(modern), BuiltInRegistries.ITEM.getKey(modern) + " " + modern.getClass().getName());
        }
        var file = saved(tables);
        afresh();
        lane.use(lane.build(file, false), true);
        java.util.List<String> wrong = new java.util.ArrayList<>();
        all.forEach((n, o) -> {
            Object now = n >= 1_000_000 ? Ids.item(n - 1_000_000) : Ids.block(n);
            if (n != 0 && now != o) wrong.add(n + " " + NumbersIdEra.nameOf(o) + " (" + today.get(o) + ") -> " + (now == null ? null : NumbersIdEra.nameOf(now)));
        });
        assertEquals(java.util.List.of(), wrong);
    }

    /** Another mod asks for the concrete Et Futurum left out: then all concrete of the game is that one block, which the table only knows by the game's name. */
    @Test
    void whatStandsForAModsLeftOutCopiesKeepsItsNumber() throws Exception {
        var switches = org.kylebeep.legacyconnector.core.flags.Flags.BACKPORT_COPIES;
        try {
            switches.set("etfuturum");
            Block concrete = BlockBridge.byName("etfuturum:concrete");
            assertSame(concrete, block(Blocks.LIME_CONCRETE));
            int start = Ids.blockId(concrete);
            var tables = lane.build(Map.of(), false);
            lane.use(tables, true);
            assertEquals(start, Ids.blockId(concrete), "what a mod was told while it loaded");
            var file = saved(tables);
            afresh();
            lane.use(lane.build(file, false), true);
            assertSame(concrete, Ids.block(start), "before anyone asks for it");
            assertSame(Item.getItemFromBlock(concrete), Ids.item(start));
        } finally {
            switches.clear();
        }
    }

    /** The old game's stone_stairs were the cobblestone ones, today's are others: a name both have is not one thing. */
    @Test
    void aBlockOfTodayWithANameOfTheOldGameHasItsOwnNumber() throws Exception {
        Block cobblestone = block(Blocks.COBBLESTONE_STAIRS), stone = block(Blocks.STONE_STAIRS);
        assertNotSame(cobblestone, stone);
        assertEquals(NumbersIdEra.nameOf(cobblestone), NumbersIdEra.nameOf(stone));
        var tables = lane.build(Map.of(), false);
        lane.use(tables, true);
        int number = Ids.blockId(stone);
        assertEquals(67, Ids.blockId(cobblestone));
        assertNotEquals(67, number);
        var file = saved(tables);
        afresh();
        lane.use(lane.build(file, false), true);
        assertSame(stone, Ids.block(number), "before anyone asks for it");
        assertSame(cobblestone, Ids.block(67));
        // the item is the old game's to a mod, so that its machines take it; a saved stack says which one it was (SameLook1710Test)
        assertSame(item(Items.COBBLESTONE_STAIRS), item(Items.STONE_STAIRS));
        assertEquals(67, Ids.itemId(item(Items.STONE_STAIRS)));
    }

    /** A config claims the number the world had given a block whose item has another one: the block gets a new number, not none. */
    @Test
    void aBlockWhoseNumberAConfigClaimsNowGetsAnother() throws Exception {
        Block log = block(Blocks.ACACIA_LOG);
        Item logs = ItemBridge.fromBlock(log);
        var mods = new TestBlock();
        Ids.claimBlock(mods, 4000);
        var tables = lane.build(Map.of("block", one("minecraft:log2", 4000), "item", one("minecraft:log2", 9001)), false);
        Integer number = tables.get("block").saved().numbers().get("minecraft:log2");
        assertNotNull(number, "the block is in the world's table");
        assertNotEquals(4000, number);
        lane.use(tables, true);
        assertSame(mods, Ids.block(4000));
        assertSame(log, Ids.block(number));
        assertEquals(9001, Ids.itemId(logs));
    }

    /** After a start nothing is made yet, and a world's stacks may ask for the block's item before anyone asks for the seeds. */
    @Test
    void theBlocksItemIsTheItemWhicheverIsAskedFirst() throws Exception {
        Block crop = block(Blocks.PITCHER_CROP);
        for (boolean blockFirst : new boolean[] {true, false}) {
            for (String map : new String[] {"BY_NAME", "NAMES", "BLOCK_ITEMS", "ITEM_BLOCKS", "LEGACY_OF_MODERN"}) {
                var f = ItemBridge.class.getDeclaredField(map);
                f.setAccessible(true);
                var made = (Map<?, ?>) f.get(null);
                java.util.List<Object> gone = new java.util.ArrayList<>();
                made.forEach((k, v) -> {
                    if (k == crop || v == crop || k == Items.PITCHER_POD || k.equals("minecraft:pitcher_pod") || "minecraft:pitcher_pod".equals(v)) gone.add(k);
                });
                gone.forEach(made::remove);
            }
            Item first = blockFirst ? ItemBridge.fromBlock(crop) : item(Items.PITCHER_POD);
            assertSame(first, blockFirst ? item(Items.PITCHER_POD) : ItemBridge.fromBlock(crop), "block first " + blockFirst);
            assertEquals("minecraft:pitcher_pod", ItemBridge.nameOf(first));
        }
    }

    /** An item only the modern game has goes with its block though it is called otherwise. */
    @Test
    void theItemOfAModernBlockHasItsNumberWhateverItIsCalled() throws Exception {
        Item berries = item(Items.SWEET_BERRIES);
        Block bush = block(Blocks.SWEET_BERRY_BUSH);
        for (boolean open : new boolean[] {false, true}) {
            for (boolean walked : new boolean[] {false, true}) {
                afresh();
                if (open) lane.use(lane.build(Map.of(), false), true);
                int number = walked ? Ids.blockId(bush) : 0;
                if (walked) Ids.itemsList();
                String when = "world " + open + ", walked " + walked;
                assertEquals(Ids.itemId(berries), Ids.blockId(bush), when);
                assertSame(berries, Ids.item(Ids.blockId(bush)), when);
                if (walked) assertEquals(number, Ids.itemId(berries), when);
            }
        }
        var tables = lane.build(Map.of(), false);
        lane.use(tables, true);
        int number = Ids.itemId(berries);
        var file = saved(tables);
        afresh();
        lane.use(lane.build(file, false), true);
        assertSame(berries, Ids.item(number), "after a restart");
    }

    /** The error in the log is for a mod's own thing that had to stand elsewhere, not for what goes with a block or has two places. */
    @Test
    void onlyWhatAModNumberedIsReportedAsMoved() {
        for (var modern : new net.minecraft.world.level.block.Block[] {Blocks.CALCITE, Blocks.ACACIA_LOG, Blocks.TUFF}) {
            Ids.blockId(block(modern));
            Ids.itemsList();
        }
        assertEquals(Map.of(), Ids.earlier("1.6.4", false));
        var mods = new TestBlock();
        Ids.claimBlock(mods, 4095); // calcite had it by then
        assertEquals(java.util.Set.of(mods), Ids.earlier("1.6.4", false).keySet().stream().filter(o -> o instanceof Block).collect(java.util.stream.Collectors.toSet()));
    }

    @Test
    void aNewWorldHasNothingOfTheEarlierOrder() {
        int calcite = Ids.blockId(block(Blocks.CALCITE));
        assertNotEquals(4095, calcite);
        lane.use(lane.build(Map.of(), false), true);
        assertEquals(calcite, Ids.blockId(block(Blocks.CALCITE)));
    }
}
