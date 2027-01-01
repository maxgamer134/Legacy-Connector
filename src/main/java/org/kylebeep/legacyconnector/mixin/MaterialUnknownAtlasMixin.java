package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.Material;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.core.MaterialFiles;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A material on an atlas 1.21.1 does not have. Older versions let a mod add materials from hooks that are gone (1.19.2's
 * {@code gatherFluidTextures}, the model bakery's unreferenced textures), which made the mod's own atlas exist; without them drawing such a material
 * throws, and the renderer is switched off (IC2 Classic's windmill rotor). The material's own texture file is drawn instead, which its 0..1
 * coordinates cover. Vanilla would crash in every case this touches.
 */
@Mixin(Material.class)
public abstract class MaterialUnknownAtlasMixin {
    @Unique
    private static final Set<ResourceLocation> LC$UNKNOWN = ConcurrentHashMap.newKeySet();

    @Shadow @Final private ResourceLocation atlasLocation;
    @Shadow @Final private ResourceLocation texture;

    @Unique
    private boolean lc$unknownAtlas() {
        if (LC$UNKNOWN.contains(atlasLocation)) return true;
        try {
            Minecraft.getInstance().getModelManager().getAtlas(atlasLocation);
            return false;
        } catch (NullPointerException noSuchAtlas) {
            LC$UNKNOWN.add(atlasLocation);
            return true;
        }
    }

    @Unique
    private RenderType lc$fileType(Function<ResourceLocation, RenderType> type) {
        return type.apply(texture.withPath(MaterialFiles.file(texture.getPath())));
    }

    @Inject(method = "sprite", at = @At("HEAD"), cancellable = true)
    private void lc$sprite(CallbackInfoReturnable<TextureAtlasSprite> cir) {
        if (!lc$unknownAtlas()) return;
        cir.setReturnValue(Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(MissingTextureAtlasSprite.getLocation()));
    }

    @Inject(method = "renderType", at = @At("HEAD"), cancellable = true)
    private void lc$renderType(Function<ResourceLocation, RenderType> type, CallbackInfoReturnable<RenderType> cir) {
        if (lc$unknownAtlas()) cir.setReturnValue(lc$fileType(type));
    }

    @Inject(method = "buffer(Lnet/minecraft/client/renderer/MultiBufferSource;Ljava/util/function/Function;)Lcom/mojang/blaze3d/vertex/VertexConsumer;",
            at = @At("HEAD"), cancellable = true)
    private void lc$buffer(MultiBufferSource source, Function<ResourceLocation, RenderType> type, CallbackInfoReturnable<VertexConsumer> cir) {
        if (lc$unknownAtlas()) cir.setReturnValue(source.getBuffer(lc$fileType(type)));
    }

    @Inject(method = "buffer(Lnet/minecraft/client/renderer/MultiBufferSource;Ljava/util/function/Function;Z)Lcom/mojang/blaze3d/vertex/VertexConsumer;",
            at = @At("HEAD"), cancellable = true)
    private void lc$foilBuffer(MultiBufferSource source, Function<ResourceLocation, RenderType> type, boolean glint,
            CallbackInfoReturnable<VertexConsumer> cir) {
        if (lc$unknownAtlas()) cir.setReturnValue(ItemRenderer.getFoilBufferDirect(source, lc$fileType(type), true, glint));
    }
}
