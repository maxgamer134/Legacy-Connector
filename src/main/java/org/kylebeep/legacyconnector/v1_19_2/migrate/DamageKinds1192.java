package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.util.HostedDamageSource;

/**
 * Which of the three damage source classes of 1.19.2 a source was: {@code DamageSource} without an entity, {@code EntityDamageSource} with an attacker,
 * {@code IndirectEntityDamageSource} with a projectile or the like and the one who sent it. Since 1.19.4 all are {@code DamageSource}s. A source a mod
 * up to 1.19.2 made is of the class it was made of; of any other its damage type tells where 1.19.2 always made the same class, else its entities
 * ({@code DamageKinds1192Pass} sends the mods' tests and casts here).
 */
public final class DamageKinds1192 {
    private DamageKinds1192() {}

    /** Made at the first question: a mod may reach this class while mixins are still being prepared, when no class of the game may be loaded. */
    private static final class Types {
        /** Plain constants without an entity up to 1.19.2; today the falling block is named as the attacker. */
        static final Set<ResourceKey<DamageType>> FALLING = Set.of(DamageTypes.FALLING_ANVIL, DamageTypes.FALLING_BLOCK, DamageTypes.FALLING_STALACTITE);

        /** What 1.19.2's {@code DamageSource} always made an {@code IndirectEntityDamageSource}, also when both entities are one: an arrow nobody shot is its own attacker. */
        static final Set<ResourceKey<DamageType>> SENT = Set.of(DamageTypes.ARROW, DamageTypes.TRIDENT, DamageTypes.MOB_PROJECTILE, DamageTypes.SPIT,
                DamageTypes.FIREWORKS, DamageTypes.FIREBALL, DamageTypes.UNATTRIBUTED_FIREBALL, DamageTypes.WITHER_SKULL, DamageTypes.THROWN, DamageTypes.INDIRECT_MAGIC);
    }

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
        return o instanceof DamageSource s && plain(s) ? kind(s) : c;
    }

    /** {@code EntityDamageSource.isThorns()}. */
    public static boolean isThorns(DamageSource s) {
        return s instanceof LegacyEntityDamageSource1192 own ? own.isThorns() : s.is(DamageTypes.THORNS) || ChangedDamage1192.has(s, ChangedDamage1192.THORNS);
    }

    /** {@code EntityDamageSource.setThorns()}. */
    public static DamageSource setThorns(DamageSource s) {
        return s instanceof LegacyEntityDamageSource1192 own ? own.setThorns() : ChangedDamage1192.add(s, ChangedDamage1192.THORNS);
    }

    /** {@code getEntity()}: the attacker; nobody for a source that had no entity. */
    @Nullable
    public static Entity getEntity(DamageSource s) {
        return plain(s) && falling(s) ? null : s.getEntity();
    }

    /** {@code getDirectEntity()}: what hit. Of an explosion 1.19.2 knew only who set it off. */
    @Nullable
    public static Entity getDirectEntity(DamageSource s) {
        if (!plain(s)) return s.getDirectEntity(); // a mod's own answers for itself
        return falling(s) ? null : explosion(s) ? s.getEntity() : s.getDirectEntity();
    }

    /** {@code getSourcePosition()}: where the direct entity is. */
    @Nullable
    public static Vec3 getSourcePosition(DamageSource s) {
        Entity direct = getDirectEntity(s);
        return direct == s.getDirectEntity() ? s.getSourcePosition() : direct == null ? null : direct.position();
    }

    /** The game's own class, or the modern form of a 1.12.2 mod's source; any other class answers for itself. */
    private static boolean plain(DamageSource s) {
        return s.getClass() == DamageSource.class || s.getClass() == HostedDamageSource.class;
    }

    private static boolean falling(DamageSource s) {
        return s.typeHolder().is(Types.FALLING::contains);
    }

    private static boolean explosion(DamageSource s) {
        return s.is(DamageTypes.EXPLOSION) || s.is(DamageTypes.PLAYER_EXPLOSION);
    }

    private static Class<? extends DamageSource> kind(DamageSource s) {
        if (falling(s)) return DamageSource.class;
        Entity direct = s.getDirectEntity(), causing = s.getEntity();
        // 1.19.2 named only who set the explosion off, and had a plain source when nobody did
        if (explosion(s)) return causing == null ? DamageSource.class : LegacyEntityDamageSource1192.class;
        if (direct == null && causing == null) return DamageSource.class;
        return direct == causing && !s.typeHolder().is(Types.SENT::contains) ? LegacyEntityDamageSource1192.class : LegacyIndirectEntityDamageSource1192.class;
    }
}
