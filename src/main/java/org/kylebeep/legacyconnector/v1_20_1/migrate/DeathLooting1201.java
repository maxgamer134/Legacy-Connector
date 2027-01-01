package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/**
 * The looting level 1.16-1.20 passed to {@code LivingEntity.dropCustomDeathLoot(source, looting, recentlyHit)} (Forge's {@code getLootingLevel}:
 * the killer's looting enchantment through {@code LootingLevelEvent}), which 1.21.1 dropped: {@code Mob.dropCustomDeathLoot} applies looting as the
 * enchantment's equipment drop chance. A mixin that replaced the parameter (argmap {@code DeathLooting1201.read@}, flag
 * {@code answer<p>=DeathLooting1201.answer}) reads the level of the death being handled; its answer moves the equipment drop roll as 1.16 did
 * ({@code max(random - looting * 0.01, 0) < chance}, {@code Mob1201DeathLootingMixin}). {@code LivingEntityDeathLooting1201Mixin} brackets each
 * {@code dropAllDeathLoot}.
 */
public final class DeathLooting1201 {
    private static final class Death {
        final int base;
        int delta;

        Death(int base) {
            this.base = base;
        }
    }

    private static final ThreadLocal<Death> CURRENT = new ThreadLocal<>();

    private DeathLooting1201() {}

    /** {@code dropAllDeathLoot} begins: the level Forge would have passed for this death (computed only when a mixin asks). */
    public static void begin(LivingEntity target, DamageSource source) {
        CURRENT.set(null);
        LAZY.set(new Object[] {target, source});
    }

    public static void end() {
        CURRENT.remove();
        LAZY.remove();
    }

    private static final ThreadLocal<Object[]> LAZY = new ThreadLocal<>();

    private static Death death() {
        Death d = CURRENT.get();
        if (d != null) return d;
        Object[] pending = LAZY.get();
        int base = 0;
        if (pending != null) {
            DamageSource source = (DamageSource) pending[1];
            base = legacyconnector.v1_20_1.ForgeApiTail1201.commonHooksLootingLevel((LivingEntity) pending[0], source == null ? null : source.getEntity(), source);
        }
        d = new Death(base);
        CURRENT.set(d);
        return d;
    }

    /** The looting level a handler reads: Forge's, as an earlier handler of the same death replaced it. */
    public static int read() {
        Death d = death();
        return d.base + d.delta;
    }

    /** Whether a death is being handled ({@link #read} then answers Forge's level of it). */
    static boolean active() {
        return CURRENT.get() != null || LAZY.get() != null;
    }

    /** A handler that read {@code read} answered {@code answer}. */
    public static void answer(int read, int answer) {
        death().delta += answer - read;
    }

    /** How much the mixins raised (or lowered) the looting level of the death being handled: 0 when none replaced it. */
    public static int delta() {
        Death d = CURRENT.get();
        return d == null ? 0 : d.delta;
    }
}
