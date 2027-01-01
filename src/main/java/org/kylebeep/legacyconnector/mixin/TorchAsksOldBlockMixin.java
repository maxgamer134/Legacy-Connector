package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseTorchBlock;
import net.minecraft.world.level.block.Block;
import org.kylebeep.legacyconnector.core.SolidFaces;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A torch stands on a mod's block by the question of the mod's version ({@link SolidFaces.Asker}). */
@Mixin(BaseTorchBlock.class)
public abstract class TorchAsksOldBlockMixin {
    @WrapOperation(method = "canSurvive", at = @At(value = "INVOKE", target = "canSupportCenter(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z"), require = 0)
    private boolean legacyconnector$oldTop(LevelReader level, BlockPos pos, Direction face, Operation<Boolean> original) {
        Boolean old = SolidFaces.old(SolidFaces.Asker.TORCH, (Block) (Object) this, level.getBlockState(pos), level, pos, face);
        return old != null ? old : original.call(level, pos, face);
    }
}
