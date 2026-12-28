package org.kylebeep.legacyconnector.mixin;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.neoforged.neoforge.client.model.ExtendedBlockModelDeserializer;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;
import org.kylebeep.legacyconnector.v1_20_1.ContainedGeometry1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A translated mod's model loader that throws fails only that model file, not the resource reload ({@link ContainedGeometry1201}). */
@Mixin(value = ExtendedBlockModelDeserializer.class, remap = false)
public abstract class GeometryLoaderContainMixin {
    @WrapOperation(method = "deserializeGeometry", require = 0, at = @At(value = "INVOKE",
            target = "Llegacyconnector/v1_21_1/net/neoforged/neoforge/client/model/geometry/IGeometryLoader;read(Lcom/google/gson/JsonObject;Lcom/google/gson/JsonDeserializationContext;)Llegacyconnector/v1_21_1/net/neoforged/neoforge/client/model/geometry/IUnbakedGeometry;"))
    private static IUnbakedGeometry<?> legacyconnector$containRead(IGeometryLoader<?> loader, JsonObject json, JsonDeserializationContext context,
            Operation<IUnbakedGeometry<?>> original) {
        return ContainedGeometry1201.read(loader, json, context);
    }
}
