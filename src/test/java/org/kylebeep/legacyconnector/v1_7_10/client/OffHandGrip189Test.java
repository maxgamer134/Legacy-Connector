package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.model.ModelBiped;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix4f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_12_2.HeldBlockGrip189Test;
import org.kylebeep.legacyconnector.v1_8_9.bridge.HeldBlockGrip189;

/** A 1.8 mod's block in the left hand of a player that a 1.7.10 mod's own renderer draws. */
class OffHandGrip189Test {
    @BeforeAll
    static void boot() throws Exception {
        HeldBlockGrip189Test.boot();
    }

    private static Matrix4f drawn(ItemStack stack) {
        var arm = new ModelBiped().bipedLeftArm;
        arm.rotateAngleX = -0.4F;
        PoseStack pose = new PoseStack();
        List<Matrix4f> drawn = new ArrayList<>();
        RenderContext.beginWorld(pose, type -> null, 0, 0);
        try {
            OffHand1710.inHand(stack, arm, s -> drawn.add(new Matrix4f(pose.last().pose())));
        } finally {
            RenderContext.end();
        }
        assertEquals(1, drawn.size());
        return drawn.get(0);
    }

    @Test
    void theItemRendererStartsFromTheGrip() throws Exception {
        HeldBlockGrip189Test.withOldBlock(block -> {
            Matrix4f want = drawn(new ItemStack(Items.CHEST)).mul(HeldBlockGrip189.of(block, HumanoidArm.LEFT));
            Matrix4f got = drawn(block);
            assertTrue(want.equals(got, 1.0E-4F), () -> want + " but " + got);
        });
    }
}
