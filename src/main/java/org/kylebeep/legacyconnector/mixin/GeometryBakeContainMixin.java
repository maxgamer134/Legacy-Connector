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
import net.neoforged.neoforge.client.model.geometry.BlockGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;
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
            target = "Lnet/neoforged/neoforge/client/model/geometry/IUnbakedGeometry;bake(Lnet/neoforged/neoforge/client/model/geometry/IGeometryBakingContext;Lnet/minecraft/client/resources/model/ModelBaker;Ljava/util/function/Function;Lnet/minecraft/client/renderer/block/dispatch/ModelState;Lnet/minecraft/client/renderer/block/model/ItemOverrides;)Lnet/minecraft/client/resources/model/BakedModel;"))
    private BakedModel legacyconnector$containBake(IUnbakedGeometry<?> geometry, IGeometryBakingContext context, ModelBaker baker,
            Function<Material, TextureAtlasSprite> spriteGetter, ModelState modelState, ItemOverrides overrides, Operation<BakedModel> original) {
        return ContainedGeometry1201.bake(geometry, context, baker, spriteGetter, modelState, overrides);
    }
}
