package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_12_2.net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.VexModel;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What the hooks of a biped model do to the parts of the vex. */
class VexParts1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theRaisedArmStaysTheVexsAndThePointsMoveByWhatTheHookMoved() {
        var root = VexModel.createBodyLayer().bakeRoot().getChild("root");
        var head = root.getChild("head");
        var body = root.getChild("body");
        var right = body.getChild("right_arm");
        var left = body.getChild("left_arm");
        right.xRot = 3.5F;
        left.zRot = -0.6F;
        float headY = head.y, leftX = left.x;
        var legacy = new ModelBiped();
        float oldY = legacy.bipedHead.rotationPointY;
        CoremodSitesBodies1122.vexParts(legacy, head, body, right, left, right, () -> {
            assertEquals(0, legacy.bipedRightArm.rotateAngleX, "not raised yet");
            assertEquals(-0.6F, legacy.bipedLeftArm.rotateAngleZ);
            legacy.bipedHead.rotateAngleY = 0.5F;
            legacy.bipedHead.rotationPointY += 2;
            legacy.bipedRightArm.rotateAngleX = 1;
            legacy.bipedRightArm.rotateAngleY = 1;
            legacy.bipedLeftArm.rotateAngleX = 1;
        });
        assertEquals(0.5F, head.yRot);
        assertEquals(headY + 2, head.y);
        assertEquals(3.5F, right.xRot);
        assertEquals(1, right.yRot);
        assertEquals(1, left.xRot);
        assertEquals(-0.6F, left.zRot);
        assertEquals(leftX, left.x);
        assertEquals(oldY, legacy.bipedHead.rotationPointY, "the next vex starts from the model's own");
    }
}
