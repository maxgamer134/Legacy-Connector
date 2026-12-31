package org.kylebeep.legacyconnector.core;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;

/**
 * A legacy block that says itself which fluid does not flow into it, by its material as {@code BlockDynamicLiquid} of 1.7.10 and 1.12.2 asked it each time:
 * not into one that blocks movement, nor into a portal's (1.12.2 the structure void's too), nor into lava's or the flowing liquid's own. 1.21.1 names
 * the game's own portals and goes by what the block state was given when it was made.
 */
public interface FluidProof {
    boolean mcc$fluidProof(BlockState state, Fluid fluid);

    /** Whether the block is of the water material, which lava turns to stone, or is turned to stone by ({@link LavaOnOldWater}). */
    boolean mcc$waterMaterial(BlockState state);

    static boolean water(BlockState state) {
        return state.getBlock() instanceof FluidProof block && block.mcc$waterMaterial(state);
    }

    static boolean refuses(BlockState state, Fluid fluid) {
        return state.getBlock() instanceof FluidProof block && block.mcc$fluidProof(state, fluid);
    }
}
