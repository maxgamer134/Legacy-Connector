package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.model.ModelBiped;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix4f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The left hand of a player that a mod's own RenderPlayer draws. */
class OffHand1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theArmIsRaisedForAnItemAndLeftToAMod() {
        ModelBiped empty = new ModelBiped(), mods = new ModelBiped();
        assertEquals(List.of(), OffHand1710.raiseBy(0, empty));
        assertEquals(0, empty.heldItemLeft);
        mods.heldItemLeft = 3;
        assertEquals(List.of(empty), OffHand1710.raiseBy(1, empty, null, mods));
        assertEquals(1, empty.heldItemLeft);
        assertEquals(3, mods.heldItemLeft, "a mod's own pose");
    }

    @Test
    void aShieldHeldUpRaisesTheArmFurther() {
        ItemStack shield = new ItemStack(Items.SHIELD);
        assertEquals(3, OffHand1710.height(shield, true));
        assertEquals(1, OffHand1710.height(shield, false), "carried");
        assertEquals(1, OffHand1710.height(new ItemStack(Items.TORCH), true));
        assertEquals(0, OffHand1710.height(ItemStack.EMPTY, true));
        ModelBiped model = new ModelBiped();
        OffHand1710.raiseBy(3, model);
        model.setRotationAngles(0, 0, 0, 0, 0, 0.0625F, null);
        assertEquals(-0.9424778F, model.bipedLeftArm.rotateAngleX, 0.06F, "54 degrees, and the sway of the arms");
    }

    @Test
    void theItemSitsWhereTheGameHoldsIt() {
        var arm = new ModelBiped().bipedLeftArm;
        arm.rotateAngleX = -0.4F;
        PoseStack game = new PoseStack(); // ItemInHandLayer.renderArmWithItem behind the same arm
        game.translate(arm.rotationPointX / 16.0F, arm.rotationPointY / 16.0F, arm.rotationPointZ / 16.0F);
        game.mulPose(Axis.XP.rotation(-0.4F));
        game.mulPose(Axis.XP.rotationDegrees(-90.0F));
        game.mulPose(Axis.YP.rotationDegrees(180.0F));
        game.translate(-1.0F / 16.0F, 0.125F, -0.625F);

        PoseStack pose = new PoseStack();
        var drawn = new ArrayList<Matrix4f>();
        RenderContext.beginWorld(pose, type -> null, 0, 0);
        try {
            OffHand1710.inHand(ItemStack.EMPTY, arm, s -> drawn.add(new Matrix4f(pose.last().pose())));
            assertTrue(drawn.isEmpty(), "nothing in the hand");
            OffHand1710.inHand(new ItemStack(Items.TORCH), arm, s -> drawn.add(new Matrix4f(pose.last().pose())));
        } finally {
            RenderContext.end();
        }
        assertEquals(1, drawn.size());
        assertTrue(game.last().pose().equals(drawn.get(0), 1.0E-5F), () -> game.last().pose() + " but " + drawn.get(0));
        assertTrue(new Matrix4f().equals(pose.last().pose(), 1.0E-6F), "the arm's matrix is taken back");
    }
}
