package org.kylebeep.legacyconnector.v1_19_2.migrate;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.equine.SkeletonHorse;
import org.kylebeep.legacyconnector.util.LegacyCallers;

/**
 * Riding under water, for the mounts of mods of 1.13.2 to 1.19.2. {@code LivingEntity.rideableUnderWater()} said no there (the skeleton horse yes), so a rider
 * fell off any living mount whose head-high water it entered, unless the mod said otherwise; now only the types in the tag {@code dismounts_underwater} let it
 * go, and those mods never named theirs. A mod's own answer reaches {@code dismountsUnderwater()} through the bridges of the tables.
 */
public final class WaterMounts1192 {
    private static final ClassValue<Boolean> LETS_GO = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return living(type) && oldRule(LegacyCallers.sourceVersion(type));
        }
    };

    private WaterMounts1192() {}

    /** Whether the entity is a living mount of such a mod, which lets its rider go by default. */
    public static boolean letsGo(Entity mount) {
        return LETS_GO.get(mount.getClass());
    }

    static boolean living(Class<?> type) {
        return LivingEntity.class.isAssignableFrom(type) && !SkeletonHorse.class.isAssignableFrom(type);
    }

    /** 1.13 to 1.19.2 (the empty string is a 1.20.1 jar, a modern mod or the game). */
    static boolean oldRule(String sourceVersion) {
        String[] v = sourceVersion.split("[^0-9]+");
        if (v.length < 2 || !v[0].equals("1") || v[1].isEmpty()) return false;
        int minor = Integer.parseInt(v[1]);
        int patch = v.length > 2 && !v[2].isEmpty() ? Integer.parseInt(v[2]) : 0;
        return minor >= 13 && (minor < 19 || minor == 19 && patch <= 2);
    }
}
