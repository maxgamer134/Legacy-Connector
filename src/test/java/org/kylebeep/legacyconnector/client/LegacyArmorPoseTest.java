package org.kylebeep.legacyconnector.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Where a legacy armor part is drawn sideways: the order is head, body, right arm, left arm, right leg, left leg. */
class LegacyArmorPoseTest {
    private static final float PIXEL = 1.0F / 16.0F;
    @Test
    void aPartAtItsUsualPlaceTakesTheWearersPlace() {
        assertEquals(1.9F, LegacyArmorPose.sideways(5, 1.9F, 1.9F), 1e-6F);
        assertEquals(-2.0F, LegacyArmorPose.sideways(4, -2.0F, -1.9F), 1e-6F, "a skeleton's legs are further apart");
        assertEquals(0.0F, LegacyArmorPose.sideways(1, 0.0F, 0.0F), 1e-6F);
    }

    @Test
    void aLegAnchorInTheMiddleStaysThere() {
        assertEquals(0.0F, LegacyArmorPose.sideways(5, 1.9F, 0.0F), 1e-6F);
        assertEquals(0.0F, LegacyArmorPose.sideways(4, -1.9F, 0.0F), 1e-6F);
    }

    @Test
    void aPlaceCopiedFromTheWearerIsNotAddedAgain() {
        assertEquals(3.5F, LegacyArmorPose.sideways(1, 3.5F, 3.5F), 1e-6F, "an animation moved the body and the armor model copied it");
    }

    /** 1.12.2's armour model moves a sneaking wearer 0.2 down itself; today's crouching head stands 4.2 pixels lower, 3.2 of them that. */
    @Test
    void aCrouchingWearerIsNotLoweredTwice() {
        var modern = new net.minecraft.client.model.HumanoidModel<net.minecraft.world.entity.LivingEntity>(net.minecraft.client.model.geom.builders.LayerDefinition
                .create(net.minecraft.client.model.HumanoidModel.createMesh(net.minecraft.client.model.geom.builders.CubeDeformation.NONE, 0.0F), 64, 64).bakeRoot());
        modern.head.y = 4.2F;
        Object head = new Object();
        try {
            LegacyArmorPose.begin(null, modern, head, null, null, null, null, null);
            LegacyArmorPose.lowered(3.2F);
            var pose = new com.mojang.blaze3d.vertex.PoseStack();
            assertTrue(LegacyArmorPose.transform(head, pose, PIXEL, 0.0F, true));
            assertEquals(PIXEL, pose.last().pose().m31(), 1e-6F);
            LegacyArmorPose.begin(null, modern, head, null, null, null, null, null);
            pose = new com.mojang.blaze3d.vertex.PoseStack();
            LegacyArmorPose.transform(head, pose, PIXEL, 0.0F, true);
            assertEquals(4.2F * PIXEL, pose.last().pose().m31(), 1e-6F, "the next piece starts anew");
        } finally {
            LegacyArmorPose.end();
        }
    }

    @Test
    void armsAreAlwaysPlacedByThePose() {
        assertEquals(-5.0F, LegacyArmorPose.sideways(2, -5.0F, 5.0F), 1e-6F, "the legacy pose overwrote the arms' place, too");
    }

    private static LegacyArmorPose.Part arm1710(float x, int width, float grow) {
        var part = new legacyconnector.v1_7_10.net.minecraft.client.model.ModelRenderer(new legacyconnector.v1_7_10.net.minecraft.client.model.ModelBase() {});
        if (width > 0) part.addBox(x, -2, -2, width, 12, 4, grow);
        return part;
    }

    private static LegacyArmorPose.Part arm1122(float x, int width, float grow) {
        var part = new legacyconnector.v1_12_2.net.minecraft.client.model.ModelRenderer(new legacyconnector.v1_12_2.net.minecraft.client.model.ModelBase() {});
        if (width > 0) part.addBox(x, -2, -2, width, 12, 4, grow);
        return part;
    }

    @Test
    void anArmMadeForSlimPlayersIsNotNarrowedAgain() {
        for (float grow : new float[] {0, 0.25F, 1}) {
            assertTrue(LegacyArmorPose.narrows(arm1710(-3, 4, grow).mcc$reach(-1, PIXEL)), "classic right arm");
            assertTrue(LegacyArmorPose.narrows(arm1710(-1, 4, grow).mcc$reach(1, PIXEL)), "classic left arm");
            assertFalse(LegacyArmorPose.narrows(arm1710(-2, 3, grow).mcc$reach(-1, PIXEL)), "slim right arm");
            assertFalse(LegacyArmorPose.narrows(arm1710(-1, 3, grow).mcc$reach(1, PIXEL)), "slim left arm");
            assertTrue(LegacyArmorPose.narrows(arm1122(-3, 4, grow).mcc$reach(-1, PIXEL)), "classic right arm");
            assertTrue(LegacyArmorPose.narrows(arm1122(-1, 4, grow).mcc$reach(1, PIXEL)), "classic left arm");
            assertFalse(LegacyArmorPose.narrows(arm1122(-2, 3, grow).mcc$reach(-1, PIXEL)), "slim right arm");
            assertFalse(LegacyArmorPose.narrows(arm1122(-1, 3, grow).mcc$reach(1, PIXEL)), "slim left arm");
        }
    }

