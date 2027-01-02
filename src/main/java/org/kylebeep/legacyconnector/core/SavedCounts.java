package org.kylebeep.legacyconnector.core;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;

/**
 * The number of a stack saved in the old form ({@code id}, {@code Count}, {@code tag}). The old game kept one byte; coremods that raise the stack size save
 * a whole number under the same key. Read as a byte, 8192 became 0 and 200 a negative number: the stack was gone. A byte is read as the byte it is,
 * any other number in full, and a count a byte cannot hold is written in full (the low byte is then what the old game's own code reads from it, as before).
 */
public final class SavedCounts {
    private SavedCounts() {}

    /** Whether the number stands there as more than a byte; {@code type} is the tag's id, 0 for none. */
    public static boolean whole(byte type) {
        return type != 0 && type != Tag.TAG_BYTE;
    }

    /** Whether a byte holds the count; a negative one (a mod's own sign) stays a byte as in the old game. */
    public static boolean fits(int count) {
        return count <= Byte.MAX_VALUE;
    }

    /** Writes {@code Count}: the old byte, or the whole number where a byte cannot hold it. */
    public static void write(CompoundTag entry, int count) {
        if (fits(count)) entry.putByte("Count", (byte) count);
        else entry.putInt("Count", count);
    }

    /** {@code Count} of an entry; 0 without one. */
    public static int read(CompoundTag entry) {
        return entry.get("Count") instanceof NumericTag n ? whole(n.getId()) ? n.getAsInt() : n.getAsByte() : 0;
    }
}
