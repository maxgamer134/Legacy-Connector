package org.kylebeep.legacyconnector.mixin;

import java.util.List;
import java.util.function.Function;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverride;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.SpriteId;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelBaker;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import org.kylebeep.legacyconnector.v1_16_5.client.RemovedFields1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 1.16's {@code ItemOverrides.overrides} held the model file's overrides, which 1.21.1 drops once baked: remembered for mods that read them ({@link RemovedFields1165#overrides}). */
@Mixin(ItemOverrides.class)
public abstract class ItemOverridesSourceMixin {
    @Inject(method = "<init>(Llegacyconnector/v1_21_1/net/minecraft/client/resources/model/ModelBaker;Llegacyconnector/v1_21_1/net/minecraft/client/resources/model/UnbakedModel;Ljava/util/List;Ljava/util/function/Function;)V",
            at = @At("RETURN"), require = 0)
    private void legacyconnector$source(ModelBaker baker, UnbakedModel model, List<ItemOverride> overrides, Function<SpriteId, TextureAtlasSprite> sprites, CallbackInfo ci) {
        RemovedFields1165.baked((ItemOverrides) (Object) this, overrides);
    }
}
