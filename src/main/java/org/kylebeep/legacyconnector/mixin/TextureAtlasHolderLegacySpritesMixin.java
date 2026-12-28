package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.resources.TextureAtlasHolder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.resources.ResourceManager;
import org.kylebeep.legacyconnector.core.client.LegacyAtlasSprites;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A 1.19.2 holder's own sprite list ({@code getResourcesToLoad()}) is stitched into its atlas ({@link LegacyAtlasSprites}). */
@Mixin(TextureAtlasHolder.class)
public abstract class TextureAtlasHolderLegacySpritesMixin {
    @WrapOperation(method = "reload", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/texture/SpriteLoader;loadAndStitch(Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/resources/Identifier;ILjava/util/concurrent/Executor;Ljava/util/Collection;)Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<SpriteLoader.Preparations> legacyconnector$legacySprites(SpriteLoader loader, ResourceManager rm, Identifier info, int mip,
            Executor executor, Collection<MetadataSectionSerializer<?>> sections, Operation<CompletableFuture<SpriteLoader.Preparations>> original) {
        List<Identifier> listed = LegacyAtlasSprites.legacyIds(this, TextureAtlasHolder.class);
        if (listed.isEmpty()) return original.call(loader, rm, info, mip, executor, sections);
        return LegacyAtlasSprites.loadAndStitch(loader, rm, info, mip, executor, sections, listed);
    }
}
