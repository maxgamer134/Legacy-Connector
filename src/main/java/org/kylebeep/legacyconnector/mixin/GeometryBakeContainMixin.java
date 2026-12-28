package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.function.Function;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.sprite.SpriteId;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import net.neoforged.neoforge.client.model.geometry.BlockGeometryBakingContext;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;
import org.kylebeep.legacyconnector.v1_20_1.ContainedGeometry1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A translated mod's custom geometry whose baking throws a linkage error (which Minecraft's per-model guard does not catch) fails only its own model, not
 * the resource reload ({@link ContainedGeometry1201}).
 */
@Mixin(value = BlockGeometryBakingContext.class, remap = false)
public abstract class GeometryBakeContainMixin {
    @WrapOperation(method = "bake", require = 0, at = @At(value = "INVOKE",
            target = "Llegacyconnector/v1_21_1/net/neoforged/neoforge/client/model/geometry/IUnbakedGeometry;bake(Llegacyconnector/v1_21_1/net/neoforged/neoforge/client/model/geometry/IGeometryBakingContext;Llegacyconnector/v1_21_1/net/minecraft/client/resources/model/ModelBaker;Ljava/util/function/Function;Lnet/minecraft/client/renderer/block/dispatch/ModelState;Llegacyconnector/v1_21_1/net/minecraft/client/renderer/block/model/ItemOverrides;)Llegacyconnector/v1_21_1/net/minecraft/client/resources/model/BakedModel;"))
    private BakedModel legacyconnector$containBake(IUnbakedGeometry<?> geometry, IGeometryBakingContext context, ModelBaker baker,
            Function<SpriteId, TextureAtlasSprite> spriteGetter, ModelState modelState, ItemOverrides overrides, Operation<BakedModel> original) {
        return ContainedGeometry1201.bake(geometry, context, baker, spriteGetter, modelState, overrides);
    }
}
