package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Up to 1.19.2 the particle atlas named its sprites {@code particle/generic_2}; since 1.19.3 the same sprite is {@code generic_2}. A mod asking by
 * the old name got the missing sprite, which a particle's colour turns black (IC2 Classic's charge pad sparks). Only a lookup that found nothing
 * asks again, so every name 1.21.1 knows keeps its answer.
 */
@Mixin(TextureAtlas.class)
public abstract class TextureAtlasParticleNamesMixin {
    @Inject(method = "getSprite", at = @At("RETURN"), cancellable = true)
    private void lc$oldParticleName(ResourceLocation name, CallbackInfoReturnable<TextureAtlasSprite> cir) {
        if (!name.getPath().startsWith("particle/")) return;
        TextureAtlas self = (TextureAtlas) (Object) this;
        if (!TextureAtlas.LOCATION_PARTICLES.equals(self.location())) return;
        if (!MissingTextureAtlasSprite.getLocation().equals(cir.getReturnValue().contents().name())) return;
        cir.setReturnValue(self.getSprite(name.withPath(name.getPath().substring("particle/".length()))));
    }
}
