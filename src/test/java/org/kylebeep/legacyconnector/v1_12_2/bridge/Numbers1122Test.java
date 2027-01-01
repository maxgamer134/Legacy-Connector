package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLModIdMappingEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.numbers.WorldNumbers;

/** 1.12.2 mods save numbers of blocks and items: the game's own are 1.12.2's, all others stay as the world has them. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class Numbers1122Test {
    private static final ResourceLocation ITEMS = new ResourceLocation("minecraft", "items"), BLOCKS = new ResourceLocation("minecraft", "blocks");
    private final List<FMLModIdMappingEvent> told = new ArrayList<>();
    private final Numbers1122 lane = new Numbers1122(told::add);
    private final List<ResourceLocation> added = new ArrayList<>();

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @AfterEach
    void start() {
        lane.use(null, false);
        Registries1122.BLOCKS.mcc$forgetEarlier();
        Registries1122.ITEMS.mcc$forgetEarlier();
        for (var name : added) {
            Registries1122.ITEMS.remove(name);
            Registries1122.BLOCKS.remove(name);
        }
    }

    private Item item(String name) {
        Item item = new Item();
        item.setRegistryName("numbers1122", name);
        Registries1122.ITEMS.registerVanilla(item);
        added.add(item.getRegistryName());
        return item;
    }

    private Block block(String name) {
        Block block = new Block(Material.ROCK);
        block.setRegistryName("numbers1122", name);
        Registries1122.BLOCKS.registerVanilla(block);
        added.add(block.getRegistryName());
        return block;
    }

    private static Item modern(net.minecraft.world.item.Item item) {
        return Stacks1122.fromModern(new net.minecraft.world.item.ItemStack(item)).getItem();
    }

    private static WorldNumbers.Saved saved(String name, int number) {
        return new WorldNumbers.Saved(Map.of(name, number), Map.of());
    }

    @Test
    void theGamesOwnHaveTheNumbersOf1122() {
        assertEquals(0, Block.getIdFromBlock(Blocks.AIR));
        assertEquals(1, Block.getIdFromBlock(Blocks.STONE));
        assertSame(Blocks.ANVIL, Block.getBlockById(145));
        assertSame(Blocks.AIR, Block.getBlockById(31999), "a number nothing has: air, as the registry answered");
        assertEquals(264, Item.getIdFromItem(Items.DIAMOND));
        assertSame(Items.DIAMOND, Item.getItemById(264));
        assertEquals(1, Item.getIdFromItem(Item.getItemFromBlock(Blocks.STONE)));
        assertEquals(2256, Item.getIdFromItem(Items.RECORD_13));
        assertEquals(1 + (3 << 12), Block.getStateId(Blocks.STONE.getStateFromMeta(3)));
        assertNull(Item.getItemById(9), "water was no item");
        List<String> wrong = new ArrayList<>();
        VanillaNumbers1122.BLOCKS.forEach((name, n) -> {
            Block b = Block.getBlockById(n);
            if (b == null || Block.getIdFromBlock(b) != n) wrong.add("block " + name + " " + n + " " + b);
        });
        VanillaNumbers1122.ITEMS.forEach((name, n) -> {
            Item i = Item.getItemById(n);
            if (n != 0 && (i == null || Item.getIdFromItem(i) != n)) wrong.add("item " + name + " " + n + " " + i);
        });
        assertEquals(List.of(), wrong);
    }

    /** As if nobody had asked for it yet. */
    @SuppressWarnings("unchecked")
    private static void forget(net.minecraft.world.item.Item modern, String... names) throws Exception {
        for (String field : new String[] {"STAND_INS", "ITEM_REVERSE"}) {
            var f = Vanilla1122.class.getDeclaredField(field);
            f.setAccessible(true);
            ((Map<Object, Object>) f.get(null)).remove(modern);
        }
        for (String name : names) Registries1122.ITEMS.remove(new ResourceLocation("minecraft", name));
    }

    /** Whoever comes first: a stack of today's magma block, the wrapper of its item, or the old name. */
    @Test
    void aRenamedBlocksItemIsOneItemWithTheOldNumber() throws Exception {
        var modern = net.minecraft.world.item.Items.MAGMA_BLOCK;
        for (int first = 0; first < 4; first++) {
            forget(modern, "magma", "magma_block");
            Item item = first == 0 ? modern(modern) : first == 1 ? Vanilla1122.itemForModern(modern) : first == 2 ? Item.getItemById(213) : modern(modern);
            if (first == 3) Vanilla1122.itemForModern(modern); // the stand-in joins the registry before the old name is asked for
            assertEquals(213, Item.getIdFromItem(item), "first " + first);
            assertSame(item, Item.getItemById(213), "first " + first);
            assertSame(item, Item.getByNameOrId("minecraft:magma"), "first " + first);
            assertSame(item, Item.getItemFromBlock(Blocks.MAGMA), "first " + first);
            assertSame(item, modern(modern), "first " + first);
            assertEquals(213, Item.getIdFromItem(item), "first " + first);
        }
    }

    /** 1.12.2's snow was the block, today's is the layer. */
    @Test
    void anItemOfTodayDoesNotTakeTheOldNameOfAnother() throws Exception {
        var layer = net.minecraft.world.item.Items.SNOW;
        var block = net.minecraft.world.item.Items.SNOW_BLOCK;
        for (int first = 0; first < 3; first++) {
            forget(layer, "snow", "snow_layer", "snow_block");
            forget(block);
            Item item = first == 0 ? modern(layer) : first == 1 ? Vanilla1122.itemForModern(layer) : Item.getItemById(78);
            assertEquals(78, Item.getIdFromItem(item), "first " + first);
            assertSame(item, Item.getItemById(78), "first " + first);
            Item other = Item.getItemById(80);
            assertSame(block, other.mcc$vanillaModern, "first " + first);
            assertEquals(80, Item.getIdFromItem(other), "first " + first);
            assertSame(other, modern(block), "first " + first);
        }
    }

    /** Today's melon is the block, 1.12.2's was the slice, which is there from the start. */
    @Test
    void theMelonBlockIsNotTheSlice() throws Exception {
        var modern = net.minecraft.world.item.Items.MELON;
        for (int first = 0; first < 3; first++) {
            forget(modern, "melon_block");
            Item item = first == 0 ? modern(modern) : first == 1 ? Vanilla1122.itemForModern(modern) : Item.getItemById(103);
            assertEquals(103, Item.getIdFromItem(item), "first " + first);
            assertSame(item, Item.getItemById(103), "first " + first);
            assertSame(Items.MELON, Item.getItemById(360));
            assertEquals(360, Item.getIdFromItem(Items.MELON));
        }
    }

    /** Builds from before the tables counted the entries: a mod's number in their worlds stays. */
    @Test
    void theEntriesBeforeAModsItemAreAsMany() throws Exception {
        var modern = net.minecraft.world.item.Items.MAGMA_BLOCK;
        int[] more = new int[3];
        for (int first = 0; first < 3; first++) {
            forget(modern, "magma", "magma_block");
            Registries1122.ITEMS.mcc$forgetEarlier();
            int before = Registries1122.ITEMS.mcc$earlier().size();
            if (first == 0) modern(modern); // a stand-in, one entry when its old name is asked for
            if (first == 1) Vanilla1122.itemForModern(modern); // one, and another for the old name
            if (first == 2) { // one, and none for the old name
                modern(modern);
                Vanilla1122.itemForModern(modern);
            }
            Item.getByNameOrId("minecraft:magma");
            Registries1122.ITEMS.mcc$forgetEarlier();
            more[first] = Registries1122.ITEMS.mcc$earlier().size() - before;
        }
        assertArrayEquals(new int[] {1, 2, 1}, more);
    }

    @Test
    void everyModernOneComesBackFromItsNumber() {
        List<String> wrong = new ArrayList<>(); // all of them in one run
        for (boolean open : new boolean[] {false, true}) {
            if (open) lane.use(lane.build(Map.of(), false), true);
            for (var m : BuiltInRegistries.ITEM) {
                if (!BuiltInRegistries.ITEM.getKey(m).getNamespace().equals("minecraft")) continue; // what other tests registered
                Item i = modern(m);
                if (i == null || m == net.minecraft.world.item.Items.AIR) continue;
                int n = Item.getIdFromItem(i);
                if (n <= 0 || n >= 32000 || Item.getItemById(n) != i) wrong.add("item " + m + " " + n + " " + open);
            }
            for (var m : BuiltInRegistries.BLOCK) {
                if (!BuiltInRegistries.BLOCK.getKey(m).getNamespace().equals("minecraft")) continue; // what other tests registered
                var state = StatesBridge1122.toLegacy(m.defaultBlockState());
                if (state == null || state.getBlock() == Blocks.AIR) continue;
                int n = Block.getIdFromBlock(state.getBlock());
                if (n <= 0 || open && n >= 4096 || Block.getBlockById(n) != state.getBlock()) wrong.add(m + " " + n + " " + open);
            }
        }
        assertEquals(List.of(), wrong);
    }

    /** An item of a mod that does not run, for its add-ons: the layer makes it and registers nothing (the seared blocks beside a native Tinkers). */
    @Test
    void whatOnlyAnswersToItsNameHasANumberToo() {
        Item item = new Item();
        var name = new ResourceLocation("numbers1122", "answered_item");
        item.setRegistryName(name);
        int entries = Registries1122.ITEMS.getValues().size();
        Registries1122.ITEMS.answer(name, item);
        Block block = new Block(Material.ROCK);
        var blockName = new ResourceLocation("numbers1122", "answered_block");
        block.setRegistryName(blockName);
        Registries1122.BLOCKS.answer(blockName, block);
        assertEquals(entries, Registries1122.ITEMS.getValues().size(), "it is still no entry");
        int start = Item.getIdFromItem(item);
        assertTrue(start >= 4096, "" + start);
        assertSame(item, Item.getItemById(start));
        assertSame(block, Block.getBlockById(Block.getIdFromBlock(block)));
        lane.use(lane.build(Map.of("item", saved("numbers1122:answered_item", 9001), "block", saved("numbers1122:answered_block", 3001)), false), true);
        assertEquals(9001, Item.getIdFromItem(item));
        assertSame(item, Item.getItemById(9001));
        assertEquals(3001, Block.getIdFromBlock(block));
        assertSame(block, Block.getBlockById(3001));
        lane.use(lane.build(Map.of(), true), true); // of an earlier build, which gave it none
        int now = Item.getIdFromItem(item);
        assertTrue(now > 0 && now < 32000, "" + now);
        assertSame(item, Item.getItemById(now));
    }

    /** Read from the world first, or made with its item first: a mod that kept the one compares it with the other. */
    @Test
    void aBlockOfTodayIsOneObject() throws Exception {
        var modern = net.minecraft.world.level.block.Blocks.BARREL;
        for (boolean worldFirst : new boolean[] {true, false}) {
            for (String field : new String[] {"STAND_IN_BLOCKS", "BLOCK_REVERSE"}) {
                var f = Vanilla1122.class.getDeclaredField(field);
                f.setAccessible(true);
                ((Map<?, ?>) f.get(null)).remove(modern);
            }
            Registries1122.BLOCKS.remove(new ResourceLocation("minecraft", "barrel"));
            Block first = worldFirst ? StatesBridge1122.legacyBlock(modern.defaultBlockState()) : Vanilla1122.blockForModern(modern);
            assertSame(first, worldFirst ? Vanilla1122.blockForModern(modern) : Vanilla1122.standInBlock(modern));
            assertSame(first, StatesBridge1122.legacyBlock(modern.defaultBlockState()));
            assertSame(first, Block.getBlockById(Block.getIdFromBlock(first)));
        }
    }

    @Test
    void modsGetTheNextFreeNumbersInTheirOrder() {
        Item a = item("a"), b = item("b");
        Block c = block("c"), d = block("d");
        int first = Item.getIdFromItem(a);
        assertTrue(first >= 4096);
        assertEquals(first + 1, Item.getIdFromItem(b));
        assertTrue(Block.getIdFromBlock(c) >= 256 && Block.getIdFromBlock(c) < 4096);
        assertEquals(Block.getIdFromBlock(c) + 1, Block.getIdFromBlock(d));
        assertSame(b, Item.getItemById(first + 1));
    }

    @Test
    void anOpenWorldsNumbersCount() {
        Item a = item("e");
        Block c = block("f");
        int startA = Item.getIdFromItem(a), startC = Block.getIdFromBlock(c);
        lane.use(lane.build(Map.of("item", saved("numbers1122:e", 9000), "block", saved("numbers1122:f", 3000)), false), true);
        assertEquals(9000, Item.getIdFromItem(a));
        assertSame(a, Item.getItemById(9000));
        assertNotSame(a, Item.getItemById(startA));
        assertEquals(3000 + (5 << 12), Block.getStateId(c.getDefaultState()) + (5 << 12));
        assertSame(c, Block.getBlockById(3000));
        var event = told.get(0);
        assertFalse(event.isFrozen);
        var remap = event.getRemaps(ITEMS).stream().filter(r -> r.key.equals(a.getRegistryName())).findFirst().orElseThrow();
        assertEquals(startA, remap.oldId);
        assertEquals(9000, remap.newId);
        assertTrue(event.getRemaps(BLOCKS).stream().anyMatch(r -> r.key.equals(c.getRegistryName()) && r.newId == 3000));
        assertEquals(1, event.remappedIds.stream().filter(r -> r.tag.equals("numbers1122:e")).count(), "as 1.8.9 to 1.11.2 mods read it");
        lane.use(null, true);
        assertEquals(startA, Item.getIdFromItem(a));
        assertEquals(startC, Block.getIdFromBlock(c));
        assertTrue(told.get(1).isFrozen);
        assertTrue(told.get(1).getRegistries().isEmpty());
    }

    @Test
    void anotherModBeforeItChangesNothing() {
        item("g");
        var first = lane.build(Map.of(), false);
        Map<String, WorldNumbers.Saved> file = new HashMap<>();
        first.forEach((name, t) -> file.put(name, t.saved()));
        lane.use(first, false);
        int crimson = Item.getIdFromItem(modern(net.minecraft.world.item.Items.CRIMSON_STEM));
        lane.use(null, false);
        item("h");
        lane.use(lane.build(file, false), false);
        assertEquals(crimson, Item.getIdFromItem(modern(net.minecraft.world.item.Items.CRIMSON_STEM)));
        assertNotEquals(crimson, Item.getIdFromItem(Item.REGISTRY.getObject(new ResourceLocation("numbers1122", "h"))));
    }

    @Test
    void aGoneModsNumberIsNobodys() {
        Item a = item("i");
        int start = Item.getIdFromItem(a);
        lane.use(lane.build(Map.of("item", saved("gone:thing", start)), false), false);
        assertNotEquals(start, Item.getIdFromItem(a));
        assertNull(Item.getItemById(start));
    }

    /** Builds from before the tables numbered everything, the game's own too, by its place in the registry as it was filled: not the order {@code getKeys} lists, which is that of the numbers since. */
    private static Map<String, Integer> places(Object registry) throws Exception {
        Map<String, Integer> out = new java.util.LinkedHashMap<>();
        var filled = registry.getClass().getDeclaredField("byName");
        filled.setAccessible(true);
        for (Object name : ((Map<?, ?>) filled.get(registry)).keySet()) out.put(name.toString(), out.size());
        return out;
    }

    private static boolean twin(String name) {
        return name.equals("minecraft:lit_redstone_lamp") || name.equals("minecraft:lit_redstone_ore");
    }

    private void check(Map<String, Integer> blocks, Map<String, Integer> items) {
        List<String> wrong = new ArrayList<>();
        blocks.forEach((name, n) -> {
            Block b = Block.REGISTRY.getObject(new ResourceLocation(name));
            if (Block.getIdFromBlock(b) != n || Block.getBlockById(n) != b) wrong.add("block " + name + " " + n + " " + Block.getIdFromBlock(b));
        });
        items.forEach((name, n) -> {
            Item i = Item.REGISTRY.getObject(new ResourceLocation(name));
            // a lit lamp's item was a second object of the lamp's in those builds, with a number of its own; today it is the lamp's, which answers with the lamp's
            Integer own = twin(name) ? items.get(i.getRegistryName().toString()) : n;
            if (own == null || Item.getIdFromItem(i) != own || Item.getItemById(n) != i) wrong.add("item " + name + " " + n + " " + Item.getIdFromItem(i));
        });
        assertEquals(List.of(), wrong);
    }

    @Test
    void aWorldOfAnEarlierBuildKeepsTheNumbersItHad() throws Exception {
        assertNotNull(Blocks.STONE);
        assertNotNull(Items.DIAMOND);
        Block a = block("j");
        Item b = item("k");
        Item.getIdFromItem(modern(net.minecraft.world.item.Items.TRIDENT)); // asked for while mods load: it had joined the registry
        assertSame(Items.AIR, Item.getItemFromBlock(Blocks.LIT_REDSTONE_LAMP)); // so had the items of these names, whoever asked
        assertSame(Items.AIR, Item.getItemFromBlock(Blocks.LIT_REDSTONE_ORE));
        assertNotSame(Items.AIR, Item.getItemFromBlock(Blocks.REDSTONE_LAMP));
        assertNotSame(Items.AIR, Item.getItemFromBlock(Blocks.REDSTONE_ORE));
        var blocks = places(Registries1122.BLOCKS);
        var items = places(Registries1122.ITEMS);
        assertTrue(items.containsKey("minecraft:trident"));
        assertTrue(items.containsKey("minecraft:lit_redstone_lamp") && items.containsKey("minecraft:redstone_lamp"));
        int start = Block.getIdFromBlock(a);
        var tables = lane.build(Map.of(), true);
        lane.use(tables, true);
        check(blocks, items);
        assertNotEquals(1, Block.getIdFromBlock(Blocks.STONE), "it never was the original's");
        // the number it had since loading can be the same by chance, with as many blocks registered before it
        assertTrue(start == blocks.get("numbers1122:j") || told.get(0).getRemaps(BLOCKS).stream().anyMatch(r -> r.key.equals(a.getRegistryName()) && r.newId == blocks.get("numbers1122:j")));
        Map<String, WorldNumbers.Saved> file = new HashMap<>();
        tables.forEach((name, t) -> file.put(name, t.saved()));
        lane.use(null, false);
        assertEquals(1, Block.getIdFromBlock(Blocks.STONE));
        // the next start, with one mod more
        Registries1122.BLOCKS.mcc$forgetEarlier();
        Registries1122.ITEMS.mcc$forgetEarlier();
        Block later = block("l");
        Item laterItem = item("m");
        lane.use(lane.build(file, false), false);
        check(blocks, items);
        int n = Block.getIdFromBlock(later), m = Item.getIdFromItem(laterItem);
        assertFalse(blocks.containsValue(n), "a number of its own: " + n);
        assertFalse(items.containsValue(m), "a number of its own: " + m);
        assertSame(later, Block.getBlockById(n));
        assertSame(laterItem, Item.getItemById(m));
        assertSame(b, Item.getItemById(items.get("numbers1122:k")));
    }

    /** The numbers of such a world go by the order the entries joined in, and a mod that walks the registry while it loads lets items join. */
    @Test
    void aWalkOfTheRegistryIsInTheOrderTheNumbersOfEarlierBuildsHave() {
        assertNotNull(Items.DIAMOND);
        for (Registries1122.Reg<?> registry : List.of(Registries1122.BLOCKS, Registries1122.ITEMS)) {
            registry.mcc$forgetEarlier();
            List<String> walked = new ArrayList<>();
            for (var name : registry.getKeys()) walked.add(name.toString());
            walked.retainAll(registry.mcc$earlier().keySet()); // but for second names, which have no number
            assertEquals(new ArrayList<>(registry.mcc$earlier().keySet()), walked);
        }
    }

    /** What the layer itself lets in for an answer has no number there, until a mod asks for it: then the next one, as it had. */
    @Test
    void anItemOnlyTheLayerAskedForMovesNoNumber() {
        assertNotNull(Items.DIAMOND);
        var name = new ResourceLocation("minecraft", "bookshelf");
        Registries1122.ITEMS.remove(name);
        Registries1122.gamesItem("bookshelf");
        item("n");
        assertFalse(Registries1122.ITEMS.mcc$earlier().containsKey("minecraft:bookshelf"));
        Registries1122.ITEMS.mcc$forgetEarlier();
        assertSame(Registries1122.gamesItem("bookshelf"), Registries1122.ITEMS.getValue(name));
        var numbers = Registries1122.ITEMS.mcc$earlier();
        assertEquals(numbers.get("numbers1122:n") + 1, numbers.get("minecraft:bookshelf"));
    }

    /** Every number leads back to what has it, in such a world too. */
    @Test
    void modernOnesHaveNumbersInAWorldOfAnEarlierBuild() {
        lane.use(lane.build(Map.of(), true), false);
        List<String> wrong = new ArrayList<>();
        for (var m : BuiltInRegistries.BLOCK) {
            if (!BuiltInRegistries.BLOCK.getKey(m).getNamespace().equals("minecraft")) continue; // what other tests registered
            var state = StatesBridge1122.toLegacy(m.defaultBlockState());
            if (state == null || state.getBlock() == Blocks.AIR) continue;
            int n = Block.getIdFromBlock(state.getBlock());
            if (n < 0 || Block.getBlockById(n) != state.getBlock()) wrong.add(m + " " + n);
        }
        assertEquals(List.of(), wrong);
    }

    /** The game's items first asked for in such a world: their old numbers are other things there, a mod's items for instance. */
    @Test
    void theGamesItemsFirstAskedForInAWorldOfAnEarlierBuildHaveNumbersOfTheirOwn() throws Exception {
        java.util.Set<Item> constants = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (var f : Items.class.getFields()) if (f.get(null) instanceof Item i) constants.add(i);
        List<String> later = new ArrayList<>();
        for (String name : VanillaNumbers1122.ITEMS.keySet()) {
            Item i = Item.getByNameOrId("minecraft:" + name);
            if (i == null || constants.contains(i) || !(i.mcc$vanillaModern instanceof net.minecraft.world.item.Item m)) continue;
            forget(m, name, BuiltInRegistries.ITEM.getKey(m).getPath());
            later.add(name);
        }
        assertTrue(later.contains("magma") && later.size() > 100, later.toString());
        for (int i = 0; i < 450; i++) item("many" + i);
        lane.use(lane.build(Map.of(), true), false);
        assertNotEquals("minecraft:magma", String.valueOf(Item.getItemById(213).getRegistryName()));
        List<String> wrong = new ArrayList<>();
        Map<Integer, String> had = new HashMap<>();
        for (String name : later) {
            Item i = Item.getByNameOrId("minecraft:" + name);
            int n = Item.getIdFromItem(i);
            String before = had.putIfAbsent(n, name);
            if (n <= 0 || Item.getItemById(n) != i || before != null) wrong.add(name + " " + n + " " + Item.getItemById(n) + " " + before);
        }
        assertEquals(List.of(), wrong);
    }

    /** After a restart another one may have asked first: the item has the number that build gave it under its other name. */
    @Test
    void aWorldOfAnEarlierBuildKnowsAnItemByBothNames() throws Exception {
        var modern = net.minecraft.world.item.Items.MAGMA_BLOCK;
        for (String saved : new String[] {"magma", "magma_block"}) {
            for (int first = 0; first < 4; first++) {
                forget(modern, "magma", "magma_block");
                lane.use(lane.build(Map.of("item earlier", saved("minecraft:" + saved, 5000)), false), false);
                Item item = first == 0 ? modern(modern) : first == 1 ? Vanilla1122.itemForModern(modern) : first == 2 ? Item.getItemById(5000) : Item.getByNameOrId("minecraft:magma");
                assertEquals(5000, Item.getIdFromItem(item), saved + " " + first);
                assertSame(item, Item.getItemById(5000), saved + " " + first);
                assertSame(item, modern(modern), saved + " " + first);
                assertSame(item, Item.getByNameOrId("minecraft:magma"), saved + " " + first);
                lane.use(null, false);
            }
        }
        forget(modern, "magma", "magma_block");
    }

    /** The layer had "snow" in those builds, and whoever asked for the block of that name later got no entry more. */
    @Test
    void snowIsOneEntryForAWorldOfAnEarlierBuild() throws Exception {
        var layer = net.minecraft.world.item.Items.SNOW;
        forget(layer, "snow", "snow_layer", "snow_block");
        forget(net.minecraft.world.item.Items.SNOW_BLOCK);
        Registries1122.ITEMS.mcc$forgetEarlier();
        int before = Registries1122.ITEMS.mcc$earlier().size();
        Item.getIdFromItem(modern(layer));
        Item.getItemById(80);
        Registries1122.ITEMS.mcc$forgetEarlier();
        assertEquals(before + 1, Registries1122.ITEMS.mcc$earlier().size());
        assertTrue(Registries1122.ITEMS.mcc$earlier().containsKey("minecraft:snow_layer"));
    }

    @Test
    void theEventAfterLoadingSaysNothingMoved() {
        lane.loaded();
        assertTrue(told.get(0).isFrozen);
        assertTrue(told.get(0).getRegistries().isEmpty());
    }
}
