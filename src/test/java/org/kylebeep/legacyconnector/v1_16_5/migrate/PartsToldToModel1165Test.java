package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.junit.jupiter.api.Test;

/** Up to 1.16 a part told its model when it was made; a mod's model that collects them there needs that to reset its pose. */
class PartsToldToModel1165Test {
    static class Collecting extends Model {
        final List<ModelPart> parts = new ArrayList<>();

        Collecting() {
            super(net.minecraft.client.renderer.rendertype.RenderTypes::entityCutoutCull);
        }

        public void accept(ModelPart part) {
            parts.add(part);
        }

        @Override
        public void renderToBuffer(PoseStack pose, VertexConsumer buffer, int light, int overlay, int color) {}
    }

    /** A model class below the one that collects. */
    static final class Below extends Collecting {}

    @Test
    void everyPartMadeForTheModelIsHandedToItsOwnAccept() {
        Below model = new Below();
        ModelPart first = Parts1165.create(model);
        ModelPart second = Parts1165.create(model, 4, 8);
        ModelPart subclassed = new ModelPart(new ArrayList<>(), new java.util.LinkedHashMap<>());
        Parts1165.adoptSubclass(subclassed, model);
        assertEquals(List.of(first, second, subclassed), model.parts);
    }
}
