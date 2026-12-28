package org.kylebeep.legacyconnector.v1_16_5.migrate;

import net.minecraft.advancements.criterion.MinMaxBounds;

/**
 * 1.16's {@code MinMaxBounds.Floats} (MCP {@code FloatBound}) became 1.17's {@code MinMaxBounds.Doubles} (forward stage A1 renames the class): its
 * float-typed members take doubles now. A float widens to a double exactly, so the checks and ranges are the ones the mod built.
 */
public final class Bounds1165 {
    private Bounds1165() {}

    /** {@code Floats.matches(float)}. */
    public static boolean matches(MinMaxBounds.Doubles bounds, float value) {
        return bounds.matches(value);
    }

    /** {@code Floats.exactly(float)}. */
    public static MinMaxBounds.Doubles exactly(float value) {
        return MinMaxBounds.Doubles.exactly(value);
    }

    /** {@code Floats.between(float, float)}. */
    public static MinMaxBounds.Doubles between(float min, float max) {
        return MinMaxBounds.Doubles.between(min, max);
    }

    /** {@code Floats.atLeast(float)}. */
    public static MinMaxBounds.Doubles atLeast(float min) {
        return MinMaxBounds.Doubles.atLeast(min);
    }

    /** {@code Floats.atMost(float)}. */
    public static MinMaxBounds.Doubles atMost(float max) {
        return MinMaxBounds.Doubles.atMost(max);
    }
}
