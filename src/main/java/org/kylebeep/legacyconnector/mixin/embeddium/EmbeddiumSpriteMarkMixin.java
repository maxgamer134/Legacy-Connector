package org.kylebeep.legacyconnector.mixin.embeddium;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.kylebeep.legacyconnector.client.OwnSpriteUploads;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** PACK COMPAT (Embeddium 1.0, mod id "embeddium"; not legacy code): {@code SodiumSpriteMarkMixin} at Embeddium's place for it. */
@Pseudo
@Mixin(targets = "org.embeddedt.embeddium.api.render.texture.SpriteUtil", remap = false)
public abstract class EmbeddiumSpriteMarkMixin {
    /** At the end: a call without a sprite has gone back before. */
    @Inject(method = "markSpriteActive(Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;)V", at = @At("TAIL"), remap = false, require = 0)
    private static void legacyconnector$sendKept(TextureAtlasSprite sprite, CallbackInfo ci) {
        OwnSpriteUploads.marked(sprite.contents());
    }
}
