package org.kylebeep.legacyconnector.v1_6_4.bridge;

import java.util.Random;
import legacyconnector.v1_6_4.net.minecraft.util.Ids;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.WeightedRandomChestContent;
import legacyconnector.v1_7_10.net.minecraftforge.common.ChestGenHooks;

/**
 * The chests' items of the versions before 1.7, most of all the dungeon's before 1.6. A mod's weight says how common its item is only beside the game's own, and those weighed 8.61 together up to 1.2.5,
 * 851 in 1.3.2, 961 in 1.4.7 to 1.5.2 and 120 since. The other chests' lists only grew by a few items. {@link ChestGenHooks} keeps with each entry which
 * total it was written for.
 */
public final class OldDungeons {
    private OldDungeons() {}

    /** All the game's items together, for entries of 1.6 and newer. */
    public static final int NEW = 120;
    /** Up to 1.2.5, in thousandths. */
    public static final int FLOATS = 8610;
    private static final int OF_132 = 851, OF_147 = 961;
    /** Every total before 1.6. */
    public static final int[] OLD = {FLOATS, OF_132, OF_147};

    /** The total of the dungeon's list for the version of the mod that calls now. */
    public static int callers() {
        String version = Ids.releaseOnStack();
        return version == null ? NEW : total(version);
    }

    /** What the game's items of any chest weigh together for the mod that calls now, {@code now} in 1.7.10. */
    public static int callers(String category, int now) {
        String version = Ids.releaseOnStack();
        return version == null ? now : total(category, version, now);
    }

    static int total(String category, String version, int now) {
        if (ChestGenHooks.DUNGEON_CHEST.equals(category)) return total(version);
        if (ChestGenHooks.BONUS_CHEST.equals(category)) return 54; // 1.7 added the second kind of log
        if (version.startsWith("1.6")) return now;
        return switch (category) { // without the horse armour and the saddles of 1.6
            case ChestGenHooks.MINESHAFT_CORRIDOR -> 76;
            case ChestGenHooks.PYRAMID_DESERT_CHEST, ChestGenHooks.PYRAMID_JUNGLE_CHEST -> 67;
            case ChestGenHooks.STRONGHOLD_CORRIDOR -> 95;
            case ChestGenHooks.VILLAGE_BLACKSMITH -> 88;
            default -> now;
        };
    }

    public static int total(String version) {
        return switch (version) {
            case "1.0", "1.1", "1.2.5" -> FLOATS;
            case "1.3.2" -> OF_132;
            case "1.4.7", "1.5.2" -> OF_147;
            default -> NEW;
        };
    }

    /** {@link #callers} for Forge's DungeonHooks, whose loot methods 1.3.2 to 1.4.7 had. */
    public static int hooks() {
        return callers() == OF_132 ? OF_132 : OF_147;
    }

    /** The game's entries of a version before 1.6, made anew (Forge's {@code MinecraftForge}, {@code DungeonHooks}, {@code ChestGenHooks}). */
    public static WeightedRandomChestContent[] game(int total) {
        int one = total == FLOATS ? 1000 : 100;
        var items = new WeightedRandomChestContent[] {
                of(Items.saddle, 0, 1, one),
                of(Items.iron_ingot, 0, 4, one),
                of(Items.bread, 0, 1, one),
                of(Items.wheat, 0, 4, one),
                of(Items.gunpowder, 0, 4, one),
                of(Items.string, 0, 4, one),
                of(Items.bucket, 0, 1, one),
                of(Items.golden_apple, 0, 1, one / 100),
                of(Items.redstone, 0, 4, total == OF_132 ? 40 : one / 2), // 1.3.2 wrote 050, which is 40
                of(Items.record_13, 0, 1, one / 20),
                of(Items.record_cat, 0, 1, one / 20),
                of(Items.dye, 3, 1, one)};
        if (total != OF_147) return items;
        items = java.util.Arrays.copyOf(items, 13);
        items[12] = of(Items.enchanted_book, 0, 1, one);
        return items;
    }

    private static WeightedRandomChestContent of(Item item, int meta, int max, int weight) {
        return new WeightedRandomChestContent(item, meta, 1, max, weight);
    }

    /** Adds an item to the dungeons' chests; answers its weight with that of the entries like it, as 1.3.2 and older added them up. */
    public static int add(ItemStack item, int min, int max, int weight, int total) {
        var info = ChestGenHooks.getInfo(ChestGenHooks.DUNGEON_CHEST);
        info.mcc$add(new WeightedRandomChestContent(item, min, max, weight), total);
        int sum = 0;
        for (var c : info.mcc$list(total)) if (like(c, item, min, max)) sum += c.itemWeight;
        return sum;
    }

    /** Takes the item's entries of these counts out, of any counts when {@code min} is negative; answers their weight. */
    public static int remove(ItemStack item, int min, int max, int total) {
        var info = ChestGenHooks.getInfo(ChestGenHooks.DUNGEON_CHEST);
        int sum = 0;
        for (var c : info.mcc$list(total)) if (like(c, item, min, max)) sum += c.itemWeight;
        info.mcc$removeIf(c -> like(c, item, min, max));
        return sum;
    }

    private static boolean like(WeightedRandomChestContent c, ItemStack item, int min, int max) {
        return c.theItemId != null && item.isItemEqual(c.theItemId)
                && (min < 0 || c.theMinimumChanceToGenerateItem == min && c.theMaximumChanceToGenerateItem == max);
    }

    /** How many stacks a dungeon's chest gets, exactly. */
    public static void tries(int number) {
        var info = ChestGenHooks.getInfo(ChestGenHooks.DUNGEON_CHEST);
        info.setMin(number);
        info.setMax(number);
    }

    /** One draw from the list of the version. */
    public static ItemStack draw(Random random, int total) {
        return ChestGenHooks.getInfo(ChestGenHooks.DUNGEON_CHEST).mcc$one(random, total);
    }
}
