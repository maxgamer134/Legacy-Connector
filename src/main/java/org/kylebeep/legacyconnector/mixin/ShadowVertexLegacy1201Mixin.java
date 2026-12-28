package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.util.ARGB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * 1.20.1's {@code EntityRenderDispatcher.shadowVertex(pose, consumer, alpha, x, y, z, u, v)}, put back for mods that draw an entity's shadow themselves
 * through a shadow of it (E row); 1.21.1's takes the packed colour. Applied before mods' mixins (priority).
 */
@Mixin(value = EntityRenderDispatcher.class, priority = 100)
public abstract class ShadowVertexLegacy1201Mixin {
    @Shadow
    private static void shadowVertex(PoseStack.Pose pose, VertexConsumer consumer, int color, float x, float y, float z, float u, float v) {
        throw new AssertionError();
    }

    private static void shadowVertex(PoseStack.Pose pose, VertexConsumer consumer, float alpha, float x, float y, float z, float u, float v) {
        shadowVertex(pose, consumer, ARGB.ARGB32.colorFromFloat(Math.clamp(alpha, 0.0F, 1.0F), 1.0F, 1.0F, 1.0F), x, y, z, u, v);
    }
}
