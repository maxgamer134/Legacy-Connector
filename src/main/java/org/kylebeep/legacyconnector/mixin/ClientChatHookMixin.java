package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook sites of the chat window (generic, {@link CoremodSitesClient#CHAT_ADDED_START}, {@link CoremodSitesClient#CHAT_ADDED_END}): first and last
 * thing of 1.7.10's {@code GuiNewChat.printChatMessageWithOptionalDeletion}, every message shown in chat. No-ops without such hooks.
 */
@CoremodHook
@Mixin(ChatComponent.class)
public abstract class ClientChatHookMixin {
    private static final String ADD = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V";

    @Inject(method = ADD, at = @At("HEAD"), require = 0)
    private void legacyconnector$coremodChatStart(Component message, MessageSignature signature, GuiMessageTag tag, CallbackInfo ci) {
        if (CoremodSitesClient.CHAT_ADDED_START.listed()) CoremodSitesClient.chat(CoremodSitesClient.CHAT_ADDED_START, message);
    }

    @Inject(method = ADD, at = @At("TAIL"), require = 0)
    private void legacyconnector$coremodChatEnd(Component message, MessageSignature signature, GuiMessageTag tag, CallbackInfo ci) {
        if (CoremodSitesClient.CHAT_ADDED_END.listed()) CoremodSitesClient.chat(CoremodSitesClient.CHAT_ADDED_END, message);
    }
}
