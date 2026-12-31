package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 1.7.10's block pose, carried over onto the game's arm (first person) and arm bone (third person). */
class SwordBlock1710Test {
    @BeforeAll
    static void game() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @Test
    void theRaisedSwordMovesAsIn1710() {
        // renderItemInFirstPerson: arm, rotate 45, scale 0.4, then for a block the four steps; what follows them is the same either way
        PoseStack arm = new PoseStack();
        arm.translate(0.56F, -0.52F, -0.72F);
        PoseStack rest = new PoseStack();
        rest.translate(0.56F, -0.52F, -0.72F);
        rest.mulPose(Axis.YP.rotationDegrees(45.0F));
        rest.scale(0.4F, 0.4F, 0.4F);
        for (float swing : new float[] {0.0F, 0.15F, 0.5F}) {
            PoseStack block = new PoseStack();
            block.translate(0.56F, -0.52F, -0.72F);
            block.mulPose(Axis.YP.rotationDegrees(45.0F));
            // in use or not: the turns of the swing, before the scale
            double f13 = Math.sin(swing * swing * Math.PI), f14 = Math.sin(Math.sqrt(swing) * Math.PI);
            block.mulPose(Axis.YP.rotationDegrees((float) (-f13 * 20)));
            block.mulPose(Axis.ZP.rotationDegrees((float) (-f14 * 20)));
            block.mulPose(Axis.XP.rotationDegrees((float) (-f14 * 80)));
            block.scale(0.4F, 0.4F, 0.4F);
            block.translate(-0.5F, 0.2F, 0.0F);
            block.mulPose(Axis.YP.rotationDegrees(30.0F));
            block.mulPose(Axis.XP.rotationDegrees(-80.0F));
            block.mulPose(Axis.YP.rotationDegrees(60.0F));
            PoseStack want = new PoseStack();
            want.mulPose(new Matrix4f(block.last().pose()).mul(new Matrix4f(rest.last().pose()).invert()).mul(arm.last().pose()));
            PoseStack got = new PoseStack();
            SwordBlock1710.firstPerson(got, 1, 0.0F, swing);
            same(want, got, "first person block, swing " + swing);
        }
    }

    @Test
    void theSwordTurnsAcrossTheBodyAtTheGrip() {
        for (boolean turned : new boolean[] {false, true}) {
            PoseStack want = new PoseStack();
            want.translate(-0.0625F, 0.4375F, 0.0625F);
            if (turned) half(want);
            want.translate(0.05F, 0.0F, -0.1F);
            want.mulPose(Axis.YP.rotationDegrees(-50.0F));
            want.mulPose(Axis.XP.rotationDegrees(-10.0F));
            want.mulPose(Axis.ZP.rotationDegrees(-60.0F));
            PoseStack got = new PoseStack();
            SwordBlock1710.thirdPerson(got, 1, turned);
            got.translate(-0.0625F, 0.4375F, 0.0625F); // where the item's own placement starts
            if (turned) half(got);
            same(want, got, "third person block, turned around " + turned);
        }
    }

    /** shouldRotateAroundWhenRendering in RenderPlayer.renderEquippedItems. */
    private static void half(PoseStack pose) {
        pose.mulPose(Axis.ZP.rotationDegrees(180.0F));
        pose.translate(0.0F, -0.125F, 0.0F);
    }

    /** The left arm's is the mirror image of the right one's: a point at x goes where the right arm's puts -x, on the other side. */
    @Test
    void theLeftArmMirrorsTheRight() {
        PoseStack right = new PoseStack(), left = new PoseStack();
        SwordBlock1710.thirdPerson(right, 1, false);
        SwordBlock1710.thirdPerson(left, -1, false);
        for (float[] p : new float[][] {{0, 0, 0}, {0.3F, 0.2F, -0.4F}, {-0.1F, 1, 0.5F}}) {
            Vector3f want = right.last().pose().transformPosition(new Vector3f(p[0], p[1], p[2]));
            Vector3f got = left.last().pose().transformPosition(new Vector3f(-p[0], p[1], p[2]));
            assertTrue(got.distance(-want.x, want.y, want.z) < 1.0E-5F, want + " mirrored, was " + got);
        }
    }

