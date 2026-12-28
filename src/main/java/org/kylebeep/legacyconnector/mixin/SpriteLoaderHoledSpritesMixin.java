package org.kylebeep.legacyconnector.mixin;

import java.util.List;
import java.util.concurrent.Executor;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.client.EvenSprites;
import org.kylebeep.legacyconnector.client.HoledSprites;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** The block atlas also holds the copies of {@link HoledSprites}; no sprite of an old mod takes the smaller versions from the others ({@link EvenSprites}). */
@Mixin(SpriteLoader.class)
public abstract class SpriteLoaderHoledSpritesMixin {
    @Shadow
    @Final
    private Identifier location;

    @ModifyVariable(method = "stitch", at = @At("HEAD"), argsOnly = true, require = 0)
    private List<SpriteContents> legacyconnector$holedSprites(List<SpriteContents> contents, List<SpriteContents> given, int mipLevel, Executor executor) {
        return EvenSprites.fitting(HoledSprites.withCopies(location, contents), mipLevel);
    }
}
