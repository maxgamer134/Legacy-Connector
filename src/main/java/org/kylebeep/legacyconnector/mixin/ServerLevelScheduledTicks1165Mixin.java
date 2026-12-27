package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import org.kylebeep.legacyconnector.v1_16_5.migrate.TickingChunks1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Scheduled block and fluid ticks ask 1.16.5's {@code isTickingChunk} (see {@link TickingChunks1165}): its tick list put a tick it refused back for the
 * next game tick. Block events ask it as well.
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelScheduledTicks1165Mixin {
    @WrapOperation(method = "runBlockEvents", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;shouldTickBlocksAt(Lnet/minecraft/core/BlockPos;)Z"),
            require = 0)
    private boolean legacyconnector$heldEvent(ServerLevel level, BlockPos pos, Operation<Boolean> original) {
        return original.call(level, pos) && TickingChunks1165.ticks(level, pos);
    }

    @Inject(method = "tickBlock", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$heldBlock(BlockPos pos, Block block, CallbackInfo ci) {
        ServerLevel level = (ServerLevel) (Object) this;
        if (TickingChunks1165.ticks(level, pos)) return;
        level.scheduleTick(pos, block, 1);
        ci.cancel();
    }

    @Inject(method = "tickFluid", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$heldFluid(BlockPos pos, Fluid fluid, CallbackInfo ci) {
        ServerLevel level = (ServerLevel) (Object) this;
        if (TickingChunks1165.ticks(level, pos)) return;
        level.scheduleTick(pos, fluid, 1);
        ci.cancel();
    }
}
