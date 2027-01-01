package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.SolidFaces;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A ladder hangs on a mod's block by the question of the mod's version ({@link SolidFaces.Asker}). */
@Mixin(LadderBlock.class)
public abstract class LadderAsksOldBlockMixin {
    @WrapOperation(method = "canAttachTo", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;isFaceSturdy(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z"), require = 0)
    private boolean legacyconnector$oldSide(BlockState holder, BlockGetter level, BlockPos pos, Direction face, Operation<Boolean> original) {
        Boolean old = SolidFaces.old(SolidFaces.Asker.LADDER, (Block) (Object) this, holder, level, pos, face);
        return old != null ? old : original.call(holder, level, pos, face);
    }
}
