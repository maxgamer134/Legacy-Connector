package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Random;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.EmptyLootItem;
import net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraft.world.level.storage.loot.providers.number.UniformGenerator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ChestLootBridge1710;
import org.kylebeep.legacyconnector.v1_8_9.bridge.ChestLoot189;

/**
 * What an old mod adds to a structure's chests comes as often as in the old game: one draw of the chest's list was for a mod's item by its weight in the
 * whole list, and a later draw could take its slot. A rare item came in every second chest: the extra pool drew "0 or 1 times" at the least.
 */
class OldChestOddsTest {
    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static Object read(Class<?> in, String name, Object of) throws ReflectiveOperationException {
        var f = in.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(of);
    }

    /** The draws of a pool: fewest and most. */
    private static int[] draws(LootPool pool) throws ReflectiveOperationException {
        Object rolls = read(LootPool.class, "rolls", pool);
        if (rolls instanceof ConstantValue c) return new int[] {Math.round(c.value()), Math.round(c.value())};
        var u = (UniformGenerator) rolls;
        return new int[] {Math.round(((ConstantValue) u.min()).value()), Math.round(((ConstantValue) u.max()).value())};
    }

    /** How often a chest gets one of the pool's items, by its own numbers. */
    private static double perChest(LootPool pool) throws ReflectiveOperationException {
        double items = 0, all = 0;
        for (Object e : (List<?>) read(LootPool.class, "entries", pool)) {
            int weight = (int) read(LootPoolSingletonContainer.class, "weight", e);
            all += weight;
            if (!(e instanceof EmptyLootItem)) items += weight;
        }
        int[] draws = draws(pool);
        return (draws[0] + draws[1]) / 2.0 * items / all;
    }

    /** The old game itself: draws from the whole list into random slots, a later stack in the place of an earlier one. */
    private static double oldGame(int min, int max, int others, int weight, int slots) {
        var random = new Random(7);
        int chests = 400_000, found = 0;
        var chest = new boolean[slots];
        for (int c = 0; c < chests; c++) {
            java.util.Arrays.fill(chest, false);
            int draws = min < max ? min + random.nextInt(max - min) : min;
            for (int i = 0; i < draws; i++) {
                boolean mods = random.nextInt(others + weight) < weight;
                chest[random.nextInt(slots)] = mods;
            }
            for (boolean b : chest) if (b) found++;
        }
        return found / (double) chests;
    }

    private static LootPool pool1710(String category, int weight) {
        var item = new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.nether_star);
        var info = legacyconnector.v1_7_10.net.minecraftforge.common.ChestGenHooks.getInfo(category);
        info.addItem(new legacyconnector.v1_7_10.net.minecraft.util.WeightedRandomChestContent(item, 1, 1, weight));
        try {
            return ChestLootBridge1710.pool(category, VanillaRegistries.createLookup());
        } finally {
            info.removeItem(item);
        }
    }

    private static LootPool pool189(String category, int weight) {
        var item = new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.NETHER_STAR);
        var info = legacyconnector.v1_12_2.net.minecraftforge.common.ChestGenHooks.getInfo(category);
        info.addItem(new legacyconnector.v1_12_2.net.minecraft.util.WeightedRandomChestContent(item, 1, 1, weight));
        try {
            return ChestLoot189.pool(category);
        } finally {
            info.removeItem(item);
        }
    }

    private static void asOften(double wanted, LootPool pool, String what) throws ReflectiveOperationException {
        assertEquals(wanted, perChest(pool), wanted * 0.04, what);
    }

    /** Draws and weights of the whole vanilla list, Forge's enchanted book included, as in both games' classes. */
    @Test
    void aModsItemComesAsOftenAsInTheOldGame() throws Exception {
        asOften(oldGame(8, 8, 120, 2, 27), pool1710("dungeonChest", 2), "1.7.10 dungeon, rare");
        asOften(oldGame(8, 8, 120, 200, 27), pool1710("dungeonChest", 200), "1.7.10 dungeon, common");
        asOften(oldGame(3, 7, 80, 15, 27), pool1710("mineshaftCorridor", 15), "1.7.10 mineshaft");
        asOften(oldGame(2, 2, 30, 10, 9), pool1710("pyramidJungleDispenser", 10), "1.7.10 dispenser");
        asOften(oldGame(8, 8, 108, 2, 27), pool189("dungeonChest", 2), "1.8.9 dungeon, rare");
        asOften(oldGame(2, 5, 73, 5, 27), pool189("netherFortress", 5), "1.8.9 fortress");
        asOften(oldGame(8, 8, 80, 15, 27), pool189("mineshaftCorridor", 15), "1.8.9 mineshaft");
    }

    @Test
    void theDrawsAreTheOldGames() throws Exception {
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {8, 8}, draws(pool1710("dungeonChest", 2)));
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {1, 4}, draws(pool1710("strongholdLibrary", 2)));
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {3, 7}, draws(pool189("villageBlacksmith", 2)));
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {3, 8}, draws(pool1710("villageBlacksmith", 2)));
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {8, 8}, draws(pool189("mineshaftCorridor", 2)));
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {2, 4}, draws(pool189("netherFortress", 2)));
    }

    /** A mod may ask for the draws and change them. */
    @Test
    void aModReadsAndSetsTheDraws() throws Exception {
        var info = legacyconnector.v1_7_10.net.minecraftforge.common.ChestGenHooks.getInfo("bonusChest");
        assertEquals(10, info.getMin());
        assertEquals(10, info.getMax());
        assertEquals(10, legacyconnector.v1_12_2.net.minecraftforge.common.ChestGenHooks.getInfo("bonusChest").getMax());
        info.setMax(13);
        try {
            org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {10, 12}, draws(pool1710("bonusChest", 2)));
        } finally {
            info.setMax(10);
        }
    }

    @Test
    void negativeDrawCountsLeaveAnEmptyChest() {
        // Counts -2 through 1 are equally likely, and only the last one makes a draw.
        var draws = OldChestDraws.of1710("dungeonChest").drawn(-2, 2);
        assertEquals(0.25 * 2 / 122, draws.perChest(2), 1e-12);
        assertEquals(0, draws.drawn(-4, -1).perChest(2));
    }

    /** Weight 0 (a mod's option turned down) was never drawn. */
    @Test
    void anItemOfWeightZeroNeverComes() {
        assertNull(pool1710("strongholdCrossing", 0));
        assertNull(pool189("strongholdCrossing", 0));
        assertNotNull(pool1710("strongholdCrossing", 1));
    }
}
