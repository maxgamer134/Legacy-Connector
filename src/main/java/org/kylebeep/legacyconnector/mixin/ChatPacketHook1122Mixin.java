package org.kylebeep.legacyconnector.mixin;

import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import net.minecraft.network.protocol.game.ServerboundChatCommandSignedPacket;
import net.minecraft.network.protocol.game.ServerboundChatPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodAsked1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook site (generic, {@code CoremodAsked1122.CHAT}): 1.12.2 coremods look at every chat packet the server handles, which had commands too. A no-op
 * without such a hook.
 */
@CoremodHook
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ChatPacketHook1122Mixin {
    @Shadow
    public ServerPlayer player;

    @Inject(method = "handleChat", at = @At("HEAD"), require = 0)
    private void legacyconnector$coremodChatStart(ServerboundChatPacket packet, CallbackInfo ci) {
        if (CoremodAsked1122.CHAT.listed()) CoremodAsked1122.chat(player, packet.message(), false);
    }

    @Inject(method = "handleChat", at = @At("RETURN"), require = 0)
    private void legacyconnector$coremodChatEnd(ServerboundChatPacket packet, CallbackInfo ci) {
        if (CoremodAsked1122.CHAT.listed()) CoremodAsked1122.chat(player, packet.message(), true);
    }

    @Inject(method = "handleChatCommand", at = @At("HEAD"), require = 0)
    private void legacyconnector$coremodCommandStart(ServerboundChatCommandPacket packet, CallbackInfo ci) {
        if (CoremodAsked1122.CHAT.listed()) CoremodAsked1122.chat(player, "/" + packet.command(), false);
    }

    @Inject(method = "handleChatCommand", at = @At("RETURN"), require = 0)
    private void legacyconnector$coremodCommandEnd(ServerboundChatCommandPacket packet, CallbackInfo ci) {
        if (CoremodAsked1122.CHAT.listed()) CoremodAsked1122.chat(player, "/" + packet.command(), true);
    }

    @Inject(method = "handleSignedChatCommand", at = @At("HEAD"), require = 0)
    private void legacyconnector$coremodSignedCommandStart(ServerboundChatCommandSignedPacket packet, CallbackInfo ci) {
        if (CoremodAsked1122.CHAT.listed()) CoremodAsked1122.chat(player, "/" + packet.command(), false);
    }

    @Inject(method = "handleSignedChatCommand", at = @At("RETURN"), require = 0)
    private void legacyconnector$coremodSignedCommandEnd(ServerboundChatCommandSignedPacket packet, CallbackInfo ci) {
        if (CoremodAsked1122.CHAT.listed()) CoremodAsked1122.chat(player, "/" + packet.command(), true);
    }
}
