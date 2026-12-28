package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * A particle factory registered for a particle which no description file names has a sprite set without sprites, and the game crashes on the first such
 * particle. Old mods gave those sprites by hooking the description loading, which 1.21.1 does differently. Such a set answers with the small round sprite,
 * which the particle tints like its own.
 */
@Mixin(targets = "net.minecraft.client.particle.ParticleEngine$MutableSpriteSet")
public abstract class ParticleSpriteSetUnboundMixin {
    @Shadow
    private List<TextureAtlasSprite> sprites;

    @Inject(method = {"get(II)Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;",
            "get(Lnet/minecraft/util/RandomSource;)Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;"}, at = @At("HEAD"), cancellable = true)
    private void legacyconnector$unbound(CallbackInfoReturnable<TextureAtlasSprite> cir) {
        if (sprites == null || sprites.isEmpty()) {
            // the particle atlas is the particle engine's own: the model manager's atlas lookup does not know it
            if (Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES) instanceof TextureAtlas atlas) {
                cir.setReturnValue(atlas.getSprite(Identifier.withDefaultNamespace("generic_0")));
            }
        }
    }
}
