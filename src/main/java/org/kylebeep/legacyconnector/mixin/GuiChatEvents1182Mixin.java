package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ChatComponent;
import org.kylebeep.legacyconnector.v1_18_2.client.gui.GuiEvents1182;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The chat's HUD event of 1.14.4 to 1.18.2 could be cancelled and was followed by a post event ({@link GuiEvents1182#hudChat}). */
@Mixin(Gui.class)
public abstract class GuiChatEvents1182Mixin {
    @WrapOperation(method = "renderChat", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;render(Lnet/minecraft/client/gui/GuiGraphics;IIIZ)V"), require = 0)
    private void legacyconnector$withItsEvents(ChatComponent chat, GuiGraphics graphics, int ticks, int mouseX, int mouseY, boolean open, Operation<Void> original) {
        GuiEvents1182.hudChat(graphics, () -> original.call(chat, graphics, ticks, mouseX, mouseY, open));
    }
}
