package org.kylebeep.legacyconnector.core.entity;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.util.Map;
import net.minecraft.world.entity.Entity;

/**
 * When an entity's walking reaches the block under it. Up to 1.12.2 {@code Entity.moveEntity} asked {@code canTriggerWalking()} first (no for silverfish,
 * bats, squid, boats, minecarts, items and whatever a mod says no for), left out riders and sneaking players, and only then told the block. 1.21.1 tells
 * the block of every move on the ground, whoever moves; what became of {@code canTriggerWalking} is the movement emission: one with sounds for yes.
 */
public final class Footsteps {
    /** {@code Entity.getMovementEmission()} is protected. */
    private static final MethodHandle EMISSION;

    static {
        try {
            var method = Entity.class.getDeclaredMethod("getMovementEmission");
            method.setAccessible(true);
            EMISSION = MethodHandles.lookup().unreflect(method);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private Footsteps() {}

    /** Whether the old game would have told a block that the entity walks on it: {@code canTriggerWalking()}, no player sneaking or flying, nobody riding. */
    public static boolean walks(Entity entity) {
        if (entity.isPassenger()) return false;
        try {
            return ((Entity.MovementEmission) EMISSION.invokeExact(entity)).emitsSounds();
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * The walked distance each entity has to pass for its next step (1.7.10's nextStepDistance, on the modern moveDist). Identity keys: Entity.equals
     * compares ids, so in singleplayer the client player and the server player would share one entry, each side's distance reset the other's, and a block
     * acting per step act many times per step.
     */
    private static final Map<Entity, float[]> NEXT = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /**
     * Whether the entity has made a step since the last yes: up to 1.7.10 a block was told once per step, when the walked distance had passed the next whole
     * number. That number starts at 1 for a new entity (it lands without a step), so one met for the first time has to finish the step it is in.
     */
    public static boolean stepped(Entity entity) {
        float walked = entity.moveDist;
        float[] next = NEXT.computeIfAbsent(entity, e -> new float[] {(int) walked + 1});
        synchronized (next) {
            if (walked < next[0] - 1.0F) next[0] = (int) walked + 1; // a reset distance (respawn, dimension change)
            if (walked <= next[0] || !walks(entity)) return false;
            next[0] = (int) walked + 1;
            return true;
        }
    }
}
