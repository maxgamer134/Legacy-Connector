package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.InteractionHand;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** An item with a renderer of its own, in the left hand: the mirror image of what 1.7.10 showed in the right one. */
class LeftHandRenderers1710Test {
    private static final Vector3f[] CORNERS = {new Vector3f(0, 0, 0), new Vector3f(1, 0, 0), new Vector3f(0, 1, 0), new Vector3f(0, 0, 1)};

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static void mirrored(PoseStack right, PoseStack left) {
        for (var corner : CORNERS) {
            var want = right.last().pose().transformPosition(new Vector3f(corner)).mul(-1, 1, 1);
            assertEquals(0, want.distance(left.last().pose().transformPosition(new Vector3f(corner))), 1e-4, "corner " + corner);
            var normal = right.last().normal().transform(new Vector3f(corner)).mul(-1, 1, 1);
            assertEquals(0, normal.distance(left.last().normal().transform(new Vector3f(corner))), 1e-4, "normal " + corner);
        }
    }

    /** What the game has done at the item: ItemInHandLayer from the arm bone on, the model's display transform, the model's corner. */
    private static PoseStack thirdPerson(ItemTransform shown, Item item, boolean block, boolean left) {
        PoseStack pose = new PoseStack();
        pose.mulPose(Axis.XP.rotationDegrees(-90F));
        pose.mulPose(Axis.YP.rotationDegrees(180F));
        pose.translate((left ? -1 : 1) / 16F, 0.125F, -0.625F);
        shown.apply(left, pose);
        pose.translate(-0.5F, -0.5F, -0.5F);
        ThirdPersonPose.apply(pose, item, block, left, applied -> shown.apply(left, applied));
        return pose;
    }

    private static final class Tool extends Item {
        @Override
        public boolean isFull3D() {
            return true;
        }
    }

    @Test
    void theThirdPerson() {
        var shown = new ItemTransform(new Vector3f(15, -11, 14), new Vector3f(-0.1F, 0.17F, 0.09F), new Vector3f(0.55F, 0.55F, 0.55F));
        for (Item item : new Item[] {new Item(), new Tool()}) {
            for (boolean block : new boolean[] {false, true}) {
                var right = thirdPerson(shown, item, block, false);
                mirrored(right, thirdPerson(shown, item, block, true));
                // RenderPlayer's steps from the arm on, for the origin
                var at = right.last().pose().transformPosition(new Vector3f());
                boolean flat = !block && !(item instanceof Tool);
                float x = flat ? -0.0625F + 0.25F : -0.0625F, z = 0.0625F - (block ? 0.3125F : flat ? 0.1875F : 0);
                assertEquals(0, at.distance(x, 0.4375F + 0.1875F, z), 1e-4, item.getClass() + " block " + block + " at " + at);
            }
        }
    }

    @Test
    void theFirstPersonTakesTheHandOfItsOwnSide() {
        PoseStack hand = new PoseStack();
        hand.translate(0, 3, 0);
        Object before = FirstPersonPose.begin(hand, 0, 1);
        try {
            takesTheHandOfItsOwnSide(hand);
        } finally {
            FirstPersonPose.end(before); // both hands as they were: other tests ask for them too
        }
    }

    private static void takesTheHandOfItsOwnSide(PoseStack hand) {
        FirstPersonPose.hand(hand, InteractionHand.MAIN_HAND, false, 1, 0, true);
        FirstPersonPose.hand(new PoseStack(), InteractionHand.OFF_HAND, true, 0.5F, 0.25F, true);
        PoseStack right = new PoseStack(), left = new PoseStack(), want = new PoseStack();
        assertTrue(FirstPersonPose.apply(right, false, false));
        assertEquals(0, right.last().pose().transformPosition(new Vector3f()).distance(0.56F, 2.48F, -0.72F), 1e-4, "the off hand leaves the main one alone");
        assertTrue(FirstPersonPose.apply(left, true, true));
        FirstPersonPose.place(want, 0.25F, 0.5F, null, 0, 1, true);
        mirrored(want, left);
        assertEquals(1F, FirstPersonPose.equipProgress(false));
        assertEquals(0.5F, FirstPersonPose.equipProgress(true));

        FirstPersonPose.hand(hand, InteractionHand.OFF_HAND, true, 1, 0, false);
        assertFalse(FirstPersonPose.apply(new PoseStack(), false, true), "a mod draws that hand in its own place");
        assertTrue(FirstPersonPose.apply(new PoseStack(), false, false));
    }

    private static final class Sink implements VertexConsumer {
        @Override public VertexConsumer addVertex(float x, float y, float z) { return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setUv(float u, float v) { return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
    }

    private static void quad() {
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glVertex3f(0, 0, 0);
        GL11.glVertex3f(1, 0, 0);
        GL11.glVertex3f(1, 1, 0);
        GL11.glVertex3f(0, 1, 0);
        GL11.glEnd();
    }

    /** A mirror image is wound the other way round, so a renderer that culls has to keep the other side; the mod still sets and saves its own value. */
    @Test
    void theFrontOfAMirrorImageIsKept() {
        String[] type = new String[1];
        List<String> fronts = new ArrayList<>();
        Runnable draw = () -> {
            type[0] = null;
            quad();
            fronts.add(type[0].replaceAll("(?s).*legacy_cull_1029_(\\d+).*", "$1"));
        };
        RenderContext.beginWorld(new PoseStack(), t -> {
            type[0] = t.toString();
            return new Sink();
        }, 0, OverlayTexture.NO_OVERLAY);
        try {
            RenderContext.setCull(true);
            draw.run();
            RenderContext.mirror(true);
            draw.run();
            RenderContext.pushAttrib(0x2000 /* GL_ENABLE_BIT */);
            RenderContext.popAttrib();
            draw.run();
            RenderContext.mirror(false);
            draw.run();
        } finally {
            RenderContext.setCull(false);
            RenderContext.end();
        }
        assertEquals(List.of("2305", "2304", "2304", "2305"), fronts);
    }
}
