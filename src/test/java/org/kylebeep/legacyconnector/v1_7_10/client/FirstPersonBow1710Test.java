package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;
import net.minecraft.world.item.UseAnim;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** ItemRenderer.renderItemInFirstPerson of 1.7.10: the steps for a bow in use and for an item turned around, as an IItemRenderer got them. */
class FirstPersonBow1710Test {
    @BeforeAll
    static void game() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    /** The raised item at rest, before anything for the use action. */
    private static PoseStack rest() {
        PoseStack p = new PoseStack();
        p.translate(0.7F * 0.8F, -0.65F * 0.8F, -0.9F * 0.8F);
        p.mulPose(Axis.YP.rotationDegrees(45.0F));
        p.scale(0.4F, 0.4F, 0.4F);
        return p;
    }

    @Test
    void aDrawnBowIsRaisedAndStretched() {
        for (int drawn : new int[] {1, 10, 40}) {
            PoseStack want = rest();
            want.mulPose(Axis.ZP.rotationDegrees(-18.0F));
            want.mulPose(Axis.YP.rotationDegrees(-12.0F));
            want.mulPose(Axis.XP.rotationDegrees(-8.0F));
            want.translate(-0.9F, 0.2F, 0.0F);
            float f = drawn / 20.0F;
            f = Math.min(1.0F, (f * f + f * 2.0F) / 3.0F);
            if (f > 0.1F) want.translate(0.0F, Mth.sin((drawn - 0.1F) * 1.3F) * 0.01F * (f - 0.1F), 0.0F);
            want.translate(0.0F, 0.0F, f * 0.1F);
            want.mulPose(Axis.ZP.rotationDegrees(-335.0F));
            want.mulPose(Axis.YP.rotationDegrees(-50.0F));
            want.translate(0.0F, 0.5F, 0.0F);
            want.scale(1.0F, 1.0F, 1.0F + f * 0.2F);
            want.translate(0.0F, -0.5F, 0.0F);
            want.mulPose(Axis.YP.rotationDegrees(50.0F));
            want.mulPose(Axis.ZP.rotationDegrees(335.0F));
            PoseStack got = new PoseStack();
            FirstPersonPose.place(got, 0.0F, 1.0F, UseAnim.BOW, 72000 - drawn, 72000, false);
            same(want, got, "bow drawn " + drawn + " ticks");
        }
    }

    @Test
    void anItemTurnedAroundFacesTheOtherWay() {
        PoseStack want = rest();
        want.mulPose(Axis.YP.rotationDegrees(180.0F));
        PoseStack got = new PoseStack();
        FirstPersonPose.place(got, 0.0F, 1.0F, null, 0.0F, 1, true);
        same(want, got, "turned item");
    }

    private static void same(PoseStack want, PoseStack got, String what) {
        for (float[] p : new float[][] {{0, 0, 0}, {1, 0, 0}, {0, 1, 0}, {0, 0, 1}}) {
            Vector3f a = want.last().pose().transformPosition(new Vector3f(p[0], p[1], p[2]));
            Vector3f b = got.last().pose().transformPosition(new Vector3f(p[0], p[1], p[2]));
            assertEquals(0.0F, a.distance(b), 1.0E-4F, what + ": point " + p[0] + "," + p[1] + "," + p[2] + " at " + b + ", 1.7.10 had it at " + a);
        }
    }
}
