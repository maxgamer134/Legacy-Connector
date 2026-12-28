package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.gui.components.ChatComponent;
import org.kylebeep.legacyconnector.v1_18_2.migrate.ChatHud1182;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Runs the 1.18.2 constructor's work point in 1.18.2's order: each line, then the whole message (not on a refresh). */
@Mixin(ChatComponent.class)
public abstract class ChatConstructedLegacy1182Mixin {
    @ModifyExpressionValue(method = "addMessageToDisplayQueue", at = @At(value = "NEW", target = "net/minecraft/client/multiplayer/chat/GuiMessage$Line"))
    private GuiMessage.Line legacyconnector$line(GuiMessage.Line line) {
        if (ChatHud1182.constructorHooked()) ChatHud1182.constructedLine(line);
        return line;
    }

    @Inject(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;addMessageToQueue(Lnet/minecraft/client/multiplayer/chat/GuiMessage;)V"))
    private void legacyconnector$message(CallbackInfo ci, @Local GuiMessage message) {
        if (ChatHud1182.constructorHooked()) ChatHud1182.constructedMessage(message);
    }
}
