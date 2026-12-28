package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.function.Function;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.sprite.SpriteId;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import org.kylebeep.legacyconnector.v1_20_1.client.FaceNormals1201;
import org.spongepowered.asm.mixin.Mixin;

/** Tells {@link FaceBakeryNormals1201Mixin} whose model is baked ({@link FaceNormals1201}). */
@Mixin(BlockModel.class)
public abstract class BlockModelNormals1201Mixin {
    @WrapMethod(method = "bake(Llegacyconnector/v1_21_1/net/minecraft/client/resources/model/ModelBaker;Lnet/minecraft/client/renderer/block/model/BlockModel;Ljava/util/function/Function;Lnet/minecraft/client/renderer/block/dispatch/ModelState;Z)Llegacyconnector/v1_21_1/net/minecraft/client/resources/model/BakedModel;")
    private BakedModel legacyconnector$normalsOf1201(ModelBaker baker, BlockModel model, Function<SpriteId, TextureAtlasSprite> sprites, ModelState state, boolean guiLight3d,
            Operation<BakedModel> original) {
        Boolean outer = FaceNormals1201.begin(((BlockModel) (Object) this).name);
        try {
            return original.call(baker, model, sprites, state, guiLight3d);
        } finally {
            FaceNormals1201.end(outer);
        }
    }
}
