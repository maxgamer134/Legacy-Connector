package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/** Forge 1.18.2's handleCameraTransforms: the model's pushes land on a fresh stack, only the transform reaches the real one. */
class LegacyPerspectiveTest {
    @Test
    void aPushingPerspectiveLeavesTheRealStackBalancedWithTheTransformApplied() {
        PoseStack pose = new PoseStack();
        PoseStack.Pose top = pose.last();
        LegacyPerspective.apply(pose, false, fresh -> {
            fresh.pushPose();          // Transformation.push, never popped
            fresh.translate(1, 2, 3);
            return null;
        });
        assertSame(top, pose.last(), "no entry left on the real stack");
        Vector3f t = pose.last().pose().getTranslation(new Vector3f());
        assertEquals(1, t.x, 1e-6);
        assertEquals(2, t.y, 1e-6);
        assertEquals(3, t.z, 1e-6);
    }

    @Test
    void theLeftHandIsFlipped() {
        PoseStack pose = new PoseStack();
        LegacyPerspective.apply(pose, true, fresh -> {
            fresh.pushPose();
            fresh.translate(1, 0, 0);
            return null;
        });
        assertEquals(-1, pose.last().pose().getTranslation(new Vector3f()).x, 1e-6);
    }

    /** A legacy model as the layer leaves it: the Forge 36 method beside the 1.21.1 one (here the 1.21.1 call pushes, as the bridged method does). */
    static class LegacyModel implements BakedModel {
        @Override
        public java.util.List<net.minecraft.client.resources.model.geometry.BakedQuad> getQuads(net.minecraft.world.level.block.state.BlockState state,
                net.minecraft.core.Direction side, net.minecraft.util.RandomSource random) {
            return java.util.List.of();
        }

        @Override
        public boolean useAmbientOcclusion() {
            return false;
        }

        @Override
        public boolean isGui3d() {
            return false;
        }

        @Override
        public boolean usesBlockLight() {
            return false;
        }

        @Override
        public boolean isCustomRenderer() {
            return false;
        }

        @Override
        public net.minecraft.client.renderer.texture.TextureAtlasSprite getParticleIcon() {
            return null;
        }

        @Override
        public legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverrides getOverrides() {
            return null;
        }

        public BakedModel handlePerspective(ItemDisplayContext context, PoseStack pose) {
            pose.pushPose();
            pose.translate(1, 2, 3);
            return this;
        }
    }

    /** A Forge 40 model whose own handlePerspective calls ForgeHooksClient.handlePerspective(this, ...) (Silent Gear's tools). */
    static class SelfTransformingModel extends LegacyModel {
        final net.minecraft.client.resources.model.cuboid.ItemTransforms transforms;

        SelfTransformingModel(net.minecraft.client.resources.model.cuboid.ItemTransforms transforms) {
            this.transforms = transforms;
        }

        @Override
        public net.minecraft.client.resources.model.cuboid.ItemTransforms getTransforms() {
            return transforms;
        }

        @Override
        public BakedModel handlePerspective(ItemDisplayContext context, PoseStack pose) {
            return org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165.handlePerspective(this, context, pose);
        }

        @Override
        public BakedModel applyTransform(ItemDisplayContext context, PoseStack pose, boolean leftHand) {
            return handlePerspective(context, pose); // the layer's bridge
        }
    }

    @Test
    void forgesHandlePerspectiveAppliesTheModelsTransformWithoutAskingItAgain() {
        var gui = new net.minecraft.client.resources.model.cuboid.ItemTransform(new Vector3f(), new Vector3f(0.25F, 0.5F, 0.75F), new Vector3f(1, 1, 1));
        var none = net.minecraft.client.resources.model.cuboid.ItemTransform.NO_TRANSFORM;
        var transforms = new net.minecraft.client.resources.model.cuboid.ItemTransforms(none, none, none, none, none, gui, none, none, com.google.common.collect.ImmutableMap.of());
        SelfTransformingModel model = new SelfTransformingModel(transforms);
        PoseStack pose = new PoseStack();
        assertEquals(model, model.applyTransform(ItemDisplayContext.GUI, pose, false), "returns, the model itself");
        assertEquals(new Vector3f(0.25F, 0.5F, 0.75F), pose.last().pose().getTranslation(new Vector3f()));
    }

    /** Forge's own helper transforms the stack it is given without a push (models that call it for themselves): that reaches the caller too. */
    @Test
    void aTransformAppliedInPlaceReachesTheRealStack() {
        PoseStack pose = new PoseStack();
        LegacyPerspective.apply(pose, false, fresh -> {
            fresh.translate(1, 2, 3);
            return null;
        });
        assertEquals(new Vector3f(1, 2, 3), pose.last().pose().getTranslation(new Vector3f()));
    }

    @Test
    void everyLegacyPerspectiveLeavesTheCallersStackBalanced() {
        LegacyModel model = new LegacyModel();
        for (ItemDisplayContext context : ItemDisplayContext.values()) {
            PoseStack pose = new PoseStack();
            pose.pushPose();
            // a model pushing several poses (a wrapper around a wrapper), or none
            LegacyPerspective.apply(pose, false, stack -> {
                model.handlePerspective(context, stack);
                if (context.ordinal() % 2 == 0) model.handlePerspective(context, stack);
                return model;
            });
            pose.popPose();
            assertTrue(pose.clear(), "balanced for " + context);
            LegacyPerspective.apply(pose, false, stack -> model);
            assertTrue(pose.clear(), "nothing pushed, nothing folded for " + context);
        }
    }
}
