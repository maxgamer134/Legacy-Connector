package org.kylebeep.legacyconnector.core.original;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/**
 * The blocks of one saved section, in any of the ways the old game and its ID extenders wrote them. The game's: {@code Blocks}, the high bits of the
 * number in {@code Add}, the metadata in {@code Data}. NotEnoughIDs (1.7.10): {@code Blocks16}, and in its later builds {@code Data16}, 4096
 * big-endian shorts each. EndlessIDs (1.7.10): {@code BlocksB2Hi}, {@code BlocksB3}, {@code Data1High} and {@code Data2} beside the game's.
 * JustEnoughIDs and RoughlyEnoughIDs (1.12.2): {@code Palette}, state numbers ({@code number * 16 + metadata}) that {@code Blocks} and {@code Data}
 * point into, or without one {@code Add2}.
 */
public final class OriginalSections {
    private static final String[] EXTENDERS = {"Blocks16", "Data16", "BlocksB2Hi", "BlocksB3", "Data1High", "Data2", "Palette", "Add2"};

    final int[] numbers = new int[4096], meta = new int[4096];
    /** Written another way than the game's own, which the game's upgrade would not read. */
    final boolean extended;

    private OriginalSections(boolean extended) {
        this.extended = extended;
    }

    /** Whether a saved section holds its blocks in a way that can be read. */
    public static boolean readable(CompoundTag section) {
        return read(section) != null;
    }

    static OriginalSections read(CompoundTag section) {
        boolean extended = false;
        for (String key : EXTENDERS) extended |= section.contains(key);
        OriginalSections out = new OriginalSections(extended);
        byte[] blocks = section.getByteArray("Blocks").orElseGet(() -> new byte[0]), data = section.getByteArray("Data").orElseGet(() -> new byte[0]);
        byte[] wide = section.getByteArray("Blocks16").orElseGet(() -> new byte[0]), wideData = section.getByteArray("Data16").orElseGet(() -> new byte[0]);
        if (wide.length == 8192) {
            for (int i = 0; i < 4096; i++) out.numbers[i] = (wide[i * 2] & 0xFF) << 8 | wide[i * 2 + 1] & 0xFF;
            if (wideData.length == 8192) {
                for (int i = 0; i < 4096; i++) out.meta[i] = (wideData[i * 2] & 0xFF) << 8 | wideData[i * 2 + 1] & 0xFF;
            } else if (data.length == 2048) {
                for (int i = 0; i < 4096; i++) out.meta[i] = nibble(data, i);
            } else {
                return null;
            }
            return out;
        }
        if (blocks.length != 4096 || data.length != 2048) return null;
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(section, "Palette", Tag.TAG_INT_ARRAY)) {
            int[] palette = section.getIntArray("Palette").orElseGet(() -> new int[0]);
            for (int i = 0; i < 4096; i++) {
                int at = (blocks[i] & 0xFF) << 4 | nibble(data, i);
                if (at >= palette.length) return null;
                out.numbers[i] = palette[at] >>> 4;
                out.meta[i] = palette[at] & 15;
            }
            return out;
        }
        byte[] add = section.getByteArray("Add").orElseGet(() -> new byte[0]), add2 = section.getByteArray(section.contains("Add2") ? "Add2" : "BlocksB2Hi").orElseGet(() -> new byte[0]);
        byte[] third = section.getByteArray("BlocksB3").orElseGet(() -> new byte[0]), high = section.getByteArray("Data1High").orElseGet(() -> new byte[0]), upper = section.getByteArray("Data2").orElseGet(() -> new byte[0]);
        if (add.length != 0 && add.length != 2048 || add2.length != 0 && add2.length != 2048 || third.length != 0 && third.length != 4096
                || high.length != 0 && high.length != 2048 || upper.length != 0 && upper.length != 4096) {
            return null;
        }
        for (int i = 0; i < 4096; i++) {
            out.numbers[i] = blocks[i] & 0xFF | (add.length == 0 ? 0 : nibble(add, i) << 8) | (add2.length == 0 ? 0 : nibble(add2, i) << 12)
                    | (third.length == 0 ? 0 : (third[i] & 0xFF) << 16);
            out.meta[i] = nibble(data, i) | (high.length == 0 ? 0 : nibble(high, i) << 4) | (upper.length == 0 ? 0 : (upper[i] & 0xFF) << 8);
        }
        return out;
    }

    /** Writes the section as the game writes one; only the game's own blocks are left in it by then, and their numbers fit. */
    void write(CompoundTag section) {
        byte[] blocks = new byte[4096], data = new byte[2048], add = new byte[2048];
        boolean high = false;
        for (int i = 0; i < 4096; i++) {
            int number = numbers[i] < 4096 ? numbers[i] : 0;
            blocks[i] = (byte) number;
            add[i >> 1] |= (byte) ((number >> 8) << ((i & 1) * 4));
            data[i >> 1] |= (byte) ((meta[i] & 15) << ((i & 1) * 4));
            high |= number > 255;
        }
        for (String key : EXTENDERS) section.remove(key);
        section.putByteArray("Blocks", blocks);
        section.putByteArray("Data", data);
        if (high) section.putByteArray("Add", add);
        else section.remove("Add");
    }

    private static int nibble(byte[] array, int i) {
        return array[i >> 1] >> ((i & 1) * 4) & 15;
    }
}
