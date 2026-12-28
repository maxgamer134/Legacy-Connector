package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_19_2.client.SpriteOwners1192;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Records which sprite holds which contents ({@link SpriteOwners1192}), from the constructor's own argument. */
@Mixin(TextureAtlasSprite.class)
public abstract class TextureAtlasSpriteOwner1192Mixin {
    @Inject(method = "<init>(Lnet/minecraft/resources/Identifier;Lnet/minecraft/client/renderer/texture/SpriteContents;IIII)V", at = @At("RETURN"), require = 0)
    private void legacyconnector$owner1192(Identifier atlas, SpriteContents contents, int originX, int originY, int x, int y, CallbackInfo ci) {
        SpriteOwners1192.made(contents, (TextureAtlasSprite) (Object) this);
    }
}
