package org.kylebeep.legacyconnector.core.entity;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.EntityType;

/**
 * What an entity really is, in a tag an old mod saved it into. An old game knows a husk as a "Zombie", and mods look things up by that name (what a scan
 * shows, what a head drops), so it keeps it; a mod that caught the husk writes the name as the tag's id and would make a zombie of it. The
 * present id goes beside it and counts as long as the tag still names the same old kind.
 */
public final class SavedKind {
    private static final String KEY = "LegacyConnectorKind", NAME = "Name", ID = "Id";

    private SavedKind() {}

    /** Notes that the entity named {@code name} is a {@code type}, when the name alone stands for {@code named}. */
    public static void note(CompoundTag tag, String name, EntityType<?> named, EntityType<?> type) {
        forget(tag);
        if (name == null || named == null || named == type || !type.canSerialize()) return;
        CompoundTag kind = new CompoundTag();
        kind.putString(NAME, name);
        kind.putString(ID, BuiltInRegistries.ENTITY_TYPE.getKey(type).toString());
        tag.put(KEY, kind);
    }

    /** Before another save into the same tag. */
    public static void forget(CompoundTag tag) {
        tag.remove(KEY);
    }

    /** The present id of what was saved, or null when nothing was noted or a mod has put another name into the tag since. */
    public static String id(CompoundTag tag, String name) {
        if (!org.kylebeep.legacyconnector.core.OldNbt.contains(tag, KEY, Tag.TAG_COMPOUND)) return null;
        CompoundTag kind = tag.getCompoundOrEmpty(KEY);
        return kind.getStringOr(NAME, "").equals(name) ? kind.getStringOr(ID, "") : null;
    }
}
