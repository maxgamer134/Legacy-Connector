package org.kylebeep.legacyconnector.v1_7_10.compat.ids;

import org.kylebeep.legacyconnector.core.LegacyMods;

/**
 * The id limits of 1.7.10, raised where the pack has EndlessIDs (the loader's bridge of that name; its jar, all patches of the old engine, is not
 * loaded). Its limits, read from its constants: 65536 biomes, 32768 enchantments, 65536 potions, 65536 data watcher slots,
 * 16 bits of block metadata. A pack without it keeps
 * the game's own: mods read the length of these tables, and look for free ids in them.
 */
public final class WideIds1710 {
    private WideIds1710() {}

    public static final boolean ON = LegacyMods.isBridged("endlessids", "1.7.10");

    public static final int BIOMES = biomes(ON), ENCHANTMENTS = enchantments(ON), POTIONS = potions(ON), LAST_WATCHED = lastWatched(ON), METADATA = metadata(ON);

    /** Block metadata as a chunk of the pack keeps it. */
    public static int meta(int written) {
        return written & METADATA;
    }

    /**
     * The metadata above 15 that a block drops as itself and no creative list names: GregTech lists the ores of a few stones only, and generates those of every
     * moon's. In 1.7.10 any number was an item of its own; here only the known ones are. Nothing when the block does not tell its values apart (it answers
     * the number it is given): then it names no subtype either.
     *
     * @param listed  the known values, one of them above 15
     * @param dropped the metadata that the item dropped from a metadata value places
     */
    public static java.util.List<Integer> unlisted(java.util.SortedSet<Integer> listed, int limit, java.util.function.IntUnaryOperator dropped) {
        java.util.List<Integer> out = new java.util.ArrayList<>();
        int highest = listed.isEmpty() ? 0 : listed.last();
        boolean tellsApart = false;
        for (int m = 16; m < limit; m++) {
            if (listed.contains(m)) continue;
            int as;
            try {
                as = dropped.applyAsInt(m);
            } catch (RuntimeException | LinkageError e) {
                as = -1;
            }
            if (as == m) out.add(m);
            else if (m < highest) tellsApart = true;
        }
        return tellsApart ? out : java.util.List.of();
    }

    static int biomes(boolean wide) {
        return wide ? 65536 : 256;
    }

    static int enchantments(boolean wide) {
        return wide ? 32768 : 256;
    }

    static int potions(boolean wide) {
        return wide ? 65536 : 32;
    }

    static int metadata(boolean wide) {
        return wide ? 0xFFFF : 15;
    }

    static int lastWatched(boolean wide) {
        return wide ? 65535 : 31;
    }
}
