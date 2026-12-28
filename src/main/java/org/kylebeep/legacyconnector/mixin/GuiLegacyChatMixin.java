package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * The chat window under a mod's own chat screen: until 1.12.2 the HUD drew it, open and with its whole history, below any chat screen. The modern HUD
 * leaves it to the game's chat screen, which draws it itself, so with a mod's (see {@link ChatComponentLegacyChatMixin}) nobody did.
 */
@Mixin(Gui.class)
public abstract class GuiLegacyChatMixin {
    @Unique
    private static boolean legacyconnector$ownChatOpen() {
        return legacyconnector.v1_12_2.net.minecraft.client.gui.GuiNewChat.mcc$legacyChatOpen()
                || legacyconnector.v1_7_10.net.minecraft.client.gui.GuiNewChat.mcc$legacyChatOpen();
    }

    @ModifyExpressionValue(method = "renderChat", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;isChatFocused()Z"), require = 0)
    private boolean legacyconnector$drawnByTheHud(boolean open) {
        return open && !legacyconnector$ownChatOpen();
    }

    @ModifyArg(method = "renderChat", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;render(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIIZ)V"), index = 4, require = 0)
    private boolean legacyconnector$withItsHistory(boolean open) {
        return open || legacyconnector$ownChatOpen();
    }
}
