package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.kylebeep.legacyconnector.core.client.LegacyTitleSheet;
import org.kylebeep.legacyconnector.core.client.LegacyWindowSheets;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** A window's sheet gets the parts back that became sprites, for windows of 1.13.2 to 1.20.1 mods (see {@link LegacyWindowSheets}), and an old sheet of the logo is laid out anew. */
@Mixin(SimpleTexture.class)
public abstract class SimpleTextureWindowSheetMixin {
    @Shadow
    @Final
    protected ResourceLocation location;

    @ModifyExpressionValue(method = "load", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/texture/SimpleTexture$TextureImage;getImage()Lcom/mojang/blaze3d/platform/NativeImage;"))
    private NativeImage legacyconnector$windowSheet(NativeImage image, @Local(argsOnly = true) ResourceManager resources) {
        LegacyWindowSheets.loaded(location, image, resources);
        return LegacyTitleSheet.loaded(location, image);
    }
}
