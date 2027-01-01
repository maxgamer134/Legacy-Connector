package org.kylebeep.legacyconnector.core;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * A mod's liquid block that is the game's water or lava to everything that looks at it, as every block of those materials was in the old game, but moves by
 * its own rules: the game's fluid at its place neither spreads nor sets fire by itself, and flows where the block says.
 */
public interface OwnLiquid {
    /** Set while the game registers its content, when the first such block is there; without one the game's fluids are not asked for their block. */
    class Known {
        private static volatile boolean any;

        private Known() {}

        public static void add() {
            any = true;
        }
    }

    /** Whether the block holds the game's own fluid at the moment (it may be a liquid with a fluid of its own instead). */
    boolean mcc$holdsGameFluid();

    /** Where the liquid flows at a position, or null when the game works that out from the levels around it. */
    Vec3 mcc$ownFlow(BlockGetter level, BlockPos pos, BlockState state);

    /** The state at the position when it is such a block, else null. */
    static BlockState at(BlockGetter level, BlockPos pos) {
        if (!Known.any) return null;
        BlockState state = level.getBlockState(pos);
        return state.getBlock() instanceof OwnLiquid own && own.mcc$holdsGameFluid() ? state : null;
    }
}
