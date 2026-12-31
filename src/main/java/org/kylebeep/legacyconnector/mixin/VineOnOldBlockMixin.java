package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.VineBlock;
import org.kylebeep.legacyconnector.core.SolidFaces;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A vine asks for the shape of the block it hangs on, never for a sturdy face: beside a mod's block that held vines in its own version it stays ({@link SolidFaces}). */
@Mixin(VineBlock.class)
public abstract class VineOnOldBlockMixin {
    @Inject(method = "isAcceptableNeighbour(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z",
            at = @At("RETURN"), cancellable = true, require = 0)
    private static void legacyconnector$oldBlock(BlockGetter level, BlockPos beside, Direction face, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && level.getBlockState(beside).getBlock() instanceof SolidFaces old && old.mcc$holdsVine()) cir.setReturnValue(true);
    }
}
