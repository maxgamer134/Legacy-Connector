package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.CreativeModeTab;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesClientGui;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook site of 1.7.10's creative inventory background (generic, {@link CoremodSitesClientGui#CREATIVE_BACKGROUND}): the background blit of
 * {@code renderBg}; a hook that ran stands in for it. No-op without such hooks.
 */
@CoremodHook
@Mixin(CreativeModeInventoryScreen.class)
public abstract class ClientGuiCreativeHookMixin {
    @Shadow
    private static CreativeModeTab selectedTab;
    @Shadow
    private EditBox searchBox;
    @Shadow
    @Final
    private List<net.neoforged.neoforge.client.gui.CreativeTabsScreenPage> pages;
    @Shadow
    private net.neoforged.neoforge.client.gui.CreativeTabsScreenPage currentPage;

    @WrapOperation(method = "renderBg(Lnet/minecraft/client/gui/GuiGraphicsExtractor;FII)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lnet/minecraft/resources/Identifier;IIIIII)V"), require = 0)
    private void legacyconnector$coremodCreativeBackground(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, int u, int v, int w, int h,
            Operation<Void> original) {
        if (CoremodSitesClientGui.CREATIVE_BACKGROUND.listed()) {
            int page = pages == null || currentPage == null ? 0 : Math.max(0, pages.indexOf(currentPage));
            if (CoremodSitesClientGui.creativeBackground((CreativeModeInventoryScreen) (Object) this, graphics, selectedTab, texture, x, y, u, v, w, h,
                    searchBox, page)) return;
        }
        original.call(graphics, texture, x, y, u, v, w, h);
    }
}
