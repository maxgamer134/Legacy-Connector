package org.kylebeep.legacyconnector.v1_6_4.compat.craftingdead;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.model.ModelBase;
import legacyconnector.v1_7_10.net.minecraft.client.model.ModelBiped;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields;
import org.kylebeep.legacyconnector.v1_7_10.client.PlayerExtras;

/** The poses and draws of Crafting Dead 1.3.0's copies of ModelBiped and RenderPlayer (the numbers are the ones of its class files). */
class CraftingDeadPlayersTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @AfterEach
    void none() {
        PlayerExtras.set(null);
    }

    /** The methods of the mod's class, with its order of draws. */
    public static class Hooks {
        public boolean renderCDCape;
        public String capeTexture = "cd1";
        final List<String> calls = new ArrayList<>();

        public void onPreRender(EntityPlayer player, ModelBiped chest, ModelBiped armor, ModelBiped main, RenderPlayer renderer) {}

        public void onPostRender(EntityPlayer player, ModelBiped chest, ModelBiped armor, ModelBiped main, RenderPlayer renderer) {}

        public void onRenderSpecials(EntityPlayer player, ModelBiped chest, ModelBiped armor, ModelBiped main, RenderPlayer renderer) {}

        public void renderPlayerModel(RenderPlayer renderer, ModelBase model, EntityLivingBase player, float a, float b, float c, float d, float e, float scale) {}

        public void onPostFirstPersonRender(EntityPlayer player, RenderPlayer renderer, ModelBiped model) {
            calls.add("arm " + (model != null));
        }
    }

    private static ModelBiped pose(ModelBiped model) {
        model.setRotationAngles(0.4F, 0.5F, 3, 0, 0, 0.0625F, null);
        return model;
    }

    @Test
    void tiedHandsAndTheMinigunMoveTheArms() throws Exception {
        PlayerExtras.set(new CraftingDeadPlayers(new Hooks()));
        ModelBiped usual = pose(new ModelBiped(0.0F)), tied = new ModelBiped(0.0F), gun = new ModelBiped(0.0F);
        CoremodFields.putInt(tied, 1, CraftingDeadPlayers.RESTRAINED);
        pose(tied);
        assertEquals(0.5F, tied.bipedRightArm.rotateAngleX);
        assertEquals(-0.25F, tied.bipedRightArm.rotateAngleZ);
        assertEquals(0.5F, tied.bipedLeftArm.rotateAngleX);
        assertEquals(0.25F, tied.bipedLeftArm.rotateAngleZ);
        assertEquals(usual.bipedRightArm.rotateAngleY, tied.bipedRightArm.rotateAngleY);
        CoremodFields.putInt(gun, 1, CraftingDeadPlayers.MINIGUN);
        pose(gun);
        assertEquals(31.0F, gun.bipedRightArm.rotateAngleX);
        assertEquals(30.5F, gun.bipedLeftArm.rotateAngleX);
        assertEquals(usual.bipedRightArm.rotateAngleZ, gun.bipedRightArm.rotateAngleZ);
        assertTrue(usual.bipedRightArm.rotateAngleX < 7, "a model without the flags keeps the game's pose");
    }

    /** The mod draws the skin first, or for a player nobody may see only poses the model; every later draw is a layer of clothes. */
    @Test
    void theSkinIsLeftOutAndEveryLayerDrawn() {
        int[] drawn = {0};
        var clothes = new CraftingDeadPlayers.Clothes(0.27F) {
            @Override
            void draw(float scale) {
                drawn[0]++;
            }
        };
        ModelBiped player = new ModelBiped(0.0F);
        player.bipedLeftArm.rotateAngleX = -1.5F;
        player.bipedHead.rotationPointY = 1;
        clothes.begin(player);
        clothes.render((Entity) null, 0, 0, 0, 0, 0, 0.0625F);
        assertEquals(0, drawn[0], "the skin");
        clothes.render((Entity) null, 0, 0, 0, 0, 0, 0.0625F);
        clothes.render((Entity) null, 0, 0, 0, 0, 0, 0.0625F);
        assertEquals(2, drawn[0]);
        assertEquals(-1.5F, clothes.bipedLeftArm.rotateAngleX);
        assertEquals(1, clothes.bipedHead.rotationPointY);
        clothes.begin(player);
        clothes.setRotationAngles(0, 0, 0, 0, 0, 0.0625F, null);
        clothes.render((Entity) null, 0, 0, 0, 0, 0, 0.0625F);
        assertEquals(3, drawn[0], "only posed: the first draw is a layer");
        assertEquals(-1.5F, clothes.bipedLeftArm.rotateAngleX, "the player's pose stays");
    }

    @Test
    void theSleeveIsDrawnAfterTheArm() throws Exception {
        var hooks = new Hooks();
        PlayerExtras.set(new CraftingDeadPlayers(hooks));
        PlayerExtras.firstPersonArm(null, null);
        assertEquals(List.of("arm true"), hooks.calls);
    }
}
