package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.EmptyLootItem;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.NumberTablesReset;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ChestLootBridge1710;
import org.kylebeep.legacyconnector.v1_8_9.bridge.ChestLoot189;

/** ChestGenHooks.removeItem and addItem on the game's own items, for the game's real tables: the old game filled the chest from that very list. */
@org.junit.jupiter.api.extension.ExtendWith(NumberTablesReset.class)
class GameChestLootTest {
    private static final String DUNGEON = "dungeonChest", LIBRARY = "strongholdLibrary", MINE = "mineshaftCorridor";
    private static final List<Class<?>> HOOKS = List.of(legacyconnector.v1_7_10.net.minecraftforge.common.ChestGenHooks.class,
            legacyconnector.v1_12_2.net.minecraftforge.common.ChestGenHooks.class);

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    /** The next test asks for its category anew. */
    @AfterEach
    void forget() throws Exception {
        for (Class<?> c : HOOKS) for (String name : new String[] {"chestInfo", "CHEST_INFO"}) {
            try {
                var f = c.getDeclaredField(name);
                f.setAccessible(true);
                for (String category : new String[] {DUNGEON, LIBRARY, MINE}) ((java.util.Map<?, ?>) f.get(null)).remove(category);
            } catch (NoSuchFieldException other) {
                // the other version's name
            }
        }
    }

    private static LootTable table(String path) {
        var found = new ArrayList<LootTable>();
        new net.minecraft.data.loot.packs.VanillaChestLoot(VanillaRegistries.createLookup()).generate((key, builder) -> {
            if (key.location().equals(ResourceLocation.withDefaultNamespace("chests/" + path))) found.add(builder.build());
        });
        return found.get(0);
    }

    private static LootTable written(boolean later, String category, String path) {
        LootTable table = table(path);
        if (later) ChestLoot189.write(category, table, VanillaRegistries.createLookup());
        else ChestLootBridge1710.write(category, table, VanillaRegistries.createLookup());
        return table;
    }

    /** The odds of an item in one draw of the first of the game's pools that has it, by entry. */
    private static List<Double> odds(LootTable table, Item item) {
        for (LootPool pool : table.pools) {
            if (pool.getName() != null && pool.getName().startsWith("legacyconnector:")) continue;
            var odds = new ArrayList<Double>();
            double all = 0;
            for (var e : pool.entries) all += ((LootPoolSingletonContainer) e).weight;
            for (var e : pool.entries) if (e instanceof LootItem i && i.item.value() == item) odds.add(i.weight / all);
            if (!odds.isEmpty()) return odds;
        }
        return List.of();
    }

    /** How much more often bread comes than wheat, whose entry nobody touches. */
    private static double breadToWheat(LootTable table) {
        return odds(table, Items.BREAD).stream().mapToDouble(d -> d).sum() / odds(table, Items.WHEAT).get(0);
    }

    private static int own(LootTable table) {
        return (int) table.pools.stream().filter(p -> p.getName() != null && p.getName().startsWith("legacyconnector:")).count();
    }

    private static void remove(boolean later, String category, String item) {
        if (later) legacyconnector.v1_12_2.net.minecraftforge.common.ChestGenHooks.removeItem(category, later(item));
        else legacyconnector.v1_7_10.net.minecraftforge.common.ChestGenHooks.removeItem(category, old(item));
    }

    private static void add(boolean later, String category, String item, int min, int max, int weight) {
        if (later) legacyconnector.v1_12_2.net.minecraftforge.common.ChestGenHooks.addItem(category,
                new legacyconnector.v1_12_2.net.minecraft.util.WeightedRandomChestContent(later(item), min, max, weight));
        else legacyconnector.v1_7_10.net.minecraftforge.common.ChestGenHooks.addItem(category,
                new legacyconnector.v1_7_10.net.minecraft.util.WeightedRandomChestContent(old(item), min, max, weight));
    }

    private static legacyconnector.v1_7_10.net.minecraft.item.ItemStack old(String item) {
        return new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(switch (item) {
            case "bread" -> legacyconnector.v1_7_10.net.minecraft.init.Items.bread;
            case "saddle" -> legacyconnector.v1_7_10.net.minecraft.init.Items.saddle;
            case "enchanted_book" -> legacyconnector.v1_7_10.net.minecraft.init.Items.enchanted_book;
            case "iron_horse_armor" -> legacyconnector.v1_7_10.net.minecraft.init.Items.iron_horse_armor;
            case "nether_star" -> legacyconnector.v1_7_10.net.minecraft.init.Items.nether_star;
            default -> throw new IllegalArgumentException(item);
        });
    }

    private static legacyconnector.v1_12_2.net.minecraft.item.ItemStack later(String item) {
        return new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(switch (item) {
            case "bread" -> legacyconnector.v1_12_2.net.minecraft.init.Items.BREAD;
            case "saddle" -> legacyconnector.v1_12_2.net.minecraft.init.Items.SADDLE;
            case "enchanted_book" -> legacyconnector.v1_12_2.net.minecraft.init.Items.ENCHANTED_BOOK;
            case "iron_horse_armor" -> legacyconnector.v1_12_2.net.minecraft.init.Items.IRON_HORSE_ARMOR;
            case "nether_star" -> legacyconnector.v1_12_2.net.minecraft.init.Items.NETHER_STAR;
            default -> throw new IllegalArgumentException(item);
        });
    }

