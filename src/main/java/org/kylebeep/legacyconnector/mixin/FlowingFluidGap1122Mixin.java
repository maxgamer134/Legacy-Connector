package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import org.kylebeep.legacyconnector.core.FluidGaps;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldEvents1122;
import org.spongepowered.asm.mixin.Mixin;

/** 1.12.2 mods are asked about the place that would become a source ({@link FluidGaps}), only while one of them listens. */
@Mixin(FlowingFluid.class)
public abstract class FlowingFluidGap1122Mixin {
    @WrapMethod(method = "getNewLiquid")
    private FluidState legacyconnector$gap(Level level, BlockPos pos, BlockState state, Operation<FluidState> original) {
        if (!WorldEvents1122.asksForSources()) return original.call(level, pos, state);
        return FluidGaps.working(level, pos, state, () -> original.call(level, pos, state));
    }
}
