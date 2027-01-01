package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.worldgen.InPlaceStructureGuard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Forge's old pistons asked {@code hasTileEntity(metadata)} and {@code hasTileEntity(state)}: an old block is pushed in a state without a tile entity. Not where
 * one still lies, left by what stood there before: pushing would lose what it holds.
 */
@Mixin(PistonBaseBlock.class)
public abstract class PistonTileOfStateMixin {
    @WrapOperation(method = "isPushable", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;hasBlockEntity()Z"))
    private static boolean legacyconnector$tileOfState(BlockState asked, Operation<Boolean> original, BlockState state, Level level, BlockPos pos) {
        return original.call(asked) && (InPlaceStructureGuard.holdsBlockEntity(asked) || level.getBlockEntity(pos) != null);
    }
}
