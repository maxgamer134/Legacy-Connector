package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.function.Function;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import net.neoforged.neoforge.client.model.geometry.UnbakedGeometryHelper;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;
import org.kylebeep.legacyconnector.v1_20_1.ContainedGeometry1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * {@link GeometryBakeContainMixin} for the other call of a custom geometry's {@code bake}: {@code BlockModel.bake} reaches the geometry through
 * {@code UnbakedGeometryHelper.bake}, not through the baking context (ATM8 client run 15: a mod geometry's linkage error there still failed the reload).
 */
@Mixin(value = UnbakedGeometryHelper.class, remap = false)
public abstract class GeometryHelperBakeContainMixin {
    @WrapOperation(method = "bake", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/client/model/geometry/IUnbakedGeometry;bake(Lnet/neoforged/neoforge/client/model/geometry/IGeometryBakingContext;Lnet/minecraft/client/resources/model/ModelBaker;Ljava/util/function/Function;Lnet/minecraft/client/renderer/block/dispatch/ModelState;Lnet/minecraft/client/renderer/block/model/ItemOverrides;)Lnet/minecraft/client/resources/model/BakedModel;"))
    private static BakedModel legacyconnector$containHelperBake(IUnbakedGeometry<?> geometry, IGeometryBakingContext context, ModelBaker baker,
            Function<Material, TextureAtlasSprite> spriteGetter, ModelState modelState, ItemOverrides overrides, Operation<BakedModel> original) {
        return ContainedGeometry1201.bake(geometry, context, baker, spriteGetter, modelState, overrides);
    }
}
