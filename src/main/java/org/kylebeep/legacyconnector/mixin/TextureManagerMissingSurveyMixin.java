package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.core.client.MissingTextures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Tells the drawing survey about a texture file that is not there ({@link MissingTextures}); the answer stays as it is. */
@Mixin(TextureManager.class)
public abstract class TextureManagerMissingSurveyMixin {
    @ModifyReturnValue(method = "getTexture(Lnet/minecraft/resources/Identifier;)Lnet/minecraft/client/renderer/texture/AbstractTexture;", at = @At("RETURN"),
            require = 0)
    private AbstractTexture legacyconnector$heard(AbstractTexture texture, Identifier name) {
        if (MissingTextures.watching) MissingTextures.texture(name, texture);
        return texture;
    }
}
