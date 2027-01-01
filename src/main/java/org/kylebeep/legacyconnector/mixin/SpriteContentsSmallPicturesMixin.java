package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.core.client.SmallPictures;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Client: the smaller pictures an old sprite class made itself replace those the atlas makes of the sprite ({@link SmallPictures}). */
@Mixin(SpriteContents.class)
public abstract class SpriteContentsSmallPicturesMixin {
    @Shadow
    @Final
    private ResourceLocation name;

    @Shadow
    public NativeImage[] byMipLevel;

    @Inject(method = "increaseMipLevel", at = @At("RETURN"), require = 0)
    private void legacyconnector$ownSmallPictures(int mipLevel, CallbackInfo ci) {
        SmallPictures.apply(name, byMipLevel);
    }
}
