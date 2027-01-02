package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What {@code RenderPlayerEvent} handlers set on the player's model, and the pose they find it in. */
class LegacyPlayerPoseTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** A second weapon: the handler sets the flag of the left hand, and the arm goes up as the right one does for an item. */
    @Test
    void theLeftHandAHandlerFillsIsRaised() {
        ModelBiped shown = new ModelBiped(0.0F), posed = new ModelBiped(0.0F), plain = new ModelBiped(0.0F);
        assertFalse(LegacyPlayerPose.raised(shown));
        shown.heldItemLeft = 1;
        assertTrue(LegacyPlayerPose.raised(shown));
        LegacyPlayerPose.raise(shown, posed);
        posed.setRotationAngles(0, 0, 0, 0, 0, 0.0625F, null);
        plain.setRotationAngles(0, 0, 0, 0, 0, 0.0625F, null);
        assertEquals(plain.bipedLeftArm.rotateAngleX - Math.PI / 10, posed.bipedLeftArm.rotateAngleX, 1.0E-5);
        assertEquals(plain.bipedRightArm.rotateAngleX, posed.bipedRightArm.rotateAngleX, 1.0E-5);
    }

    @Test
    void aHandlerThatSaysNothingLeavesTheOffHandAlone() {
        ModelBiped posed = new ModelBiped(0.0F);
        posed.heldItemLeft = 1;
        LegacyPlayerPose.raise(new ModelBiped(0.0F), posed);
        LegacyPlayerPose.raise(null, posed);
        assertEquals(1, posed.heldItemLeft);
        assertFalse(posed.aimedBow);
    }

    @Test
    void aHandlerAimsBothArms() {
        ModelBiped shown = new ModelBiped(0.0F), posed = new ModelBiped(0.0F);
        shown.aimedBow = true;
        assertTrue(LegacyPlayerPose.raised(shown));
        LegacyPlayerPose.raise(shown, posed);
        assertTrue(posed.aimedBow);
    }

    /** What is hung on the legacy model's parts goes where the player's own parts are drawn; afterwards the model is as it was. */
    @Test
    void thePartsStandWhereThePlayersDo() {
        PlayerModel<?> modern = new PlayerModel<>(LayerDefinition.create(PlayerModel.createMesh(CubeDeformation.NONE, false), 64, 64).bakeRoot(), false);
        modern.leftArm.xRot = -1.25F;
        modern.leftArm.y = 5.2F;
        modern.body.xRot = 0.5F;
        ModelBiped legacy = new ModelBiped(0.0F);
        legacy.bipedLeftArm.rotateAngleX = 0.75F;
        float y = legacy.bipedLeftArm.rotationPointY;
        int[] drawn = {0};
        LegacyPlayerPose.whilePosed(legacy, modern, () -> {
            drawn[0]++;
            assertEquals(-1.25F, legacy.bipedLeftArm.rotateAngleX);
            assertEquals(5.2F, legacy.bipedLeftArm.rotationPointY);
            assertEquals(0.5F, legacy.bipedBody.rotateAngleX);
        });
        assertEquals(1, drawn[0]);
        assertEquals(0.75F, legacy.bipedLeftArm.rotateAngleX);
        assertEquals(y, legacy.bipedLeftArm.rotationPointY);
        assertThrows(IllegalStateException.class, () -> LegacyPlayerPose.whilePosed(legacy, modern, () -> {
            throw new IllegalStateException();
        }));
        assertEquals(0.75F, legacy.bipedLeftArm.rotateAngleX, "also after a handler that throws");
    }

    /** A mod writes the walking swing again itself, without the idle breathing: the arm keeps today's pose (gliding, swimming), what it changes is copied. */
    @Test
    void onlyWhatTheModChangedReachesThePlayersModel() {
        var plain = new legacyconnector.v1_7_10.net.minecraft.client.model.ModelRenderer(new ModelBiped(0.0F));
        var still = new legacyconnector.v1_7_10.net.minecraft.client.model.ModelRenderer(new ModelBiped(0.0F));
        var hooked = new legacyconnector.v1_7_10.net.minecraft.client.model.ModelRenderer(new ModelBiped(0.0F));
        var out = new net.minecraft.client.model.geom.ModelPart(java.util.List.of(), java.util.Map.of());
        still.rotateAngleX = 0.8F;
        plain.rotateAngleX = 0.83F; // the swing and the breathing
        hooked.rotateAngleX = 0.8F;
        out.xRot = 0.1F; // today's pose, damped
        assertFalse(LegacyPlayerPose.copy(hooked, plain, still, out));
        assertEquals(0.1F, out.xRot);
        hooked.rotateAngleZ = 0.5F;
        assertTrue(LegacyPlayerPose.copy(hooked, plain, still, out));
        assertEquals(0.5F, out.zRot);
        assertEquals(0.1F, out.xRot, "the axis the mod left alone");
        hooked.rotateAngleX = -3.0F;
        LegacyPlayerPose.copy(hooked, plain, still, out);
        assertEquals(-3.0F, out.xRot, "a pose of the mod's own");
    }

    /** 1.21.1 damps the walking swing of a gliding player; the old formula is computed with the damped amount. */
    @Test
    void theSwingOfAGlidingPlayerIsDamped() {
        assertEquals(1.0F, LegacyPlayerPose.swing(1.0F, 0, 4.0F));
        assertEquals(1.0F, LegacyPlayerPose.swing(1.0F, 4, 4.0F));
        assertEquals(1.0F / 8000.0F, LegacyPlayerPose.swing(1.0F, 20, 4.0F), 1.0E-9F);
        assertEquals(1.0F, LegacyPlayerPose.swing(1.0F, 20, 0.1F), "slow: not damped");
    }
}
