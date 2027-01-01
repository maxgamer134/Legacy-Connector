package org.kylebeep.legacyconnector.v1_12_2.entity;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;

/** The name in a saved entity that is not in the level (on a shoulder): 1.12.2 wrote the plain text, the modern game writes a text component as JSON. */
public final class SavedName1122 {
    private static final String KEY = "CustomName";

    private SavedName1122() {}

    /** A copy with the name as plain text. */
    public static CompoundTag toLegacy(CompoundTag modern, HolderLookup.Provider registries) {
        var tag = modern.copy();
        if (!tag.contains(KEY, Tag.TAG_STRING)) return tag;
        try {
            var name = Component.Serializer.fromJson(tag.getString(KEY), registries);
            if (name != null) tag.putString(KEY, name.getString());
        } catch (RuntimeException e) {
            // no component: the text as it is
        }
        return tag;
    }

    /** A copy with the name as a text component; a name that looks like JSON is still the name. */
    public static CompoundTag toModern(CompoundTag legacy) {
        var tag = legacy.copy();
        if (!tag.contains(KEY, Tag.TAG_STRING)) return tag;
        String name = tag.getString(KEY);
        if (name.isEmpty()) tag.remove(KEY);
        else tag.putString(KEY, new com.google.gson.JsonPrimitive(name).toString());
        return tag;
    }
}
