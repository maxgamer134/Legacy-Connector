package org.kylebeep.legacyconnector.v1_16_5.client;

import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.ListModel;
import net.minecraft.client.model.geom.ModelPart;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ClientCalls1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Parts1165;

/**
 * Members of 1.16's {@code SegmentedModel} (host {@code ListModel}) on a value a 1.16 mod typed as one. Many vanilla models that were segmented in 1.16
 * (tropical fish, squid, ghast, slime, pufferfish...) are hierarchical since 1.17, so a {@code (SegmentedModel) renderer.getModel()} cast would fail
 * (JourneyMap's mob icons). {@code forward/1.16.5/mc-widened.tsv} widens the value type to {@code EntityModel}; a member only {@code ListModel} has comes
 * here with any receiver.
 */
public final class ListModelCalls1165 {
    private ListModelCalls1165() {}

    /** {@code parts()}: the model's own list, or for a model 1.17 made hierarchical the parts directly under its root (what 1.16 listed). */
    public static Iterable<ModelPart> parts(Object model) {
        if (model instanceof ListModel<?> list) return list.parts();
        if (model instanceof HierarchicalModel<?> tree) return ClientCalls1165.hierarchicalParts(tree);
        throw new ClassCastException(model.getClass().getName() + " is no segmented model");
    }

    /** {@code accept(part)}: 1.16's {@code Model} was a consumer of its parts. */
    public static void accept(Object model, ModelPart part) {
        Parts1165.accept(model, part);
    }

    /** {@code model.renderToBuffer(pose, buffer, light, overlay, red, green, blue, alpha)}: 1.21.1 takes one packed colour. */
    public static void renderToBuffer(Object model, com.mojang.blaze3d.vertex.PoseStack pose, com.mojang.blaze3d.vertex.VertexConsumer buffer, int light, int overlay,
            float red, float green, float blue, float alpha) {
        ((net.minecraft.client.model.Model) model).renderToBuffer(pose, buffer, light, overlay,
                net.minecraft.util.ARGB.ARGB32.colorFromFloat(alpha, red, green, blue));
    }
}
