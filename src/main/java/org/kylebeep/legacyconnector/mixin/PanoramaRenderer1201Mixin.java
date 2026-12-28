package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.renderer.CubeMap;
import net.minecraft.client.renderer.PanoramaRenderer;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MenuBackgrounds1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.Round15ClientCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * The shared title panorama draws the cube map and overlay a 1.19.2/1.20.1 mod put in place of the title screen's ({@link MenuBackgrounds1201}); other
 * panorama renderers, and the title one while no mod changed it, draw as before.
 */
@Mixin(PanoramaRenderer.class)
public abstract class PanoramaRenderer1201Mixin {
    @ModifyExpressionValue(method = "render", at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/PanoramaRenderer;cubeMap:Lnet/minecraft/client/renderer/CubeMap;"))
    private CubeMap legacyconnector$cubeMap(CubeMap own) {
        CubeMap swapped = MenuBackgrounds1201.panorama();
        return swapped != null && (Object) this == Round15ClientCompat.titlePanorama(null) ? swapped : own;
    }

    @ModifyArg(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lnet/minecraft/resources/Identifier;IIIIFFIIII)V"), index = 0)
    private Identifier legacyconnector$overlay(Identifier texture) {
        Identifier swapped = MenuBackgrounds1201.panoramaOverlay();
        return swapped != null && (Object) this == Round15ClientCompat.titlePanorama(null) ? swapped : texture;
    }
}
