package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockCore;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockCore;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A piston asked the block itself for its hardness at its place: an old mod's block that is unbreakable only there (a locked door) does not move. */
@Mixin(PistonBaseBlock.class)
public abstract class PistonPlacedHardnessMixin {
    @WrapOperation(method = "isPushable", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getDestroySpeed(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)F"))
    private static float legacyconnector$placedHardness(BlockState state, BlockGetter level, BlockPos pos, Operation<Float> original) {
        return LegacyBlockCore.pistonHardness(state, level, pos, Legacy1122BlockCore.pistonHardness(state, level, pos, original.call(state, level, pos)));
    }
}
