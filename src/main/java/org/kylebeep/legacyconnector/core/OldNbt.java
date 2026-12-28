package org.kylebeep.legacyconnector.core;

import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

/**
 * Reads of saved data as every Minecraft up to 1.21.4 answered them: by tag type, with an empty value when the type differs. Since 1.21.5 the
 * tag classes answer with {@code Optional}s, know no type numbers and allow lists of mixed content.
 */
public final class OldNbt {
    /** Any number, as {@code contains(key, 99)} asked for it. */
    public static final int ANY_NUMBER = 99;

    private OldNbt() {}

    public static byte type(CompoundTag tag, String key) {
        Tag t = tag.get(key);
        return t == null ? 0 : t.getId();
    }

    public static boolean contains(CompoundTag tag, String key, int type) {
        Tag t = tag.get(key);
        return t != null && (t.getId() == type || type == ANY_NUMBER && t instanceof NumericTag);
    }

    /** The list under {@code key} when it is empty or holds {@code type}, otherwise a new empty one. */
    public static ListTag list(CompoundTag tag, String key, int type) {
        return tag.get(key) instanceof ListTag list && (list.isEmpty() || elementType(list) == type) ? list : new ListTag();
    }

    /** The type all entries share, 0 for an empty list; a list of mixed content counts as one of compounds, which is how it is saved. */
    public static byte elementType(ListTag list) {
        if (list.isEmpty()) return 0;
        byte type = list.get(0).getId();
        for (int i = 1; i < list.size(); i++) {
            if (list.get(i).getId() != type) return Tag.TAG_COMPOUND;
        }
        return type;
    }

    /** {@code Tag.getAsString()}: the text of a string tag, the written form of any other. */
    public static String string(Tag tag) {
        return tag instanceof StringTag s ? s.value() : tag.toString();
    }

    public static String string(ListTag list, int index) {
        return index >= 0 && index < list.size() ? string(list.get(index)) : "";
    }

    public static boolean hasUuid(CompoundTag tag, String key) {
        return tag.get(key) instanceof IntArrayTag ints && ints.getAsIntArray().length == 4;
    }

    public static UUID uuid(CompoundTag tag, String key) {
        return uuid(tag.get(key));
    }

    public static UUID uuid(Tag tag) {
        if (!(tag instanceof IntArrayTag ints)) {
            throw new IllegalArgumentException("Expected UUID-Tag to be of type INT[], but found " + (tag == null ? "nothing" : tag.getType().getName()) + ".");
        }
        int[] parts = ints.getAsIntArray();
        if (parts.length != 4) throw new IllegalArgumentException("Expected UUID-Array to be of length 4, but found " + parts.length + ".");
        return UUIDUtil.uuidFromIntArray(parts);
    }

    public static IntArrayTag uuidTag(UUID id) {
        return new IntArrayTag(UUIDUtil.uuidToIntArray(id));
    }

    public static void putUuid(CompoundTag tag, String key, UUID id) {
        tag.put(key, uuidTag(id));
    }
}
