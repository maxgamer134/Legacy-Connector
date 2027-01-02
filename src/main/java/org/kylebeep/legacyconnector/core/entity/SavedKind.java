package org.kylebeep.legacyconnector.core.entity;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;

/**
 * What an entity really is, in a tag an old mod saved it into. An old game knows a husk as a "Zombie", and mods look things up by that name (what a scan
 * shows, what a head drops), so it keeps it; a mod that caught the husk writes the name as the tag's id and would make a zombie of it. The
 * present id goes beside it and counts as long as the tag still names the same old kind.
 * What the old game told apart by a number in the data (a donkey, a wither skeleton) is what the number says once a mod has changed it.
 */
public final class SavedKind {
    private static final String KEY = "LegacyConnectorKind", NAME = "Name", ID = "Id", NUMBERS = "Numbers";
    private static final String[] KEYS = {"Type", "SkeletonType", "ZombieType", "IsVillager", "Elder"};

    private SavedKind() {}

    /** Notes that the entity named {@code name} is a {@code type}, when the name alone stands for {@code named}. */
    public static void note(CompoundTag tag, String name, EntityType<?> named, EntityType<?> type) {
        forget(tag);
        if (name == null || named == null || named == type || !type.canSerialize()) return;
        CompoundTag kind = new CompoundTag();
        kind.putString(NAME, name);
        kind.putString(ID, BuiltInRegistries.ENTITY_TYPE.getKey(type).toString());
        kind.put(NUMBERS, numbers(tag));
        tag.put(KEY, kind);
    }

    private static CompoundTag numbers(CompoundTag tag) {
        CompoundTag out = new CompoundTag();
        for (String key : KEYS) if (tag.contains(key)) out.put(key, tag.get(key).copy());
        return out;
    }

    /** What the note says, or null. */
    private static String noted(CompoundTag tag, String name) {
        if (!tag.contains(KEY, Tag.TAG_COMPOUND)) return null;
        CompoundTag kind = tag.getCompound(KEY);
        return kind.getString(NAME).equals(name) && kind.getCompound(NUMBERS).equals(numbers(tag)) ? kind.getString(ID) : null;
    }

    /** What the numbers of 1.7.10 to 1.10 say a mob of that old name is, or null when they say nothing. */
    static EntityType<? extends Mob> byNumber(CompoundTag tag, String name) {
        if (name == null) return null;
        switch (name) {
            case "EntityHorse":
                if (!tag.contains("Type", Tag.TAG_ANY_NUMERIC)) return null;
                return switch (tag.getInt("Type")) {
                    case 0 -> EntityType.HORSE;
                    case 1 -> EntityType.DONKEY;
                    case 2 -> EntityType.MULE;
                    case 3 -> EntityType.ZOMBIE_HORSE;
                    case 4 -> EntityType.SKELETON_HORSE;
                    default -> null;
                };
            case "Skeleton":
                if (!tag.contains("SkeletonType", Tag.TAG_ANY_NUMERIC)) return null;
                return switch (tag.getByte("SkeletonType")) {
                    case 0 -> EntityType.SKELETON;
                    case 1 -> EntityType.WITHER_SKELETON;
                    case 2 -> EntityType.STRAY;
                    default -> null;
                };
            case "Zombie":
                // 1.10 reads its number after the yes or no of before; where both were written, the one a mod has changed since counts
                CompoundTag then = tag.getCompound(KEY).getCompound(NUMBERS);
                // (a plain zombie has no note: it was written with the number 0 and no yes)
                boolean changed = tag.contains("ZombieType", Tag.TAG_ANY_NUMERIC) && then.getBoolean("IsVillager") != tag.getBoolean("IsVillager")
                        && then.getInt("ZombieType") == tag.getInt("ZombieType");
                if (changed && !tag.getBoolean("IsVillager")) return EntityType.ZOMBIE;
                if (!changed && tag.contains("ZombieType", Tag.TAG_ANY_NUMERIC)) {
                    int type = tag.getInt("ZombieType");
                    return type == 0 ? EntityType.ZOMBIE : type == 6 ? EntityType.HUSK : type > 0 && type < 6 ? EntityType.ZOMBIE_VILLAGER : null;
                }
                return tag.getBoolean("IsVillager") ? EntityType.ZOMBIE_VILLAGER : null;
            case "Guardian":
                return !tag.contains("Elder") ? null : tag.getBoolean("Elder") ? EntityType.ELDER_GUARDIAN : EntityType.GUARDIAN;
            default:
                return null;
        }
    }

    /** Writes the number 1.10 had for a mob of that old name, which mods read and change. */
    public static void number(CompoundTag tag, String name, EntityType<?> type, int zombieType) {
        if (name == null) return;
        switch (name) {
            case "EntityHorse" -> tag.putInt("Type", type == EntityType.DONKEY || type == EntityType.LLAMA || type == EntityType.TRADER_LLAMA ? 1
                    : type == EntityType.MULE ? 2 : type == EntityType.ZOMBIE_HORSE ? 3 : type == EntityType.SKELETON_HORSE ? 4 : 0);
            case "Skeleton" -> tag.putByte("SkeletonType", (byte) (type == EntityType.WITHER_SKELETON ? 1 : type == EntityType.STRAY ? 2 : 0));
            case "Zombie" -> {
                tag.putInt("ZombieType", zombieType);
                boolean villager = zombieType > 0 && zombieType < 6; // so did 1.8 and 1.9 write it
                if (villager) tag.putBoolean("IsVillager", true);
                else tag.remove("IsVillager");
                if (villager) tag.putInt("VillagerProfession", zombieType - 1);
            }
            case "Guardian" -> tag.putBoolean("Elder", type == EntityType.ELDER_GUARDIAN);
            default -> {}
        }
    }

    /** Before another save into the same tag. */
    public static void forget(CompoundTag tag) {
        tag.remove(KEY);
    }

    /** The type of the mob whose data these are, or null when they don't say. */
    @SuppressWarnings("unchecked")
    public static EntityType<? extends Mob> mob(CompoundTag tag, String name) {
        String id = noted(tag, name);
        return id == null ? byNumber(tag, name) : (EntityType<? extends Mob>) EntityType.byString(id).orElse(null);
    }

    /** The present id of what was saved where it is more than the old name says, or null. */
    public static String id(CompoundTag tag, String name) {
        String id = noted(tag, name);
        if (id != null) return id;
        EntityType<?> type = byNumber(tag, name);
        return type == null || type == EntityType.HORSE || type == EntityType.SKELETON || type == EntityType.ZOMBIE || type == EntityType.GUARDIAN ? null
                : BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
    }
}
