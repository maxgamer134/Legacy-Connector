package org.kylebeep.legacyconnector.core.worldgen;

import java.util.List;
import java.util.Map;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.EmptyLootItem;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraft.world.level.storage.loot.providers.number.UniformGenerator;

/**
 * How 1.7.10 and 1.8.9 filled a structure's chest: a number of draws from one weighted list, the game's items and the mods' together, each into a random slot
 * whatever lay there. The pool with the mods' items draws as often; the game's own items, which the modern table gives, are a draw of nothing.
 *
 * @param min fewest draws
 * @param max the most, not reached itself unless it is {@code min} ({@code ChestGenHooks.getCount})
 * @param weight of all the game's own items, with the enchanted book Forge (1.7.10) or the structure (1.8.9) adds to the list
 * @param slots of the chest
 */
public record OldChestDraws(int min, int max, int weight, int slots) {
    /** What both versions share (but for the two below), by {@code ChestGenHooks} category. */
    private static final Map<String, OldChestDraws> SHARED = Map.ofEntries(
            Map.entry("mineshaftCorridor", new OldChestDraws(3, 7, 80, 27)),
            Map.entry("pyramidDesertyChest", new OldChestDraws(2, 7, 73, 27)),
            Map.entry("pyramidJungleChest", new OldChestDraws(2, 7, 73, 27)),
            Map.entry("pyramidJungleDispenser", new OldChestDraws(2, 2, 30, 9)),
            Map.entry("strongholdCorridor", new OldChestDraws(2, 4, 99, 27)),
            Map.entry("strongholdLibrary", new OldChestDraws(1, 5, 44, 27)),
            Map.entry("strongholdCrossing", new OldChestDraws(1, 5, 62, 27)),
            Map.entry("villageBlacksmith", new OldChestDraws(3, 9, 94, 27)),
            Map.entry("bonusChest", new OldChestDraws(10, 10, 64, 27)));
    private static final OldChestDraws DUNGEON_1710 = new OldChestDraws(8, 8, 120, 27), DUNGEON_189 = new OldChestDraws(8, 8, 108, 27);
    private static final OldChestDraws FORTRESS_1710 = new OldChestDraws(2, 6, 71, 27), FORTRESS_189 = new OldChestDraws(2, 5, 73, 27);
    /** Forge 1.8.9 registers these two with other numbers of draws than 1.7.10. */
    private static final OldChestDraws MINESHAFT_189 = new OldChestDraws(8, 8, 80, 27), BLACKSMITH_189 = new OldChestDraws(3, 8, 94, 27);
    /** A category of a mod: nothing until it says how many. */
    private static final OldChestDraws OWN = new OldChestDraws(0, 0, 0, 27);

    public static OldChestDraws of1710(String category) {
        return "dungeonChest".equals(category) ? DUNGEON_1710 : "netherFortress".equals(category) ? FORTRESS_1710 : SHARED.getOrDefault(category, OWN);
    }

    public static OldChestDraws of189(String category) {
        return switch (category) {
            case "dungeonChest" -> DUNGEON_189;
            case "netherFortress" -> FORTRESS_189;
            case "mineshaftCorridor" -> MINESHAFT_189;
            case "villageBlacksmith" -> BLACKSMITH_189;
            default -> SHARED.getOrDefault(category, OWN);
        };
    }

    /** The same chest with the draws a mod set. */
    public OldChestDraws drawn(int min, int max) {
        return new OldChestDraws(min, max, weight, slots);
    }

    /** The same chest beside game items of another weight together. */
    public OldChestDraws beside(int weight) {
        return new OldChestDraws(min, max, weight, slots);
    }

    private int last() {
        return min < max ? max - 1 : min;
    }

    /** The part of the drawn stacks that no later one replaced. */
    private double kept() {
        double drawn = 0, left = 0;
        int last = last();
        for (long n = Math.max(1, min); n <= last; n++) {
            drawn += n;
            left += slots * (1 - Math.pow(1 - 1.0 / slots, n));
        }
        return drawn == 0 ? 1 : left / drawn;
    }

    /**
     * The pool with the mods' entries, the old number of draws and the draws that bring none of these entries.
     *
     * @param items weight of the mods' entries in the old list
     */
    public LootPool pool(String name, List<LootPoolEntryContainer.Builder<?>> entries, int items) {
        LootPool.Builder pool = LootPool.lootPool().name(name);
        int none = (int) Math.round((weight + items) / kept() - items);
        if (none > 0) pool.add(EmptyLootItem.emptyItem().setWeight(none));
        entries.forEach(pool::add);
        return pool.setRolls(min < last() ? UniformGenerator.between(min, last()) : ConstantValue.exactly(min)).build();
    }

    /** Stacks of the mods' items in a chest on average, based on their registered weights, for the log. */
    public double perChest(int items) {
        int firstPositive = Math.max(1, min), last = last();
        if (items == 0 || last < firstPositive) return 0;
        // A nonpositive draw count leaves the chest empty, but is still a possible outcome of the roll.
        double positiveShare = (last - (double) firstPositive + 1) / (last - (double) min + 1);
        double averageDraws = (firstPositive + (double) last) / 2 * positiveShare;
        return averageDraws * kept() * items / (weight + (double) items);
    }
}
