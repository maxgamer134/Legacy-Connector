package org.kylebeep.legacyconnector.core;

import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

/**
 * The knockback strength legacy code gives an arrow ({@code setKnockbackStrength}, the old Punch) when that arrow is a real modern one. A modern
 * arrow takes its knockback from the bow's enchantments and has no place for it: it is kept in the arrow's persistent data and applied on a hit
 * as the old arrow applied it.
 */
public final class LegacyArrowKnockback {
    private static final String KEY = "legacyconnector:knockback";
    private static final AtomicBoolean REGISTERED = new AtomicBoolean();

    private LegacyArrowKnockback() {}

    public static void set(AbstractArrow arrow, int strength) {
        arrow.getPersistentData().putInt(KEY, strength);
    }

    public static int get(AbstractArrow arrow) {
        return arrow.getPersistentData().getIntOr(KEY, 0);
    }

    /** Called by the event bridge of every version that has such arrows; the listener is added once. */
    public static void register(IEventBus bus) {
        if (!REGISTERED.compareAndSet(false, true)) return;
        bus.addListener((LivingDamageEvent.Post e) -> {
            if (!(e.getSource().getDirectEntity() instanceof AbstractArrow arrow)) return;
            int strength = get(arrow);
            if (strength <= 0) return;
            var motion = arrow.getDeltaMovement();
            double horizontal = Math.sqrt(motion.x * motion.x + motion.z * motion.z);
            if (horizontal <= 0.0D) return;
            e.getEntity().push(motion.x * strength * 0.6000000238418579D / horizontal, 0.1D, motion.z * strength * 0.6000000238418579D / horizontal);
            e.getEntity().hurtMarked = true;
        });
    }
}
