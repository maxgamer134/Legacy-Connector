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
    private static final String KEY = "LegacyConnectorKind", NAME = "Name", ID = "Id", OLD = "Old";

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
        if (!tag.contains(KEY, Tag.TAG_COMPOUND)) return told(tag, name);
        CompoundTag kind = tag.getCompound(KEY);
        return kind.getString(NAME).equals(name) ? kind.getString(ID) : null;
    }

    /** The note of {@code tag} for one made from it in a mod's own world, which knows only the old kinds; null without one. */
    public static CompoundTag kept(CompoundTag tag) {
        return tag.get(KEY) instanceof CompoundTag kind ? kind.copy() : null;
    }

    /** Gives that note to what such a one saves, whose other keys are all the old version's. */
    public static void give(CompoundTag tag, CompoundTag kept) {
        CompoundTag kind = kept.copy();
        kind.putBoolean(OLD, true);
        tag.put(KEY, kind);
    }

    /** Whether one in a mod's own world saved this. */
    public static boolean inOldWords(CompoundTag tag) {
        return tag.getCompound(KEY).getBoolean(OLD);
    }

    /** The old name of what was saved as the present {@code id}, or null when nothing was noted or the tag says another one since. */
    public static String name(CompoundTag tag, String id) {
        CompoundTag kind = tag.getCompound(KEY);
        return kind.contains(NAME) && kind.getString(ID).equals(id) ? kind.getString(NAME) : null;
    }

    /**
     * A tag without the note, as the layer's builds up to 0.6.3 made them (creatures still sit in vials and nets): it is today's save of the mob, and most
     * kinds save a key that only they have. A mule saves nothing a donkey does not, and comes back as one; a husk and a drowned save what a zombie does.
     */
    private static String told(CompoundTag tag, String name) {
        if (!tag.contains("ArmorItems", Tag.TAG_LIST)) return null; // every mob's save of today has it; 1.7.10 wrote "Equipment"
        String kind = switch (name) {
            case "EntityHorse" -> tag.contains("Type") ? null
                    : tag.contains("Strength") ? tag.contains("DespawnDelay") ? "trader_llama" : "llama"
                    : tag.contains("ChestedHorse") ? "donkey"
                    : tag.contains("SkeletonTrap") ? "skeleton_horse"
                    : tag.contains("LastPoseTick") ? "camel"
                    : tag.contains("Variant") ? null : "zombie_horse";
            case "Zombie" -> tag.contains("VillagerData") ? "zombie_villager" : null;
            case "Skeleton" -> tag.getByte("SkeletonType") != 0 ? null
                    : tag.contains("sheared") ? "bogged" : tag.contains("StrayConversionTime") ? null : "stray";
            case "Ozelot" -> tag.contains("variant", Tag.TAG_STRING) ? "cat" : null;
            case "Squid" -> tag.contains("DarkTicksRemaining") ? "glow_squid" : null;
            default -> null;
        };
        return kind == null ? null : "minecraft:" + kind;
    }
}
