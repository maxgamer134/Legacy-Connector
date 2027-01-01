package org.kylebeep.legacyconnector.v1_19_2.migrate;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;

/**
 * Which of the three damage source classes of 1.19.2 a source was: {@code DamageSource} without an entity, {@code EntityDamageSource} with an attacker,
 * {@code IndirectEntityDamageSource} with a projectile or the like and the one who sent it. Since 1.19.4 all are {@code DamageSource}s. A source a mod
 * up to 1.19.2 made is of the class it was made of; of any other its entities tell ({@code DamageKinds1192Pass} sends the mods' tests here).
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

    /** {@code (EntityDamageSource) o}: a source of the game is shown as one of the same type with the same entities. */
    public static LegacyEntityDamageSource1192 asEntity(Object o) {
        return o instanceof LegacyEntityDamageSource1192 || !isEntity(o) ? (LegacyEntityDamageSource1192) o : view((DamageSource) o);
    }

    /** {@code (IndirectEntityDamageSource) o}. */
    public static LegacyIndirectEntityDamageSource1192 asIndirect(Object o) {
        return (LegacyIndirectEntityDamageSource1192) (o instanceof LegacyIndirectEntityDamageSource1192 || !isIndirect(o) ? o : view((DamageSource) o));
    }

    /** {@code o.getClass()} where a mod compares it with one of the three. A class of a mod's own stays what it is. */
    public static Class<?> classOf(Object o) {
        Class<?> c = o.getClass();
        if (c == LegacyDamageSource1192.class) return DamageSource.class;
        return c == DamageSource.class ? kind((DamageSource) o) : c;
    }

    private static Class<? extends DamageSource> kind(DamageSource s) {
        Entity direct = s.getDirectEntity(), causing = s.getEntity();
        // 1.19.2 named only who set the explosion off, and had a plain source when nobody did
        if (s.is(DamageTypes.EXPLOSION) || s.is(DamageTypes.PLAYER_EXPLOSION)) return causing == null ? DamageSource.class : LegacyEntityDamageSource1192.class;
        if (direct == null && causing == null) return DamageSource.class;
        // a fireball nobody shot was its own owner
        return direct == causing && !s.is(DamageTypes.UNATTRIBUTED_FIREBALL) ? LegacyEntityDamageSource1192.class : LegacyIndirectEntityDamageSource1192.class;
    }

    private static LegacyEntityDamageSource1192 view(DamageSource s) {
        ResourceKey<DamageType> key = s.typeHolder().unwrapKey().orElse(DamageTypes.GENERIC);
        Entity direct = s.getDirectEntity(), causing = s.getEntity();
        if (kind(s) == LegacyIndirectEntityDamageSource1192.class) return new LegacyIndirectEntityDamageSource1192(s.getMsgId(), key, direct, causing, true);
        LegacyEntityDamageSource1192 view = s.is(DamageTypes.EXPLOSION) || s.is(DamageTypes.PLAYER_EXPLOSION)
                ? new LegacyEntityDamageSource1192(s.getMsgId(), key, causing, causing, true)
                : new LegacyEntityDamageSource1192(s.getMsgId(), key, direct, causing, true);
        if (s.is(DamageTypes.THORNS)) view.setThorns();
        return view;
    }
}
