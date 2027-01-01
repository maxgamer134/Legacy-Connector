package org.kylebeep.legacyconnector.core;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;

/** Old Forge's {@code LivingSetAttackTargetEvent} at NeoForge's {@code LivingChangeTargetEvent}. */
public final class AttackTargets {
    private AttackTargets() {}

    /**
     * Old Forge posted its event after the target was stored: a handler reads the new target from the mob, and one that refuses it sets another
     * ({@code setAttackTarget(null)}), which stays. NeoForge asks before it stores, so the target is stored here first, and the change takes what the
     * handlers left.
     */
    public static void tell(LivingChangeTargetEvent event, Runnable post) {
        if (event.getTargetType() != LivingChangeTargetEvent.LivingTargetType.MOB_TARGET || !(event.getEntity() instanceof Mob mob)) {
            post.run();
            return;
        }
        LivingEntity before = mob.target;
        mob.target = event.getNewAboutToBeSetTarget();
        try {
            post.run();
        } finally {
            event.setNewAboutToBeSetTarget(mob.target);
            // the game stores the answer itself, and only when no later listener cancels
            mob.target = before;
        }
    }
}
