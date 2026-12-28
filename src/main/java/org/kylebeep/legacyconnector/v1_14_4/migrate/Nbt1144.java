package org.kylebeep.legacyconnector.v1_14_4.migrate;

import java.io.DataInput;
import java.io.IOException;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;

/** 1.14's tags read themselves from a stream ({@code tag.load(in, depth, accounter)}); 1.15 moved the reading into the tag types. */
public final class Nbt1144 {
    private Nbt1144() {
    }

    /** {@code compound.load(in, depth, accounter)}: the tag's content becomes what the stream holds. */
    public static void load(CompoundTag tag, DataInput in, int depth, NbtAccounter accounter) throws IOException {
        CompoundTag read = CompoundTag.TYPE.load(in, accounter);
        for (String key : java.util.List.copyOf(tag.keySet())) tag.remove(key);
        for (String key : read.keySet()) tag.put(key, read.get(key));
    }

    /** {@code list.load(in, depth, accounter)}. */
    public static void load(ListTag tag, DataInput in, int depth, NbtAccounter accounter) throws IOException {
        ListTag read = ListTag.TYPE.load(in, accounter);
        tag.clear();
        tag.addAll(read);
    }
}
