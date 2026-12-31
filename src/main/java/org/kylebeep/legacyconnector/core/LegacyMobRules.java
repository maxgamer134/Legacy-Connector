package org.kylebeep.legacyconnector.core;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;

/**
 * Numbers of the old games' mob classes that 1.21.1 changed, for the hosts of old mobs only (the comparison, version by version, is
 * {@code tools/dev/mob-rules-audit.tsv}).
 */
public final class LegacyMobRules {
    private LegacyMobRules() {}

    /**
     * What a place costs a mob on its way. No old game knew a place beside water; up to 1.8.9 water was as good as ground unless the mod had the mob
     * avoid it, and a swimmer already in the water could always go on.
     */
    public static float pathCost(PathType type, float cost, boolean freeWater, boolean swims) {
        if (type == PathType.WATER_BORDER) return cost == type.getMalus() ? 0.0F : cost;
        if (type != PathType.WATER || !freeWater) return cost;
        return cost == type.getMalus() || cost < 0.0F && swims ? 0.0F : cost;
    }

    /**
     * What water costs the search of a path asked from the world with {@code avoidWater}: 1.7.10's PathFinder shut water off, except for a mob
     * already in it whose search may drown it (its last argument, {@code swim}); without the flag water was as good as ground.
     */
    public static float searchWaterCost(boolean avoid, boolean swim, boolean inWater) {
        return avoid && !(swim && inWater) ? -1.0F : 0.0F;
    }

    /** {@code applyEntityCollision}: the pushed one's {@code entityCollisionReduction} takes its share from both pushes (1: neither moves). */
    public static void push(Entity pushed, Entity other, float reduction, Runnable push) {
        if (reduction == 0.0F) {
            push.run();
            return;
        }
        Vec3 before = pushed.getDeltaMovement();
        Vec3 otherBefore = other.getDeltaMovement();
        push.run();
        pushed.setDeltaMovement(reduced(before, pushed.getDeltaMovement(), reduction));
        other.setDeltaMovement(reduced(otherBefore, other.getDeltaMovement(), reduction));
    }

    static Vec3 reduced(Vec3 before, Vec3 after, float reduction) {
        return before.add(after.subtract(before).scale(1.0D - reduction));
    }

    /** Damage left after armour up to 1.8.9: each point takes a twenty-fifth, however hard the blow. */
    public static float afterArmour(float damage, int points) {
        return damage * (25 - Math.min(25, Math.max(0, points))) / 25.0F;
    }

    /** How far a walking mob turns towards its way in a tick: 30 degrees up to 1.8.9 ({@code EntityMoveHelper}, Beta's {@code tickLiving}), 90 since. */
    public static float walkingTurn(float most) {
        return Math.min(30.0F, most);
    }

    /** What a mob paddles with in water: up to 1.7.10 one with the new AI had twice the push. */
    public static float paddle(float amount, boolean newAi) {
        return newAi ? amount * 2.0F : amount;
    }
}
