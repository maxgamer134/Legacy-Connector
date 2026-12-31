package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.gui.Gui;
import legacyconnector.v1_7_10.net.minecraft.client.model.ModelBiped;
import legacyconnector.v1_7_10.net.minecraft.client.particle.EntityFX;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderBiped;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;

/** What 1.7.10's drawing methods did beside the drawing itself: the depth of a rectangle, the friction of a particle, the sway of an aiming arm. */
class DrawingDetails1710Test {
    @BeforeAll
    static void boot() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    private static final class Recorder extends GuiGraphics {
        List<Float> depths;

        private Recorder() {
            super(null, null);
        }

        @Override
        public void blit(ResourceLocation texture, int x, int y, int u, int v, int width, int height) {
            depths.add(pose().last().pose().m32());
        }
    }

    private static final class Raised extends Gui {
        Raised(float z) {
            zLevel = z;
        }
    }

    @Test
    void aRaisedRectangleLiesAboveTheItems() throws Exception {
        Recorder gui = Allocated.of(Recorder.class);
        Allocated.set(gui, GuiGraphics.class, "pose", new com.mojang.blaze3d.vertex.PoseStack());
        gui.depths = new ArrayList<>();
        for (float z : new float[] {0, 300, -90}) new Raised(z).mcc$blitRaised(gui, 0, 0, 0, 0, 10, 10);
        assertEquals(List.of(0F, 300F, 0F), gui.depths);
        assertEquals(0F, gui.pose().last().pose().m32());
    }

    /** A window's foreground is drawn at 250 already; the carried item begins above 370, the tooltip lies at 400. */
    @Test
    void aCoverOverTheSlotsStaysUnderTheCarriedItem() {
        assertEquals(200F, Gui.mcc$raise(0F, 200F));
        assertEquals(120F, Gui.mcc$raise(250F, 200F));
        assertEquals(50F, Gui.mcc$raise(250F, 50F));
        assertEquals(300F, Gui.mcc$raise(250F, 300F), "as high as the old tooltips");
        assertEquals(0F, Gui.mcc$raise(400F, 200F), "never lowered");
        assertEquals(0F, Gui.mcc$raise(250F, -90F));
    }

    private static final class Dust extends EntityFX {
        Dust() {
            super(null, 0, 0, 0, 0, 0, 0);
        }

        @Override
        public void moveEntity(double x, double y, double z) {}
    }

    @Test
    void aParticleOnTheGroundSlowsDown() {
        for (boolean ground : new boolean[] {true, false}) {
            Dust dust = new Dust();
            dust.setVelocity(1, 0, 2);
            Entity.mcc$set$onGround(dust, ground);
            dust.onUpdate();
            double rest = ground ? 0.98 * 0.7 : 0.98;
            assertEquals(rest, Entity.mcc$get$motionX(dust), 1.0E-6);
            assertEquals(2 * rest, Entity.mcc$get$motionZ(dust), 1.0E-6);
        }
    }

    @Test
    void armsThatAimSway() {
        ModelBiped model = new ModelBiped();
        model.aimedBow = true;
        model.setRotationAngles(0, 0, 0, 0, 0, 0.0625F, null);
        assertEquals(0.1F, model.bipedRightArm.rotateAngleZ, 1.0E-5);
        assertEquals(-0.1F, model.bipedLeftArm.rotateAngleZ, 1.0E-5);
    }

    @Test
    void theBrightnessOfASavedDrawIsItsLastWord() {
        Tessellator t = new Tessellator();
        t.startDrawingQuads();
        t.setBrightness(0x00F00050);
        for (int i = 0; i < 4; i++) t.addVertexWithUV(i, i, 0, 0, 0);
        int[] raw = t.getVertexState(0, 0, 0).getRawBuffer();
        assertEquals(0x00F00050, raw[7]);
        assertEquals(0, raw[6]);
    }

    @Test
    void onlyBlocksAndHeadsShowOnAHead() throws Exception {
        assertTrue(RenderBiped.mcc$worn(Allocated.of(legacyconnector.v1_7_10.net.minecraft.item.ItemBlock.class)));
        assertFalse(RenderBiped.mcc$worn(Allocated.of(Item.class)));
        assertFalse(RenderBiped.mcc$worn(null));
    }
}
