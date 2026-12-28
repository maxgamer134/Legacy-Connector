package org.kylebeep.legacyconnector.mixin;

import java.util.Map;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_16_5.client.Sprites1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** An atlas cleared on reload closes its sprites' contents; the 1.16 blend images a sprite kept ({@link Sprites1165#interpolationData}) are closed with them. */
@Mixin(TextureAtlas.class)
public abstract class LegacySpriteClose1165Mixin {
    @Shadow
    public Map<Identifier, TextureAtlasSprite> texturesByName;

    @Inject(method = "clearTextureData()V", at = @At("HEAD"), require = 0)
    private void legacyconnector$closeInterpolation(CallbackInfo ci) {
        Sprites1165.closeInterpolationData(texturesByName.values());
    }
}
