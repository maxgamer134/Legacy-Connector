package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/** Arguments a mod's {@code super} call needs that 1.20.1's method did not take. */
public final class SuperCalls1201 {
    private SuperCalls1201() {}

    /** {@code super.dispenseFrom(level, pos)}: 1.21.1 also takes the dispenser's state. */
    public static BlockState stateAt(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos);
    }
}
