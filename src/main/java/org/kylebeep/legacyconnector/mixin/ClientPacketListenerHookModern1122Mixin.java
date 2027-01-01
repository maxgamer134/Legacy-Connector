package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundInitializeBorderPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSetBorderCenterPacket;
import net.minecraft.network.protocol.game.ClientboundSetBorderLerpSizePacket;
import net.minecraft.network.protocol.game.ClientboundSetBorderSizePacket;
import net.minecraft.network.protocol.game.ClientboundSetBorderWarningDelayPacket;
import net.minecraft.network.protocol.game.ClientboundSetBorderWarningDistancePacket;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesModern1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

import legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketWorldBorder.Action;

/**
 * Coremod hook sites (generic, {@code CoremodSitesModern1122.Client}): 1.12.2 coremods watch the play connection's join, close, block change, chunk
 * data, multi block change and world border packets ({@code NetHandlerPlayClient}, 1.21's {@code ClientPacketListener}). The packets they get are
 * 1.12.2 packet objects built from what the 1.21 packet changed; all of them run on the game thread, after the packet was applied. A no-op without such
 * a hook.
 */
@CoremodHook
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerHookModern1122Mixin {
    private static final String ENSURE = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;"
            + "Lnet/minecraft/network/PacketListener;Lnet/minecraft/util/thread/BlockableEventLoop;)V";

    @Inject(method = "handleLogin", at = @At(value = "INVOKE", target = ENSURE, shift = At.Shift.AFTER), require = 0)
    private void legacyconnector$coremodModernJoinStart(ClientboundLoginPacket packet, CallbackInfo ci) {
        if (CoremodSitesModern1122.Client.JOIN_START.listed()) CoremodSitesModern1122.Client.joinStart();
    }

    @Inject(method = "handleLogin", at = @At("TAIL"), require = 0)
    private void legacyconnector$coremodModernJoinEnd(ClientboundLoginPacket packet, CallbackInfo ci) {
        if (CoremodSitesModern1122.Client.JOIN_END.listed()) CoremodSitesModern1122.Client.joinEnd(packet);
    }

    @Inject(method = "close", at = @At("HEAD"), require = 0)
    private void legacyconnector$coremodModernConnectionClosed(CallbackInfo ci) {
        if (CoremodSitesModern1122.Client.CONNECTION_CLOSED.listed()) CoremodSitesModern1122.Client.connectionClosed();
    }

    @Inject(method = "handleBlockUpdate", at = @At("TAIL"), require = 0)
    private void legacyconnector$coremodModernBlockChanged(ClientboundBlockUpdatePacket packet, CallbackInfo ci) {
        if (CoremodSitesModern1122.Client.BLOCK_CHANGED.listed()) CoremodSitesModern1122.Client.blockChanged(packet.getPos());
    }

    @Inject(method = "handleLevelChunkWithLight", at = @At("TAIL"), require = 0)
    private void legacyconnector$coremodModernChunkData(ClientboundLevelChunkWithLightPacket packet, CallbackInfo ci) {
        if (CoremodSitesModern1122.Client.CHUNK_DATA.listed()) CoremodSitesModern1122.Client.chunkData(packet.getX(), packet.getZ());
    }

    @Inject(method = "handleChunkBlocksUpdate", at = @At("TAIL"), require = 0)
    private void legacyconnector$coremodModernMultiBlockChanged(ClientboundSectionBlocksUpdatePacket packet, CallbackInfo ci) {
        if (!CoremodSitesModern1122.Client.MULTI_BLOCK_CHANGED.listed()) return;
        List<BlockPos> changed = new ArrayList<>();
        packet.runUpdates((pos, state) -> changed.add(pos.immutable()));
        CoremodSitesModern1122.Client.multiBlockChanged(changed);
    }

    @Inject(method = "handleInitializeBorder", at = @At("TAIL"), require = 0)
    private void legacyconnector$coremodModernBorderInit(ClientboundInitializeBorderPacket packet, CallbackInfo ci) {
        if (CoremodSitesModern1122.Client.WORLD_BORDER.listed()) CoremodSitesModern1122.Client.worldBorder(Action.INITIALIZE);
    }

    @Inject(method = "handleSetBorderCenter", at = @At("TAIL"), require = 0)
    private void legacyconnector$coremodModernBorderCenter(ClientboundSetBorderCenterPacket packet, CallbackInfo ci) {
        if (CoremodSitesModern1122.Client.WORLD_BORDER.listed()) CoremodSitesModern1122.Client.worldBorder(Action.SET_CENTER);
    }

    @Inject(method = "handleSetBorderLerpSize", at = @At("TAIL"), require = 0)
    private void legacyconnector$coremodModernBorderLerp(ClientboundSetBorderLerpSizePacket packet, CallbackInfo ci) {
        if (CoremodSitesModern1122.Client.WORLD_BORDER.listed()) CoremodSitesModern1122.Client.worldBorder(Action.LERP_SIZE);
    }

    @Inject(method = "handleSetBorderSize", at = @At("TAIL"), require = 0)
    private void legacyconnector$coremodModernBorderSize(ClientboundSetBorderSizePacket packet, CallbackInfo ci) {
        if (CoremodSitesModern1122.Client.WORLD_BORDER.listed()) CoremodSitesModern1122.Client.worldBorder(Action.SET_SIZE);
    }

    @Inject(method = "handleSetBorderWarningDistance", at = @At("TAIL"), require = 0)
    private void legacyconnector$coremodModernBorderWarnBlocks(ClientboundSetBorderWarningDistancePacket packet, CallbackInfo ci) {
        if (CoremodSitesModern1122.Client.WORLD_BORDER.listed()) CoremodSitesModern1122.Client.worldBorder(Action.SET_WARNING_BLOCKS);
    }

    @Inject(method = "handleSetBorderWarningDelay", at = @At("TAIL"), require = 0)
    private void legacyconnector$coremodModernBorderWarnTime(ClientboundSetBorderWarningDelayPacket packet, CallbackInfo ci) {
        if (CoremodSitesModern1122.Client.WORLD_BORDER.listed()) CoremodSitesModern1122.Client.worldBorder(Action.SET_WARNING_TIME);
    }
}
