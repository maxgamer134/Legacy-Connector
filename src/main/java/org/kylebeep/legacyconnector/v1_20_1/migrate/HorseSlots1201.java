package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.nbt.ListTag;

/**
 * The slot numbers in the saved chest ({@code Items}) of a mod's horse: from 2 up to 1.20.1, from 0 in 1.21.1. It is written with the old numbers.
 *
 * <p>Read are three kinds of list. One of a 1.20.1 world and one of this layer never have a slot below 2. Earlier builds of the layer wrote the new numbers:
 * with an item in one of the first two slots the list says so itself. Without one it looks like an old list, and all its items come back two slots nearer
 * to the start: none is lost, as every number is lowered by the same two and none was below 2.
 */
public final class HorseSlots1201 {
    private static final int FIRST = 2;

    private HorseSlots1201() {}

    public static byte saved(byte slot) {
        return (byte) (slot + FIRST);
    }

    /** The slot as 1.21.1 numbers it, of an entry of {@code items} that says {@code slot}. */
    public static byte loaded(byte slot, ListTag items) {
        return oldNumbers(items) ? (byte) (slot - FIRST) : slot;
    }

    static boolean oldNumbers(ListTag items) {
        for (int i = 0; i < items.size(); i++) {
            if ((items.getCompoundOrEmpty(i).getByteOr("Slot", (byte) 0) & 255) < FIRST) return false;
        }
        return true;
    }
}
