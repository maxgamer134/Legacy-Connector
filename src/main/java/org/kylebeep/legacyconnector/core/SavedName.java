package org.kylebeep.legacyconnector.core;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;

/**
 * An entity's name in a tag an old mod reads and may give back: plain text under {@code CustomName}, as its game wrote it. The present game's text, which
 * can have a colour, goes beside it and counts as long as it says the same: a mod that changes the name changes it.
 */
public final class SavedName {
    private static final String KEY = "CustomName", PRESENT = "LegacyConnectorName";

    private SavedName() {}

    /** Turns the present game's name in {@code tag} into the old one. */
    public static void old(CompoundTag tag, HolderLookup.Provider registries) {
        if (!tag.contains(KEY, Tag.TAG_STRING)) return;
        String json = tag.getString(KEY);
        Component text = text(json, registries);
        if (text == null) return;
        tag.putString(KEY, text.getString());
        tag.putString(PRESENT, json);
    }

    /** The name in {@code tag} is a plain one a mod wrote, not the present game's text. */
    public static void plain(CompoundTag tag) {
        tag.putString(PRESENT, "");
    }

    /** Before another save into the same tag: the name of the earlier one goes. */
    public static void forget(CompoundTag tag) {
        if (!isOld(tag)) return;
        tag.remove(KEY);
        tag.remove(PRESENT);
    }

    /** Whether the name in {@code tag} is the plain one of {@link #old}, whatever it looks like. */
    public static boolean isOld(CompoundTag tag) {
        return tag.contains(PRESENT, Tag.TAG_STRING);
    }

    /**
     * The tag as the present game reads it; the same one when {@link #old} did not write it. 1.7.10 itself saved an empty name for every mob without one,
     * which the present game would report as broken text, mob by mob.
     */
    public static CompoundTag present(CompoundTag tag, HolderLookup.Provider registries) {
        if (!isOld(tag) && !(tag.contains(KEY, Tag.TAG_STRING) && tag.getString(KEY).isEmpty())) return tag;
        CompoundTag out = new CompoundTag();
        for (String key : tag.getAllKeys()) if (!key.equals(PRESENT) && !key.equals(KEY)) out.put(key, tag.get(key));
        Component name = name(tag, registries);
        if (name != null) out.putString(KEY, Component.Serializer.toJson(name, registries));
        return out;
    }

    /** The name in a tag of {@link #old}, with its colour when the mod left it alone; null for none. */
    public static Component name(CompoundTag tag, HolderLookup.Provider registries) {
        String plain = tag.getString(KEY);
        if (plain.isEmpty()) return null;
        Component text = text(tag.getString(PRESENT), registries);
        return text != null && text.getString().equals(plain) ? text : Component.literal(plain);
    }

    /**
     * After a mod's writer had the tag the game saves: bare text it put there becomes a text component, without which the game would not read the name.
     * The game's own, with its colour, stays where the mod left it alone or wrote the same text.
     *
     * @param before the name the game had written, null for none
     */
    public static void written(CompoundTag saved, String before, HolderLookup.Provider registries) {
        if (!saved.contains(KEY, Tag.TAG_STRING)) return;
        String now = saved.getString(KEY);
        if (now.equals(before)) return;
        Component text = before == null ? null : text(before, registries);
        if (now.isEmpty()) saved.remove(KEY);
        else if (text != null && text.getString().equals(now)) saved.putString(KEY, before);
        else saved.putString(KEY, Component.Serializer.toJson(Component.literal(now), registries));
    }

    /** The name in the tag the game saves, for {@link #written}; null for none. */
    public static String saved(CompoundTag tag) {
        return tag.contains(KEY, Tag.TAG_STRING) ? tag.getString(KEY) : null;
    }

    private static Component text(String json, HolderLookup.Provider registries) {
        try {
            return Component.Serializer.fromJson(json, registries);
        } catch (RuntimeException e) {
            return null; // plain already
        }
    }
}