    @Test
    void anItemItsRendererDrawsAsABlockIsNotTurned() {
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        var sword = new legacyconnector.v1_7_10.net.minecraft.item.Item().setFull3D();
        var stack = new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(sword, 1, 0);
        assertTrue(SwordBlock1710.turns(stack), "no renderer of its own");
        try {
            for (var asks : legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.ItemRendererHelper.values()) {
                legacyconnector.v1_7_10.net.minecraftforge.client.MinecraftForgeClient.registerItemRenderer(sword, new legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer() {
                    @Override public boolean handleRenderType(legacyconnector.v1_7_10.net.minecraft.item.ItemStack s, ItemRenderType type) { return type == ItemRenderType.EQUIPPED; }
                    @Override public boolean shouldUseRenderHelper(ItemRenderType type, legacyconnector.v1_7_10.net.minecraft.item.ItemStack s, ItemRendererHelper helper) { return helper == asks; }
                    @Override public void renderItem(ItemRenderType type, legacyconnector.v1_7_10.net.minecraft.item.ItemStack s, Object... data) {}
                });
                assertEquals(asks != legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.ItemRendererHelper.BLOCK_3D, SwordBlock1710.turns(stack), asks.toString());
            }
        } finally {
            legacyconnector.v1_7_10.net.minecraftforge.client.MinecraftForgeClient.registerItemRenderer(sword, null);
        }
        assertTrue(!SwordBlock1710.turns(new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(new legacyconnector.v1_7_10.net.minecraft.item.Item(), 1, 0)), "a flat item");
    }

    @Test
    void theBladeLiesInFrontOfTheChest() {
        var arm = new net.minecraft.client.model.geom.ModelPart(java.util.List.of(), java.util.Map.of());
        arm.setPos(-5.0F, 2.0F, 0.0F);
        arm.xRot = 0.4F; // the walk's swing
        arm.yRot = -1.0F; // what the game turned it by
        SwordBlock1710.poseArm(arm);
        assertEquals(0.2F - 0.9424778F, arm.xRot, 1.0E-6F, "half the swing, three tenths of a half turn up");
        assertEquals(0.0F, arm.yRot, "not turned to the side");
        arm.xRot = -0.9424778F;
        PoseStack hand = new PoseStack();
        arm.translateAndRotate(hand);
        SwordBlock1710.thirdPerson(hand, 1, false);
        // ItemInHandLayer, then item/handheld in the right hand
        hand.mulPose(Axis.XP.rotationDegrees(-90.0F));
        hand.mulPose(Axis.YP.rotationDegrees(180.0F));
        hand.translate(1 / 16.0F, 0.125F, -0.625F);
        hand.translate(0.0F, 4 / 16.0F, 0.5F / 16);
        hand.mulPose(Axis.YP.rotationDegrees(-90.0F));
        hand.mulPose(Axis.ZP.rotationDegrees(55.0F));
        hand.scale(0.85F, 0.85F, 0.85F);
        hand.translate(-0.5F, -0.5F, -0.5F);
        for (int i = 0; i <= 8; i++) {
            Vector3f p = hand.last().pose().transformPosition(new Vector3f(i / 8.0F, i / 8.0F, 0.5F)).mul(16.0F);
            assertTrue(p.z < -5.0F, "the chest ends at -2, the sword is at " + p); // the front is negative
        }
    }

    private static void same(PoseStack want, PoseStack got, String what) {
        for (float[] p : new float[][] {{0, 0, 0}, {1, 0, 0}, {0, 1, 0}, {0, 0, 1}}) {
            Vector3f a = want.last().pose().transformPosition(new Vector3f(p[0], p[1], p[2]));
            Vector3f b = got.last().pose().transformPosition(new Vector3f(p[0], p[1], p[2]));
            assertEquals(0.0F, a.distance(b), 1.0E-4F, what + ": point " + p[0] + "," + p[1] + "," + p[2] + " at " + b + ", 1.7.10 had it at " + a);
        }
    }
}
