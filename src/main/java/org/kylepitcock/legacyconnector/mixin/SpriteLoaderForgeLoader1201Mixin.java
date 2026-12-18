package org.kylepitcock.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.Stitcher;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.atlas.SpriteResourceLoader;
import net.minecraft.resources.ResourceLocation;
import org.kylepitcock.legacyconnector.v1_20_1.ForgeSpriteLoaders1201;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Forge 1.20.1's custom sprite loaders (a texture's {@code .mcmeta} names one): the atlas's sprite resource loader consults them, and the stitched sprites
 * of their contents come from their {@code makeSprite}. See {@link ForgeSpriteLoaders1201}; nothing changes while no legacy mod registered a loader.
 */
@Mixin(SpriteLoader.class)
public abstract class SpriteLoaderForgeLoader1201Mixin {
    @Shadow
    @Final
    private ResourceLocation location;

    @ModifyExpressionValue(method = "loadAndStitch(Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/resources/ResourceLocation;ILjava/util/concurrent/Executor;Ljava/util/Collection;)Ljava/util/concurrent/CompletableFuture;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/atlas/SpriteResourceLoader;create(Ljava/util/Collection;)Lnet/minecraft/client/renderer/texture/atlas/SpriteResourceLoader;"),
            require = 0)
    private SpriteResourceLoader legacyconnector$forgeSpriteLoaders(SpriteResourceLoader original) {
        return ForgeSpriteLoaders1201.wrap(original);
    }

    @Inject(method = "stitch", at = @At("HEAD"), require = 0)
    private void legacyconnector$stitchMip(List<SpriteContents> contents, int mipLevel, Executor executor, CallbackInfoReturnable<SpriteLoader.Preparations> cir) {
        ForgeSpriteLoaders1201.stitching(mipLevel);
    }

    @Inject(method = "getStitchedSprites", at = @At("RETURN"), require = 0)
    private void legacyconnector$forgeMakeSprite(Stitcher<SpriteContents> stitcher, int x, int y, CallbackInfoReturnable<Map<ResourceLocation, TextureAtlasSprite>> cir) {
        ForgeSpriteLoaders1201.makeSprites(this.location, cir.getReturnValue(), x, y);
    }
}
