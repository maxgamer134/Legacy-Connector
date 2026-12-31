package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.7.10's and 1.12.2's drawRect and drawGradientRect ended with blending off. */
class GuiRectangleStateTest {
    /** Notes each rectangle with the shader colour it is really drawn with: the one set when the batch is flushed. */
    private static final class Recorder extends GuiGraphics {
        private List<Integer> waiting;
        List<String> drawn;
        int depth = -1;
        private boolean closing;

        private Recorder() {
            super(null, null);
        }

        /** Without the game's constructor, which asks a running client for its sprites. */
        static Recorder make() throws ReflectiveOperationException {
            var unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            unsafe.setAccessible(true);
            Recorder made = (Recorder) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(Recorder.class);
            var pose = GuiGraphics.class.getDeclaredField("pose");
            pose.setAccessible(true);
            pose.set(made, new PoseStack());
            made.waiting = new ArrayList<>();
            made.drawn = new ArrayList<>();
            return made;
        }

        @Override
        public void fill(int x1, int y1, int x2, int y2, int color) {
            waiting.add(color);
        }

        @Override
        public void fill(RenderType type, int x1, int y1, int x2, int y2, int color) {
            waiting.add(color);
        }

        @Override
        public void fillGradient(RenderType type, int x1, int y1, int x2, int y2, int from, int to, int z) {
            waiting.add(from);
            depth = z;
        }

        @Override
        public void blit(ResourceLocation texture, int x, int y, int u, int v, int width, int height) {
            drawn.add("texture");
        }

        @Override
        public void setColor(float red, float green, float blue, float alpha) {
            if (!closing) RenderSystem.setShaderColor(red, green, blue, alpha);
        }

        @Override
        public void flush() {
            float[] c = RenderSystem.getShaderColor();
            for (int color : waiting) {
                int alpha = Math.round((color >>> 24) * c[3]), red = Math.round((color >> 16 & 255) * c[0]);
                drawn.add("alpha " + alpha + " red " + red);
            }
            waiting.clear();
        }
    }

    private static final class Gui1710 extends legacyconnector.v1_7_10.net.minecraft.client.gui.Gui {
        void gradient() {
            drawGradientRect(0, 0, 10, 10, -1, -1);
        }
    }

    private static final class Gui1122 extends legacyconnector.v1_12_2.net.minecraft.client.gui.Gui {
        void gradient() {
            drawGradientRect(0, 0, 10, 10, -1, -1);
        }
    }

    private boolean open;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** The state is set first: a change inside a screen draws what it has batched, which needs the graphics driver. */
    private void screenWith(boolean blend, int src, int dst, boolean alphaTest) throws ReflectiveOperationException {
        RenderContext.setBlendFunc(src, dst);
        RenderContext.setBlend(blend);
        RenderContext.setAlphaTest(alphaTest);
        RenderContext.beginGui(Recorder.make());
        open = true;
    }

    /** A switch of the game that remembers its position and tells no driver: a test has none. */
    private static final class Switch extends com.mojang.blaze3d.platform.GlStateManager.BooleanState {
        Switch() {
            super(0);
            enabled = true;
        }

        @Override
        public void setEnabled(boolean on) {
            enabled = on;
        }
    }

    /** As the render thread, the only one that may ask for the shader's colour. The functions are where a flush and a rectangle put them, so no call reaches the driver. */
    private static void drawing(Runnable draw) throws ReflectiveOperationException {
        var field = RenderSystem.class.getDeclaredField("renderThread");
        field.setAccessible(true);
        Object before = field.get(null);
        var depth = com.mojang.blaze3d.platform.GlStateManager.DEPTH;
        var depthMode = depth.mode;
        boolean mask = depth.mask;
        int func = depth.func;
        var blend = com.mojang.blaze3d.platform.GlStateManager.BLEND;
        var blendMode = blend.mode;
        int[] factors = {blend.srcRgb, blend.dstRgb, blend.srcAlpha, blend.dstAlpha};
        org.kylebeep.legacyconnector.Allocated.set(depth, depth.getClass(), "mode", new Switch());
        depth.mask = true;
        depth.func = 515;
        org.kylebeep.legacyconnector.Allocated.set(blend, blend.getClass(), "mode", new Switch());
        blend.srcRgb = 770;
        blend.dstRgb = 771;
        blend.srcAlpha = 1;
        blend.dstAlpha = 0;
        field.set(null, Thread.currentThread());
        try {
            draw.run();
        } finally {
            field.set(null, before);
            org.kylebeep.legacyconnector.Allocated.set(depth, depth.getClass(), "mode", depthMode);
            depth.mask = mask;
            depth.func = func;
            org.kylebeep.legacyconnector.Allocated.set(blend, blend.getClass(), "mode", blendMode);
            blend.srcRgb = factors[0];
            blend.dstRgb = factors[1];
            blend.srcAlpha = factors[2];
            blend.dstAlpha = factors[3];
        }
    }

    @AfterEach
    void close() {
        if (open) RenderContext.end();
        open = false;
        RenderContext.resetState();
    }

