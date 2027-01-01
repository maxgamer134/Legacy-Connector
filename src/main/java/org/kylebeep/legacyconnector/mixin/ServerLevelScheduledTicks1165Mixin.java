package org.kylebeep.legacyconnector.mixin;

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
 * next game tick.
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelScheduledTicks1165Mixin {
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
