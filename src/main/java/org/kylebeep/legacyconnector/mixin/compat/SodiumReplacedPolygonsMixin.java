package org.kylebeep.legacyconnector.mixin.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.kylebeep.legacyconnector.mixinplugin.OnlyWithMod;
import org.kylebeep.legacyconnector.v1_16_5.client.ReplacedPolygons;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * PACK COMPAT (Sodium 0.6-0.8, mod id "sodium"; not legacy code): Sodium draws a model cube from the arguments of its constructor and never looks at
 * {@code polygons}. A cube whose polygons a mod replaced after building it is drawn here as the game draws it, before Sodium's hook in the same method;
 * every other cube stays Sodium's.
 */
@OnlyWithMod("sodium")
@Mixin(ModelPart.Cube.class)
public abstract class SodiumReplacedPolygonsMixin {
    @Shadow @Final private ModelPart.Polygon[] polygons;
    @Unique private ModelPart.Polygon[] legacyconnector$made;

    @Inject(method = "<init>", at = @At("RETURN"), require = 0)
    private void legacyconnector$made(CallbackInfo ci) {
        legacyconnector$made = polygons.clone();
    }

    @Inject(method = "compile", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$drawReplaced(PoseStack.Pose pose, VertexConsumer buffer, int light, int overlay, int color, CallbackInfo ci) {
        if (!ReplacedPolygons.replaced(legacyconnector$made, polygons)) return;
        ci.cancel();
        Matrix4f matrix = pose.pose();
        Vector3f v = new Vector3f();
        for (ModelPart.Polygon polygon : polygons) {
            if (polygon == null) continue;
            Vector3f normal = pose.transformNormal(polygon.normal, v);
            float nx = normal.x(), ny = normal.y(), nz = normal.z();
            for (ModelPart.Vertex vertex : polygon.vertices) {
                Vector3f at = matrix.transformPosition(vertex.pos.x() / 16.0F, vertex.pos.y() / 16.0F, vertex.pos.z() / 16.0F, v);
                buffer.addVertex(at.x(), at.y(), at.z(), color, vertex.u, vertex.v, overlay, light, nx, ny, nz);
            }
        }
    }
}
