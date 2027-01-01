package org.kylebeep.legacyconnector.mixin;

import net.minecraft.network.Connection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.players.PlayerList;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesJoin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Coremod hook places of a player's joining ({@link CoremodSitesJoin}): the start, right before the held slot is sent, the end. No-ops without such hooks. */
@CoremodHook
@Mixin(PlayerList.class)
public abstract class PlayerJoinHookMixin {
    @Inject(method = "placeNewPlayer", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodPlayerComes(Connection connection, ServerPlayer player, CommonListenerCookie cookie, CallbackInfo ci) {
        if (CoremodSitesJoin.comes(connection, player)) ci.cancel();
    }

    @Inject(method = "placeNewPlayer", at = @At(value = "NEW", target = "(I)Lnet/minecraft/network/protocol/game/ClientboundSetCarriedItemPacket;"), cancellable = true, require = 0)
    private void legacyconnector$coremodBeforeHeldSlot(Connection connection, ServerPlayer player, CommonListenerCookie cookie, CallbackInfo ci) {
        if (CoremodSitesJoin.beforeHeld(connection, player)) ci.cancel();
    }

    @Inject(method = "placeNewPlayer", at = @At("TAIL"), require = 0)
    private void legacyconnector$coremodPlayerCame(Connection connection, ServerPlayer player, CommonListenerCookie cookie, CallbackInfo ci) {
        CoremodSitesJoin.came(connection, player);
    }
}
