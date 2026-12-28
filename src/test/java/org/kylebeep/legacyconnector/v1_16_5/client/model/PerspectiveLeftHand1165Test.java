package org.kylebeep.legacyconnector.v1_16_5.client.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Transformation;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/** Forge 36 mirrored a model's transform for the left hand, as the game does with a plain model's display settings. */
class PerspectiveLeftHand1165Test {
    private static final ItemTransform VIEW = new ItemTransform(new Vector3f(10, 30, -20), new Vector3f(0.25F, 0.5F, 0.75F), new Vector3f(0.5F, 0.5F, 0.5F));

    private static void likeTheGame(BakedModel model) {
        for (boolean left : new boolean[] {false, true}) {
            PoseStack want = new PoseStack(), got = new PoseStack();
            VIEW.apply(left, want);
            model.applyTransform(left ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, got, left);
            assertEquals(true, got.clear(), "balanced");
            Matrix4f a = want.last().pose(), b = got.last().pose();
            assertEquals(true, a.equals(b, 1.0E-4F), (left ? "left" : "right") + " wanted\n" + a + "got\n" + b);
        }
    }

    @Test
    void bothHandsAreDrawnAsTheGameDrawsThem() {
        Transformation t = PerspectiveMapWrapper1165.toTransformation(VIEW);
        var views = ImmutableMap.of(ItemDisplayContext.THIRD_PERSON_LEFT_HAND, t, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, t);
        BakedModel item = new BakedItemModel1165(ImmutableList.of(), null, views, ItemOverrides.EMPTY, false, false);
        likeTheGame(item);
        likeTheGame(new PerspectiveMapWrapper1165(item, views));
    }
}
