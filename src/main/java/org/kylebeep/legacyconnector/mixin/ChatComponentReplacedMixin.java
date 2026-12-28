package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import net.minecraft.network.chat.Style;
import org.kylebeep.legacyconnector.v1_12_2.client.Chat1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A mod's own chat window (a {@code GuiNewChat} subclass in the 1.12.2 HUD) in place of the game's: it is drawn, gets the messages and answers scrolling and
 * clicks, as in 1.12.2 (see {@link Chat1122}). Nothing changes while no mod has put one in.
 */
@Mixin(ChatComponent.class)
public abstract class ChatComponentReplacedMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$draw(GuiGraphicsExtractor graphics, int tick, int mouseX, int mouseY, boolean focused, CallbackInfo ci) {
        if (Chat1122.draw(graphics, tick)) ci.cancel();
    }

    @Inject(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$add(Component message, MessageSignature signature, GuiMessageTag tag, CallbackInfo ci) {
        if (Chat1122.add(message, signature, tag)) ci.cancel();
    }

    @Inject(method = "clearMessages", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$clear(boolean sentToo, CallbackInfo ci) {
        if (Chat1122.clear(sentToo)) ci.cancel();
    }

    @Inject(method = "rescaleChat", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$refresh(CallbackInfo ci) {
        if (Chat1122.refresh()) ci.cancel();
    }

    @Inject(method = "addRecentChat", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$sent(String message, CallbackInfo ci) {
        if (Chat1122.sent(message)) ci.cancel();
    }

    @Inject(method = "scrollChat", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$scroll(int lines, CallbackInfo ci) {
        if (Chat1122.scroll(lines)) ci.cancel();
    }

    @Inject(method = "resetChatScroll", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$resetScroll(CallbackInfo ci) {
        if (Chat1122.resetScroll()) ci.cancel();
    }

    @Inject(method = "getClickedComponentStyleAt", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$clicked(double x, double y, CallbackInfoReturnable<Style> cir) {
        var style = Chat1122.clicked(x, y);
        if (style != null) cir.setReturnValue(style.orElse(null));
    }

    @Inject(method = "getLinesPerPage", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$lines(CallbackInfoReturnable<Integer> cir) {
        Integer lines = Chat1122.lineCount();
        if (lines != null) cir.setReturnValue(lines);
    }

    /** The modern chat's marks beside its lines are not on the screen then. */
    @Inject(method = "getMessageTagAt", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$tag(double x, double y, CallbackInfoReturnable<GuiMessageTag> cir) {
        if (Chat1122.inUse()) cir.setReturnValue(null);
    }
}
