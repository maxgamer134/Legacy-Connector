package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.EventBus;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.EventPriority;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.net.minecraft.client.particle.EffectRenderer;
import legacyconnector.v1_7_10.net.minecraft.client.particle.EntityFX;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.ItemRenderer;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer;
import legacyconnector.v1_7_10.net.minecraftforge.client.MinecraftForgeClient;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.client.SharedTessellators;
import org.kylebeep.legacyconnector.core.event.ReflectiveEventBus;

/** What an old renderer leaves behind when it throws must not change what is drawn after it, wherever the error is caught. */
class FailedDraw1710Test {
    private static final ResourceLocation MINE = ResourceLocation.parse("test:mine"), ITS = ResourceLocation.parse("test:its");

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private final PoseStack pose = new PoseStack();
    private int frames;

    private static Tessellator tessellator() {
        return Tessellator.mcc$get$instance();
    }

    private static double[] shift() {
        Tessellator t = tessellator();
        return new double[] {Tessellator.mcc$get$xOffset(t), Tessellator.mcc$get$yOffset(t), Tessellator.mcc$get$zOffset(t)};
    }

    private static String switches() {
        var s = RenderContext.state();
        return "blend " + s.blend + " depth " + s.depthWrite + " colour " + s.r + " " + s.g + " " + s.b + " " + s.a + " texture " + s.texture;
    }

    private void begin() {
        RenderContext.beginWorld(pose, type -> null, 0, OverlayTexture.NO_OVERLAY);
        frames++;
    }

    private void end() {
        frames--;
        RenderContext.end();
    }

    @BeforeEach
    void clean() {
        tessellator().setTranslation(0, 0, 0);
        RenderContext.resetState();
    }

    @AfterEach
    void nothingIsLeft() {
        while (frames > 0) end();
        ReflectiveEventBus.drawGuard = null;
        tessellator().mcc$reset();
        tessellator().setTranslation(0, 0, 0);
        RenderContext.resetState();
    }

    /** RedPower's frame: the translation set, a draw begun, a matrix pushed, the switches and the texture changed, and then the error. */
    private static void breakDown() {
        tessellator().setTranslation(-120, 64, 300);
        if (!tessellator().isDrawing) tessellator().startDrawingQuads();
        RenderContext.push();
        RenderContext.translate(5, 6, 7);
        RenderContext.setBlend(!RenderContext.state().blend);
        RenderContext.setDepthWrite(!RenderContext.state().depthWrite);
        RenderContext.color(1, 0, 0, 0.5F);
        RenderContext.bindTexture(ITS);
        throw new IllegalStateException("the renderer");
    }

    private record Seen(List<Double> shift, boolean drawing, Matrix4f pose, String state) {}

    private Seen seen() {
        return new Seen(java.util.Arrays.stream(shift()).boxed().toList(), tessellator().isDrawing, new Matrix4f(pose.last().pose()), switches());
    }

    /** The frame a slot, a tile entity or an entity is drawn in, inside another old frame. */
    private void failingFrame() {
        begin();
        try {
            breakDown();
        } catch (IllegalStateException e) {
            RenderContext.failed();
        } finally {
            end();
        }
    }

    @Test
    void aFrameInsideAnotherLeavesItAsItWas() {
        begin();
        tessellator().setTranslation(1, 2, 3);
        RenderContext.setBlend(true);
        RenderContext.bindTexture(MINE);
        begin();
        RenderContext.setBlend(true);
        RenderContext.bindTexture(MINE);
        end(); // the end of a frame sets the colour white: what follows is compared with that
        Seen before = seen();
        failingFrame();
        assertEquals(before, seen());
    }

    /** Tessellator.draw throws when nothing is being drawn, startDrawing when something is: a draw the caller has open stays open. */
    @Test
    void theOpenDrawOfTheCallerStays() {
        begin();
        tessellator().startDrawingQuads();
        failingFrame();
        assertTrue(tessellator().isDrawing);
    }

    /** As in 1.7.10: what a renderer leaves behind on purpose stays for the rest of the frame around it. */
    @Test
    void aFrameThatEndsWellLeavesItsTranslationToTheOneAroundIt() {
        begin();
        begin();
        tessellator().setTranslation(4, 5, 6);
        end();
        assertArrayEquals(new double[] {4, 5, 6}, shift());
    }

    /** As in 1.7.10: without an error, or with one the mod caught itself, nothing is put back, by the outermost frame neither. */
    @Test
    void whatAModLeavesOnPurposeStays() {
        begin();
        try {
            breakDown();
        } catch (IllegalStateException e) {
            // the mod's own catch
        }
        assertArrayEquals(new double[] {-120, 64, 300}, shift());
        assertEquals(ITS, RenderContext.state().texture);
        end();
        assertArrayEquals(new double[] {-120, 64, 300}, shift());
    }

    /** Taken for every frame: while the tessellators are at rest nothing is made for them. */
    @Test
    void nothingIsNotedForTessellatorsAtRest() {
        assertSame(SharedTessellators.AT_REST, SharedTessellators.now());
        tessellator().setTranslation(1, 2, 3);
        assertNotSame(SharedTessellators.AT_REST, SharedTessellators.now());
    }

    // ---- particles

    private static final List<String> PARTICLES = new ArrayList<>();
    private static PoseStack particlePose;