    @Test
    void whatAModTakesOutIsGone() {
        for (boolean later : new boolean[] {false, true}) {
            remove(later, DUNGEON, "saddle");
            var table = written(later, DUNGEON, "simple_dungeon");
            assertEquals(List.of(0.0), odds(table, Items.SADDLE), "1.8.9 " + later);
            assertTrue(odds(table("simple_dungeon"), Items.SADDLE).get(0) > 0);
            assertEquals(1, breadToWheat(table) / breadToWheat(table("simple_dungeon")), 1.0E-9);
            assertEquals(0, own(table));
        }
    }

    /** CK-9: put back with half its weight it is half as common, and no second pool of it comes. */
    @Test
    void anItemPutBackRarerIsRarer() {
        for (boolean later : new boolean[] {false, true}) {
            remove(later, DUNGEON, "bread");
            add(later, DUNGEON, "bread", 1, 1, 5);
            var table = written(later, DUNGEON, "simple_dungeon");
            assertEquals(0.5, breadToWheat(table) / breadToWheat(table("simple_dungeon")), 1.0E-9, "1.8.9 " + later);
            assertEquals(0, own(table));
        }
    }

    @Test
    void putBackAsItWasNothingChanges() {
        for (boolean later : new boolean[] {false, true}) {
            remove(later, DUNGEON, "bread");
            add(later, DUNGEON, "bread", 1, 1, 10);
            var table = written(later, DUNGEON, "simple_dungeon");
            assertEquals(odds(table("simple_dungeon"), Items.BREAD), odds(table, Items.BREAD), "1.8.9 " + later);
            assertEquals(0, own(table));
        }
    }

    /** Twice the same entry was twice its weight, not three times. */
    @Test
    void putBackTwiceItIsTwiceAsCommon() {
        for (boolean later : new boolean[] {false, true}) {
            remove(later, DUNGEON, "bread");
            add(later, DUNGEON, "bread", 1, 1, 10);
            add(later, DUNGEON, "bread", 1, 1, 10);
            var table = written(later, DUNGEON, "simple_dungeon");
            assertEquals(2, breadToWheat(table) / breadToWheat(table("simple_dungeon")), 1.0E-9, "1.8.9 " + later);
            assertEquals(0, own(table));
        }
    }

    @Test
    void anotherNumberOfItemsTakesThePlace() {
        for (boolean later : new boolean[] {false, true}) {
            remove(later, DUNGEON, "bread");
            add(later, DUNGEON, "bread", 7, 9, 10);
            var table = written(later, DUNGEON, "simple_dungeon");
            assertEquals(1, breadToWheat(table) / breadToWheat(table("simple_dungeon")), 1.0E-9, "1.8.9 " + later);
            var odds = odds(table, Items.BREAD);
            assertEquals(2, odds.size());
            assertEquals(0, odds.get(0));
            for (LootPool pool : table.pools) for (var e : pool.entries) {
                if (!(e instanceof LootItem i) || i.item.value() != Items.BREAD || i.weight == 0) continue;
                assertTrue(i.functions.stream().anyMatch(SetItemCountFunction.class::isInstance));
            }
            assertEquals(0, own(table));
        }
    }

    /** The library has plain books too. */
    @Test
    void theEnchantedBookIsNoPlainBook() {
        for (boolean later : new boolean[] {false, true}) {
            var before = odds(table("stronghold_library"), Items.BOOK);
            assertEquals(2, before.size());
            remove(later, LIBRARY, "enchanted_book");
            var after = odds(written(later, LIBRARY, "stronghold_library"), Items.BOOK);
            assertEquals(1, after.stream().filter(d -> d == 0).count(), "1.8.9 " + later + " " + before + after);
            assertEquals(2, after.size());
        }
    }

    /** Modern mineshafts have no horse armor: what a mod puts back there is its own. */
    @Test
    void whatTheTableLacksIsTheModsOwn() {
        for (boolean later : new boolean[] {false, true}) {
            assertEquals(List.of(), odds(table("abandoned_mineshaft"), Items.IRON_HORSE_ARMOR));
            remove(later, MINE, "iron_horse_armor");
            var gone = written(later, MINE, "abandoned_mineshaft");
            assertEquals(0, own(gone));
            add(later, MINE, "iron_horse_armor", 1, 1, 20);
            var table = written(later, MINE, "abandoned_mineshaft");
            assertEquals(1, own(table), "1.8.9 " + later);
            var pool = table.pools.get(table.pools.size() - 1);
            assertEquals(20, pool.entries.stream().filter(e -> e instanceof LootItem i && i.item.value() == Items.IRON_HORSE_ARMOR).mapToInt(e -> ((LootItem) e).weight).sum());
        }
    }

    /** A mod's item beside a list with fewer of the game's comes more often: the draws are shared among what is left. */
    @Test
    void theModsItemsShareTheDrawsWithWhatIsLeft() {
        for (boolean later : new boolean[] {false, true}) {
            int game = later ? 108 : 120;
            remove(later, DUNGEON, "bread");
            add(later, DUNGEON, "nether_star", 1, 1, 50);
            var table = written(later, DUNGEON, "simple_dungeon");
            var pool = table.pools.get(table.pools.size() - 1);
            double all = pool.entries.stream().mapToInt(e -> ((LootPoolSingletonContainer) e).weight).sum();
            assertTrue(pool.entries.stream().anyMatch(EmptyLootItem.class::isInstance));
            double kept = 27 * (1 - Math.pow(1 - 1 / 27.0, 8)) / 8;
            assertEquals(kept * 50 / (game - 10 + 50), 50 / all, 0.002, "1.8.9 " + later);
        }
    }
}
