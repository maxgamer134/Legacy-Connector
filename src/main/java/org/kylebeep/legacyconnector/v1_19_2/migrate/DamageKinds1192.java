package org.kylebeep.legacyconnector.v1_19_2.migrate;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;

/**
 * Which of the three damage source classes of 1.19.2 a source was: {@code DamageSource} without an entity, {@code EntityDamageSource} with an attacker,
 * {@code IndirectEntityDamageSource} with a projectile or the like and the one who sent it. Since 1.19.4 all are {@code DamageSource}s. A source a mod
 * up to 1.19.2 made is of the class it was made of; of any other its entities tell ({@code DamageKinds1192Pass} sends the mods' tests and casts here).
 */
public final class DamageKinds1192 {
    private DamageKinds1192() {}

    /** {@code o instanceof EntityDamageSource}. */
    public static boolean isEntity(Object o) {
        return o instanceof LegacyDamageSource1192 ? o instanceof LegacyEntityDamageSource1192 : o instanceof DamageSource s && kind(s) != DamageSource.class;
    }

    /** {@code o instanceof IndirectEntityDamageSource}. */
    public static boolean isIndirect(Object o) {
        return o instanceof LegacyDamageSource1192 ? o instanceof LegacyIndirectEntityDamageSource1192
                : o instanceof DamageSource s && kind(s) == LegacyIndirectEntityDamageSource1192.class;
    }

    /** {@code (EntityDamageSource) o}: the same object, or the exception the cast threw. */
    public static DamageSource asEntity(Object o) {
        return o == null || isEntity(o) ? (DamageSource) o : LegacyEntityDamageSource1192.class.cast(o);
    }

    /** {@code (IndirectEntityDamageSource) o}. */
    public static DamageSource asIndirect(Object o) {
        return o == null || isIndirect(o) ? (DamageSource) o : LegacyIndirectEntityDamageSource1192.class.cast(o);
    }

    /** {@code o.getClass()} where a mod compares it with one of the three. A class of a mod's own stays what it is. */
    public static Class<?> classOf(Object o) {
        Class<?> c = o.getClass();
        if (c == LegacyDamageSource1192.class) return DamageSource.class;
        return c == DamageSource.class ? kind((DamageSource) o) : c;
    }

    /** {@code EntityDamageSource.isThorns()}. */
    public static boolean isThorns(DamageSource s) {
        return s instanceof LegacyEntityDamageSource1192 own ? own.isThorns() : s.is(DamageTypes.THORNS) || ChangedDamage1192.has(s, ChangedDamage1192.THORNS);
    }

    /** {@code EntityDamageSource.setThorns()}. */
    public static DamageSource setThorns(DamageSource s) {
        return s instanceof LegacyEntityDamageSource1192 own ? own.setThorns() : ChangedDamage1192.add(s, ChangedDamage1192.THORNS);
    }

    private static Class<? extends DamageSource> kind(DamageSource s) {
        Entity direct = s.getDirectEntity(), causing = s.getEntity();
        // 1.19.2 named only who set the explosion off, and had a plain source when nobody did
        if (s.is(DamageTypes.EXPLOSION) || s.is(DamageTypes.PLAYER_EXPLOSION)) return causing == null ? DamageSource.class : LegacyEntityDamageSource1192.class;
        if (direct == null && causing == null) return DamageSource.class;
        // a fireball nobody shot was its own owner
        return direct == causing && !s.is(DamageTypes.UNATTRIBUTED_FIREBALL) ? LegacyEntityDamageSource1192.class : LegacyIndirectEntityDamageSource1192.class;
    }
}
