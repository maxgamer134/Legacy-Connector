package org.kylebeep.legacyconnector.core;

import net.minecraft.world.level.block.state.BlockState;

/**
 * A legacy block that decides itself whether a ray trace meets it (1.7.10's and 1.12.2's {@code Block.canCollideCheck}, asked by
 * {@code World.rayTraceBlocks} for every block on the way): force fields, light sources and markers the crosshair and arrows go through.
 */
public interface RayPassed {
    /** Whether a ray goes through the block as if it was not there; {@code liquids}: the ray stops at liquids. */
    boolean mcc$passedByRays(BlockState state, boolean liquids);

    /** Whether any registered block answers for itself: without one no ray asks. */
    final class Asked {
        private static volatile boolean any;

        private Asked() {}

        public static void some() {
            any = true;
        }
    }

    static boolean passed(BlockState state, boolean liquids) {
        return Asked.any && state.getBlock() instanceof RayPassed block && block.mcc$passedByRays(state, liquids);
    }
}