    @Test
    void whatHangsOnAnArmCounts() {
        assertTrue(LegacyArmorPose.narrows(arm1710(0, 0, 0).mcc$reach(-1, PIXEL)), "no boxes: drawn by the mod in the classic place");
        var small = (legacyconnector.v1_7_10.net.minecraft.client.model.ModelRenderer) arm1710(-2, 3, 0);
        var plate = (legacyconnector.v1_7_10.net.minecraft.client.model.ModelRenderer) arm1710(-1, 2, 0);
        plate.rotationPointX = -2;
        small.addChild(plate);
        assertTrue(LegacyArmorPose.narrows(small.mcc$reach(-1, PIXEL)), "a plate on it reaches as far as the classic arm");
        plate.showModel = false;
        assertFalse(LegacyArmorPose.narrows(small.mcc$reach(-1, PIXEL)), "a hidden one does not count");
        var anchor = (legacyconnector.v1_12_2.net.minecraft.client.model.ModelRenderer) arm1122(0, 0, 0);
        anchor.addChild((legacyconnector.v1_12_2.net.minecraft.client.model.ModelRenderer) arm1122(-2, 3, 0));
        assertFalse(LegacyArmorPose.narrows(anchor.mcc$reach(-1, PIXEL)), "the boxes hang on an empty part");
    }

    @Test
    void turnsOfChildAndGrandchildAreIncluded() {
        var arm = (legacyconnector.v1_7_10.net.minecraft.client.model.ModelRenderer) arm1710(-2, 3, 0);
        var child = (legacyconnector.v1_7_10.net.minecraft.client.model.ModelRenderer) arm1710(0, 0, 0);
        var plate = (legacyconnector.v1_7_10.net.minecraft.client.model.ModelRenderer) arm1710(-5, 6, 0);
        child.rotateAngleY = (float) (Math.PI / 2);
        child.addChild(plate);
        arm.addChild(child);
        assertEquals(2.0F, arm.mcc$reach(-1, PIXEL), 1.0E-5F);
        assertFalse(LegacyArmorPose.narrows(arm.mcc$reach(-1, PIXEL)));
        plate.rotateAngleY = -child.rotateAngleY;
        assertEquals(5.0F, arm.mcc$reach(-1, PIXEL), 1.0E-5F);
        assertTrue(LegacyArmorPose.narrows(arm.mcc$reach(-1, PIXEL)));
    }

    @Test
    void childOffsetsUseTheRenderScale() {
        var arm = (legacyconnector.v1_12_2.net.minecraft.client.model.ModelRenderer) arm1122(-1, 3, 0);
        var plate = (legacyconnector.v1_12_2.net.minecraft.client.model.ModelRenderer) arm1122(-1, 2, 0);
        plate.rotateAngleY = (float) (Math.PI / 2);
        plate.offsetX = PIXEL / 2;
        arm.addChild(plate);
        assertEquals(2.5F, arm.mcc$reach(1, PIXEL), 1.0E-5F);
        assertEquals(3.0F, arm.mcc$reach(1, PIXEL / 2), 1.0E-5F);
    }

    @Test
    void onlyAPartWithNothingOfItsOwnIsAtTheOrigin() {
        assertTrue(LegacyArmorPose.atOrigin(0, 0, 0, 0, 0, 0));
        assertTrue(LegacyArmorPose.atOrigin(-0.0F, 0, 0, 0, 0, 0));
        assertFalse(LegacyArmorPose.atOrigin(0, 0, 0, 0, 0.1F, 0), "a turned part");
        assertFalse(LegacyArmorPose.atOrigin(0, 12, 0, 0, 0, 0), "a moved part");
    }

    @Test
    void anOffsetOfManyBlocksHidesAPart() {
        assertTrue(LegacyArmorPose.outOfSight(0, 256, 0));
        assertTrue(LegacyArmorPose.outOfSight(0, -256, 0));
        assertFalse(LegacyArmorPose.outOfSight(0, 1.5F, -2), "an animation's offset");
    }
}
