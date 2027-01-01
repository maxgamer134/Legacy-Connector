package org.kylebeep.legacyconnector.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEnds1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook sites (generic, {@code CoremodSitesEdits.PLAYER_WRITE/PLAYER_READ}): 1.7.10 coremods saved a field of their own at the head of the player's
 * {@code writeEntityToNBT} and {@code readEntityFromNBT}, in front of the call of the super class, which the modern methods start with as well.
 * Applied only when a coremod hooks that method ({@code LegacyMixinPlugin.ONLY_WITH_HOOK}).
 */
@CoremodHook
@Mixin(Player.class)
public abstract class PlayerDataHook1710Mixin {
    @Inject(method = "addAdditionalSaveData", at = @At("HEAD"), require = 0)
    private void legacyconnector$coremodWrite(CompoundTag tag, CallbackInfo ci) {
        CoremodSitesEdits.playerData((Player) (Object) this, tag, true);
    }

    @Inject(method = "readAdditionalSaveData", at = @At("HEAD"), require = 0)
    private void legacyconnector$coremodRead(CompoundTag tag, CallbackInfo ci) {
        CoremodSitesEdits.playerData((Player) (Object) this, tag, false);
    }

    /** {@code CoremodSitesEnds1710.PLAYER_WRITTEN/PLAYER_LOADED}: the same methods, last thing. */
    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"), require = 0)
    private void legacyconnector$coremodWritten(CompoundTag tag, CallbackInfo ci) {
        CoremodSitesEnds1710.playerData((Player) (Object) this, tag, true);
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"), require = 0)
    private void legacyconnector$coremodLoaded(CompoundTag tag, CallbackInfo ci) {
        CoremodSitesEnds1710.playerData((Player) (Object) this, tag, false);
    }
}
