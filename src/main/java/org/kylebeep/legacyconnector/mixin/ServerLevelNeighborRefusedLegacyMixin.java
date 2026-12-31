package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.kylebeep.legacyconnector.core.NeighborRefusals;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** {@code updateNeighborsAt} posts its event and tells the neighbours whatever the answer; one an old mod cancelled ends it there ({@link NeighborRefusals}). */
@Mixin(ServerLevel.class)
public abstract class ServerLevelNeighborRefusedLegacyMixin {
    @Unique private boolean legacyconnector$refused;

    @ModifyExpressionValue(method = "updateNeighborsAt", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/event/EventHooks;onNeighborNotify(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Ljava/util/EnumSet;Z)Lnet/neoforged/neoforge/event/level/BlockEvent$NeighborNotifyEvent;"))
    private BlockEvent.NeighborNotifyEvent legacyconnector$asked(BlockEvent.NeighborNotifyEvent event) {
        legacyconnector$refused = NeighborRefusals.refused(event);
        return event;
    }

    @Inject(method = "updateNeighborsAt", require = 0, cancellable = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/redstone/NeighborUpdater;updateNeighborsAtExceptFromFacing(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;Lnet/minecraft/core/Direction;)V"))
    private void legacyconnector$staysUntold(BlockPos pos, Block block, CallbackInfo ci) {
        if (!legacyconnector$refused) return;
        legacyconnector$refused = false;
        ci.cancel();
    }
}
