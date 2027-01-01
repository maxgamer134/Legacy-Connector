package org.kylebeep.legacyconnector.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesWhole1122.Saved;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook sites {@code CoremodSitesWhole1122.Saved.SERVER_PLAYER_WRITES/SERVER_PLAYER_READS}: 1.12.2's {@code EntityPlayerMP.writeEntityToNBT} and {@code readEntityFromNBT}.
 * Applied only when a coremod hooks one ({@code LegacyMixinPlugin.ONLY_WITH_HOOK}).
 */
@CoremodHook
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerSaveHook1122Mixin {
    @Inject(method = "addAdditionalSaveData", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodWrite1122(CompoundTag tag, CallbackInfo ci) {
        if (Saved.starts(Saved.SERVER_PLAYER_WRITES, (ServerPlayer) (Object) this, tag)) ci.cancel();
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"), require = 0)
    private void legacyconnector$coremodWrite1122Ends(CompoundTag tag, CallbackInfo ci) {
        Saved.ends(Saved.SERVER_PLAYER_WRITES, (ServerPlayer) (Object) this, tag);
    }

    @Inject(method = "readAdditionalSaveData", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodRead1122(CompoundTag tag, CallbackInfo ci) {
        if (Saved.starts(Saved.SERVER_PLAYER_READS, (ServerPlayer) (Object) this, tag)) ci.cancel();
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"), require = 0)
    private void legacyconnector$coremodRead1122Ends(CompoundTag tag, CallbackInfo ci) {
        Saved.ends(Saved.SERVER_PLAYER_READS, (ServerPlayer) (Object) this, tag);
    }
}
