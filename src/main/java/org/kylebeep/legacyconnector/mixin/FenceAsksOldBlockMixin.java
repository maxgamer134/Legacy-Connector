package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.SolidFaces;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A fence joins a mod's block by the question the fence of the mod's version asked ({@link SolidFaces.Asker}), yes or no.
 * The answer is kept from the question about the face to the one about the connection, which follows it at once. Applied before the other mixins at these
 * calls, so what a core mod adds there still counts.
 */
@Mixin(value = FenceBlock.class, priority = 900)
public abstract class FenceAsksOldBlockMixin {
    @WrapOperation(method = {"getStateForPlacement", "updateShape"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;isFaceSturdy(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z"), require = 0)
    private boolean legacyconnector$askOldBlock(BlockState beside, BlockGetter level, BlockPos pos, Direction face, Operation<Boolean> original,
            @Share("oldAnswer") LocalRef<Boolean> oldAnswer) {
        oldAnswer.set(SolidFaces.old(SolidFaces.Asker.FENCE, (Block) (Object) this, beside, level, pos, face));
        return original.call(beside, level, pos, face);
    }

    @WrapOperation(method = {"getStateForPlacement", "updateShape"}, at = @At(value = "INVOKE",
            target = "connectsTo(Lnet/minecraft/world/level/block/state/BlockState;ZLnet/minecraft/core/Direction;)Z"), require = 0)
    private boolean legacyconnector$oldAnswer(FenceBlock self, BlockState beside, boolean sturdy, Direction face, Operation<Boolean> original,
            @Share("oldAnswer") LocalRef<Boolean> oldAnswer) {
        boolean joins = original.call(self, beside, sturdy, face);
        Boolean old = oldAnswer.get();
        return old != null ? old : joins;
    }
}