    @Test
    void drawRectEndsWithBlendingOff() throws Exception {
        screenWith(true, 770, 771, true);
        drawing(() -> legacyconnector.v1_7_10.net.minecraft.client.gui.Gui.drawRect(0, 0, 10, 10, -1));
        assertFalse(RenderContext.blendEnabled(), "1.7.10");
        RenderContext.setBlend(true);
        drawing(() -> legacyconnector.v1_12_2.net.minecraft.client.gui.Gui.drawRect(0, 0, 10, 10, -1));
        assertFalse(RenderContext.blendEnabled(), "1.12.2");
    }

    @Test
    void drawRectPutsTheUsualBlendFunctionBack() throws Exception {
        screenWith(false, GL11.GL_ONE, GL11.GL_ONE, true);
        drawing(() -> legacyconnector.v1_7_10.net.minecraft.client.gui.Gui.drawRect(0, 0, 10, 10, -1));
        assertEquals(770, RenderContext.blendSrc());
        RenderContext.setBlendFunc(GL11.GL_ONE, GL11.GL_ONE);
        drawing(() -> legacyconnector.v1_12_2.net.minecraft.client.gui.Gui.drawRect(0, 0, 10, 10, -1));
        assertEquals(770, RenderContext.blendSrc());
    }

    @Test
    void theGradientEndsWithBlendingOff() throws Exception {
        screenWith(true, 770, 771, true);
        drawing(() -> new Gui1710().gradient());
        assertFalse(RenderContext.blendEnabled(), "1.7.10");
        RenderContext.setBlend(true);
        drawing(() -> new Gui1122().gradient());
        assertFalse(RenderContext.blendEnabled(), "1.12.2");
    }

    @Test
    void theGradientLeavesTheAlphaTestOn() throws Exception {
        screenWith(false, 770, 771, false);
        drawing(() -> {
            new Gui1710().gradient();
            assertTrue(GL11.glIsEnabled(3008), "1.7.10");
        });
    }

    @Test
    void anUnderlineLeavesTheBlending1122() throws Exception {
        screenWith(true, 770, 771, true);
        var font = new legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer() {
            void underlined() {
                underlineStyle = true;
                strikethroughStyle = true;
                doDraw(6.0F);
            }
        };
        drawing(font::underlined);
        assertTrue(RenderContext.blendEnabled());
    }

    private static final class Screen1710 extends legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreen {
        void raise() {
            zLevel = 100;
        }
    }

    private static final class Screen1122 extends legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen {
    }

    private static final class List1710 extends legacyconnector.v1_7_10.cpw.mods.fml.client.GuiScrollingList {
        List1710() {
            super(null, 10, 10, 0, 10, 0, 10);
        }

        public int getSize() {
            return 0;
        }

        public void elementClicked(int index, boolean doubleClick) {}

        public boolean isSelected(int index) {
            return false;
        }

        public void drawBackground() {}

        public void drawSlot(int a, int b, int c, int d, legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator t) {}

        void gradient() {
            drawGradientRect(0, 0, 10, 10, -1, -1);
        }
    }

    private static void endsWithBlendingOff(String what, Runnable draw) throws ReflectiveOperationException {
        RenderContext.setBlend(true);
        drawing(draw);
        assertFalse(RenderContext.blendEnabled(), what);
    }

    /** What nearly every screen draws first: the originals drew it with drawGradientRect. */
    @Test
    void theDarkBehindAScreenEndsWithBlendingOff() throws Exception {
        screenWith(true, 770, 771, true);
        try (var game = new org.kylebeep.legacyconnector.RunningGame()) {
            game.minecraft.level = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.client.multiplayer.ClientLevel.class);
            endsWithBlendingOff("1.7.10", () -> new Screen1710().drawWorldBackground(0));
            endsWithBlendingOff("1.12.2", () -> new Screen1122().drawWorldBackground(0));
        }
    }

    /** 1.7.10's drawTexturedModalRect draws at 0 here: a panel of a screen that raises its zLevel would vanish behind a background that follows it. */
    @Test
    void theDarkLiesBehindThePanelOfARaisedScreen() throws Exception {
        screenWith(true, 770, 771, true);
        var recorder = (Recorder) RenderContext.gui();
        try (var game = new org.kylebeep.legacyconnector.RunningGame()) {
            game.minecraft.level = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.client.multiplayer.ClientLevel.class);
            drawing(() -> {
                var screen = new Screen1710();
                screen.raise();
                screen.drawWorldBackground(0);
            });
        }
        assertEquals(0, recorder.depth);
    }

    @Test
    void theGradientOfForgesListsEndsWithBlendingOff() throws Exception {
        screenWith(true, 770, 771, true);
        endsWithBlendingOff("1.7.10", () -> new List1710().gradient());
        endsWithBlendingOff("1.12.2", () -> legacyconnector.v1_12_2.net.minecraftforge.fml.client.config.GuiUtils.drawGradientRect(0, 0, 0, 10, 10, -1, -1));
    }
}