    static final class Particle extends EntityFX {
        boolean fails;
        int layer;

        private Particle() {
            super(null, 0, 0, 0, 0, 0, 0);
        }

        @Override
        public int getFXLayer() {
            return layer;
        }

        @Override
        public int getBrightnessForRender(float partialTicks) {
            return 0xF000F0;
        }

        @Override
        public void setDead() {}

        @Override
        public void renderParticle(Tessellator t, float partialTicks, float rx, float rxz, float rz, float ryz, float rxy) {
            PARTICLES.add(java.util.Arrays.toString(shift()) + particlePose.last().pose() + switches());
            if (fails) breakDown();
        }
    }

    private void particleAfterAFailedOne(int layer) throws Exception {
        PARTICLES.clear();
        particlePose = pose;
        EffectRenderer effects = new EffectRenderer(null, null);
        for (boolean fails : new boolean[] {false, true, false}) {
            Particle fx = Allocated.of(Particle.class);
            fx.fails = fails;
            fx.layer = layer;
            effects.fxLayers[layer].add(fx);
        }
        begin();
        effects.mcc$render(0, 1, 1, 0, 0, 0);
        assertEquals(3, PARTICLES.size());
        assertEquals(PARTICLES.get(0), PARTICLES.get(1));
        assertEquals(PARTICLES.get(1), PARTICLES.get(2));
        assertArrayEquals(new double[] {0, 0, 0}, shift());
        assertFalse(tessellator().isDrawing);
    }

    @Test
    void aParticleAfterAFailedOneStandsWhereItBelongs() throws Exception {
        particleAfterAFailedOne(0);
    }

    /** The lit layer, whose particles start and end their draws themselves. */
    @Test
    void aLitParticleAfterAFailedOneStandsWhereItBelongs() throws Exception {
        particleAfterAFailedOne(3);
    }

    // ---- the held item of a mod's own entity renderer

    @Test
    void aHeldItemThatFailsLeavesTheEntityAroundItAsItWas() {
        Item item = new Item();
        int[] calls = {0};
        MinecraftForgeClient.registerItemRenderer(item, new IItemRenderer() {
            @Override
            public boolean handleRenderType(ItemStack stack, ItemRenderType type) {
                return true;
            }

            @Override
            public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack stack, ItemRendererHelper helper) {
                return false;
            }

            @Override
            public void renderItem(ItemRenderType type, ItemStack stack, Object... data) {
                calls[0]++;
                breakDown();
            }
        });
        begin();
        tessellator().setTranslation(1, 2, 3);
        Matrix4f before = new Matrix4f(pose.last().pose());
        new ItemRenderer(null).renderItem(null, new ItemStack(item), 0, IItemRenderer.ItemRenderType.EQUIPPED);
        assertEquals(1, calls[0]);
        assertArrayEquals(new double[] {1, 2, 3}, shift());
        assertFalse(tessellator().isDrawing);
        assertEquals(before, pose.last().pose());
    }

    // ---- a mod's version of a game screen

    private static final class BrokenScreen extends legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreen {
        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            breakDown();
        }
    }

    /** The game's own screen is drawn next, where the mod's would have been. */
    @Test
    void aScreenThatFailsLeavesTheGamesWhereItBelongs() {
        begin();
        tessellator().setTranslation(1, 2, 3);
        RenderContext.bindTexture(MINE);
        Seen before = seen();
        assertFalse(ModernViews1710.compose(new BrokenScreen(), () -> {}, 0, 0, 0));
        Seen after = seen();
        assertEquals(before.shift(), after.shift());
        assertFalse(after.drawing());
        assertEquals(before.pose(), after.pose());
        assertEquals(MINE, RenderContext.state().texture);
    }

    // ---- event handlers

    public static class Drawn extends Event {}

    public static class Failing {
        @SubscribeEvent(priority = EventPriority.HIGH)
        public void on(Drawn e) {
            breakDown();
        }
    }

    public static class Next {
        double[] shift;
        boolean drawing;
        Matrix4f at;
        PoseStack pose;

        @SubscribeEvent(priority = EventPriority.LOW)
        public void on(Drawn e) {
            shift = shift();
            drawing = tessellator().isDrawing;
            at = new Matrix4f(pose.last().pose());
        }
    }

    private Next handlerAfterAFailedOne() {
        RenderContext.guardListeners();
        EventBus bus = new EventBus();
        Next next = new Next();
        next.pose = pose;
        bus.register(new Failing());
        bus.register(next);
        bus.post(new Drawn());
        return next;
    }

    @Test
    void aHandlerAfterAFailedOneDrawsWhereItBelongs() {
        begin();
        tessellator().setTranslation(1, 2, 3);
        Matrix4f before = new Matrix4f(pose.last().pose());
        Next next = handlerAfterAFailedOne();
        assertArrayEquals(new double[] {1, 2, 3}, next.shift);
        assertFalse(next.drawing);
        assertEquals(before, next.at);
    }

    @Test
    void aHandlerThatFailsOutsideEveryFrameLeavesNoTranslation() {
        Next next = handlerAfterAFailedOne();
        assertArrayEquals(new double[] {0, 0, 0}, next.shift);
        assertFalse(next.drawing);
    }
}
