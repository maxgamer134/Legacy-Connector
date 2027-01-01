package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.Block;
import org.kylebeep.legacyconnector.core.SolidFaces;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A pressure plate stands on a mod's block by the question of the mod's version ({@link SolidFaces.Asker}). Today's plate asks two, both get the old answer. */
@Mixin(BasePressurePlateBlock.class)
public abstract class PlateAsksOldBlockMixin {
    @WrapOperation(method = "canSurvive", at = @At(value = "INVOKE", target = "canSupportRigidBlock(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Z"), require = 0)
    private boolean legacyconnector$oldTop(BlockGetter level, BlockPos pos, Operation<Boolean> original) {
        Boolean old = SolidFaces.old(SolidFaces.Asker.PLATE, (Block) (Object) this, level.getBlockState(pos), level, pos, Direction.UP);
        return old != null ? old : original.call(level, pos);
    }

    @WrapOperation(method = "canSurvive", at = @At(value = "INVOKE", target = "canSupportCenter(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z"), require = 0)
    private boolean legacyconnector$oldMiddle(LevelReader level, BlockPos pos, Direction face, Operation<Boolean> original) {
        Boolean old = SolidFaces.old(SolidFaces.Asker.PLATE, (Block) (Object) this, level.getBlockState(pos), level, pos, face);
        return old != null ? old : original.call(level, pos, face);
    }
}
