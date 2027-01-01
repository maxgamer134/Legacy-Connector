package org.kylebeep.legacyconnector.core;

import java.util.function.BiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

/**
 * The place whose fluid is being worked out. {@code BlockDynamicLiquid.updateTick} of 1.12.2 found two sources beside the place it was updating and then
 * asked the mods once whether that place becomes one. The modern game asks about every source it finds, by the source's own place: a handler that looks at
 * the position (a claim, a layer of the world) judged the wrong block, up to four times.
 */
public final class FluidGaps {
    private static final class Gap {
        final Level level;
        final BlockPos pos;
        final BlockState state;
        boolean asked;
        Boolean answer;

        Gap(Level level, BlockPos pos, BlockState state) {
            this.level = level;
            this.pos = pos;
            this.state = state;
        }
    }

    private static final ThreadLocal<Gap> CURRENT = new ThreadLocal<>();

    private FluidGaps() {}

    /** Around {@code FlowingFluid.getNewLiquid}. */
    public static FluidState working(Level level, BlockPos pos, BlockState state, java.util.function.Supplier<FluidState> liquid) {
        Gap outer = CURRENT.get();
        CURRENT.set(new Gap(level, pos, state));
        try {
            return liquid.get();
        } finally {
            if (outer == null) CURRENT.remove();
            else CURRENT.set(outer);
        }
    }

    /**
     * What the mods say to a source here: true, false, or null for the fluid's own rule. {@code source} is the source the game asks about; without a gap (a
     * fluid with rules of its own) that place itself is asked about.
     */
    public static Boolean answer(Level level, BlockPos source, BlockState state, BiFunction<BlockPos, BlockState, Boolean> mods) {
        Gap gap = CURRENT.get();
        if (gap == null || gap.level != level || gap.pos.distManhattan(source) != 1) return mods.apply(source, state);
        if (!gap.asked) {
            gap.asked = true;
            var kind = state.getFluidState().getType();
            int sources = 0;
            for (Direction side : Direction.Plane.HORIZONTAL) {
                FluidState beside = level.getFluidState(gap.pos.relative(side));
                if (beside.isSource() && beside.getType().isSame(kind)) sources++;
            }
            if (sources >= 2) gap.answer = mods.apply(gap.pos.immutable(), gap.state);
        }
        return gap.answer;
    }
}
