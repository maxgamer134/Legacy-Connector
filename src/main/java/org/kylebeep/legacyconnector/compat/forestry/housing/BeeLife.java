package org.kylebeep.legacyconnector.compat.forestry.housing;

/**
 * Forestry 4's lifespan factor against Forestry CE's aging factor. Forestry 4 took {@code 1 / factor} of a queen's life in a work cycle (three times the
 * factor is three times the life, less than 0.001 kills at once); CE takes the factor itself, and a negative one kills at once. No Forestry CE class is
 * named here.
 */
final class BeeLife {
    /** Below this Forestry 4's queen died in the first cycle. */
    private static final float DEADLY = 0.001f;

    private BeeLife() {}

    /** CE's aging so far, after an old modifier's lifespan factor. */
    static float aging(float aging, float lifespan) {
        return aging < 0 || lifespan < DEADLY ? -1f : aging / lifespan;
    }

    /** The old lifespan factor so far, after a modern modifier that answers this for an aging of 1. */
    static float lifespan(float lifespan, float aging) {
        // a modern modifier may stop aging (0); the old factor for that is a life without an end in sight
        return aging < 0 ? 0f : lifespan / Math.max(aging, 1.0e-6f);
    }
}
