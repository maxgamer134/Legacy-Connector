package org.kylebeep.legacyconnector.core;

import net.minecraft.world.level.block.state.BlockState;

/**
 * A legacy block no fluid flows into although it does not stop movement: {@code BlockDynamicLiquid} of 1.7.10 and 1.12.2 named the material of portals
 * (1.12.2 the structure void's too) before it asked whether the material blocks movement. 1.21.1 names the game's own portals instead, so water
 * washed a mod's portal away.
 */
public interface FluidProof {
    boolean mcc$fluidProof(BlockState state);

    static boolean refuses(BlockState state) {
        return state.getBlock() instanceof FluidProof block && block.mcc$fluidProof(state);
    }
}
