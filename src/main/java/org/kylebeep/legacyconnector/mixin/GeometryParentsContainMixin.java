package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.function.Function;
import net.minecraft.client.renderer.block.model.BlockModel;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.Identifier;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;
import org.kylebeep.legacyconnector.v1_20_1.ContainedGeometry1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A translated mod's custom geometry that throws while its parent models are resolved (all models at once, no per-model guard in Minecraft) fails only
 * its own model, not the resource reload ({@link ContainedGeometry1201}).
 */
@Mixin(BlockModel.class)
public abstract class GeometryParentsContainMixin {
    @WrapOperation(method = "resolveParents", require = 0, at = @At(value = "INVOKE",
            target = "Llegacyconnector/v1_21_1/net/neoforged/neoforge/client/model/geometry/IUnbakedGeometry;resolveParents(Ljava/util/function/Function;Llegacyconnector/v1_21_1/net/neoforged/neoforge/client/model/geometry/IGeometryBakingContext;)V"))
    private void legacyconnector$containParents(IUnbakedGeometry<?> geometry, Function<Identifier, UnbakedModel> modelGetter,
            IGeometryBakingContext context, Operation<Void> original) {
        ContainedGeometry1201.resolveParents(geometry, modelGetter, context);
    }
}
