package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ChatComponent;
import org.kylebeep.legacyconnector.v1_18_2.client.gui.GuiEvents1182;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Up to Forge 40 a mod could cancel the chat's event and the chat was not drawn; NeoForge's event in the same place only moves it. */
@Mixin(Gui.class)
public abstract class GuiChatCancelledLegacy1182Mixin {
    @WrapOperation(method = "renderChat", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;render(Lnet/minecraft/client/gui/GuiGraphics;IIIZ)V"), require = 0)
    private void legacyconnector$unlessCancelled(ChatComponent chat, GuiGraphics graphics, int tick, int mouseX, int mouseY, boolean focused, Operation<Void> original) {
        if (!GuiEvents1182.chatCancelled()) original.call(chat, graphics, tick, mouseX, mouseY, focused);
    }
}
