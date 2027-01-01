package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.gui.screens.inventory.LoomScreen;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSites1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook site (generic, {@code CoremodSites1122.BANNER_LAYERS}): the loom's screen counts the layers itself and shows no pattern to choose for a
 * banner with six, so the limit a coremod raised in the menu ({@code LoomLayersHookMixin}) has to be the screen's too. Applied only with such a hook.
 */
@CoremodHook
@Mixin(LoomScreen.class)
public abstract class LoomScreenLayersHookMixin {
    @ModifyExpressionValue(method = "containerChanged", at = @At(value = "INVOKE", target = "Ljava/util/List;size()I"), require = 0)
    private int legacyconnector$coremodBannerLayers(int layers) {
        return CoremodSites1122.bannerLayers(layers);
    }
}
