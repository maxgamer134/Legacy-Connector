package org.kylepitcock.legacyconnector.mixin;

import net.minecraft.client.renderer.CubeMap;
import net.minecraft.client.renderer.PanoramaRenderer;
import net.minecraft.resources.ResourceLocation;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.MenuBackgrounds1201;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.Round15ClientCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * The shared title panorama draws the cube map and overlay a 1.19.2/1.20.1 mod put in place of the title screen's ({@link MenuBackgrounds1201}); other
 * panorama renderers, and the title one while no mod changed it, draw as before.
 */
@Mixin(PanoramaRenderer.class)
public abstract class PanoramaRenderer1201Mixin {
    @Redirect(method = "render", at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/PanoramaRenderer;cubeMap:Lnet/minecraft/client/renderer/CubeMap;"))
    private CubeMap legacyconnector$cubeMap(PanoramaRenderer self) {
        CubeMap own = ((PanoramaRendererAccessor) self).legacyconnector$getCubeMap();
        CubeMap swapped = MenuBackgrounds1201.panorama();
        return swapped != null && self == Round15ClientCompat.titlePanorama(null) ? swapped : own;
    }

    @ModifyArg(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;blit(Lnet/minecraft/resources/ResourceLocation;IIIIFFIIII)V"), index = 0)
    private ResourceLocation legacyconnector$overlay(ResourceLocation texture) {
        ResourceLocation swapped = MenuBackgrounds1201.panoramaOverlay();
        return swapped != null && (Object) this == Round15ClientCompat.titlePanorama(null) ? swapped : texture;
    }
}
