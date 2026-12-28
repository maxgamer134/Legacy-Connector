package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.network.chat.Component;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesR8C1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook site (generic, {@code client.CoremodSitesR8C1122.WORLD_LIST_DRAWN}): 1.12.2 coremods draw over the world selection screen after its
 * own drawing ({@code GuiWorldSelection.drawScreen}, after the super call; 1.21's {@code SelectWorldScreen.render} after {@code Screen.render}).
 * A no-op without such a hook.
 */
@CoremodHook
@Mixin(SelectWorldScreen.class)
public abstract class SelectWorldScreenHook1122r8CMixin extends Screen {
    protected SelectWorldScreenHook1122r8CMixin(Component title) {
        super(title);
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;render(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V",
            shift = At.Shift.AFTER), require = 0)
    private void legacyconnector$coremodR8cWorldListDrawn(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (CoremodSitesR8C1122.WORLD_LIST_DRAWN.listed()) CoremodSitesR8C1122.worldListDrawn(graphics, this.width, this.height);
    }
}
