package org.kylebeep.legacyconnector.core.original;

import java.util.Map;
import net.minecraft.nbt.CompoundTag;

/**
 * A mod's own data names blocks and items by number (inventories in its tile entities, a short array of ids, a block state in an int), and until 1.12.2
 * the game saved enchantments and potion effects that way. The numbers are kept per world anyway ({@code core.numbers}), so an original world starts with
 * the numbers the original game gave: the data then reads as it was written, without anyone knowing its format.
 */
public final class OriginalNumbers {
    private OriginalNumbers() {}

    /** The saved tables an original world starts with, in the form {@code SavedNumbers} keeps; empty for every other world. */
    public static CompoundTag saved() {
        CompoundTag out = new CompoundTag();
        OriginalIds ids = OriginalIds.current();
        if (ids == null) return out;
        CompoundTag version = new CompoundTag();
        version.put("block", table(ids.blocks(), true));
        version.put("item", table(ids.items(), false));
        if (ids.on1122()) {
            version.put("potion", table(ids.potions(), false));
            version.put("enchantment", table(ids.enchantments(), false));
        }
        out.put(ids.on1122() ? "1.12.2" : "1.7.10", version);
        return out;
    }

    /**
     * What Forge gave blocks in a new world, one after the other as they were registered: each the lowest number that is free.
     *
     * @param taken the game's own numbers
     */
    public static java.util.List<Integer> lowestFree(int count, java.util.function.IntPredicate taken) {
        java.util.List<Integer> out = new java.util.ArrayList<>(count);
        for (int n = 1; out.size() < count && n < 4096; n++) if (!taken.test(n)) out.add(n);
        return out;
    }

    private static CompoundTag table(Map<Integer, String> names, boolean block) {
        CompoundTag numbers = new CompoundTag();
        names.forEach((number, name) -> {
            if (!OriginalIds.ofMod(name)) return;
            String current = name;
            for (OriginalLane lane : OriginalChunks.lanes()) {
                current = lane.currentName(block, name);
                if (!current.equals(name)) break;
            }
            numbers.putInt(current, number);
        });
        CompoundTag out = new CompoundTag();
        out.put("numbers", numbers);
        return out;
    }
}
