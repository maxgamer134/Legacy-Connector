package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import org.kylebeep.legacyconnector.v1_18_2.client.gui.GuiEvents1182;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The chat under the open chat screen was the HUD's up to 1.18.2, with its events ({@link GuiEvents1182#openChat}). */
@Mixin(ChatScreen.class)
public abstract class ChatScreenChatEvents1182Mixin {
    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;render(Lnet/minecraft/client/gui/GuiGraphics;IIIZ)V"), require = 0)
    private void legacyconnector$withItsEvents(ChatComponent chat, GuiGraphics graphics, int ticks, int mouseX, int mouseY, boolean open, Operation<Void> original) {
        GuiEvents1182.openChat(graphics, () -> original.call(chat, graphics, ticks, mouseX, mouseY, open));
    }
}
