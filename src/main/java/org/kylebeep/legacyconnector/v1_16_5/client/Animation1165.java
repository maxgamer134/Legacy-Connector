package org.kylebeep.legacyconnector.v1_16_5.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;

/**
 * Forge 36's {@code net.minecraftforge.client.model.animation.Animation} (removed in Forge 37 together with the animation state machine API):
 * the clock its static helpers answered, which libraries also used as the render partial tick. Only the clock is hosted; the state machines
 * it drove are not.
 */
public enum Animation1165 {
    INSTANCE;

    /** The partial tick of the frame being rendered (Forge 36 kept the render tick event's value; 1.21.1's game timer answers it). */
    public static float getPartialTickTime() {
        Minecraft mc = Minecraft.getInstance();
        return mc == null ? 0f : mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }

    /** Seconds of game time, as Forge 36 answered it. */
    public static float getWorldTime(Level world) {
        return getWorldTime(world, 0f);
    }

    /** Seconds of game time plus the given part of a tick, as Forge 36 answered it. */
    public static float getWorldTime(Level world, float tickProgress) {
        return (world.getGameTime() + tickProgress) / 20f;
    }
}
