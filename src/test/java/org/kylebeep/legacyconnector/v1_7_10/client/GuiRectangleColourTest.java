package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The colour a rectangle of the old {@code Gui} class ends up with. 1.7.10 and 1.12.2 gave drawRect a colour of its own and drew a textured rectangle
 * in the current colour alone when GL_TEXTURE_2D was off; both switched the texture on again after drawRect and drawGradientRect.
 */
class GuiRectangleColourTest {
    /** Notes each rectangle with the shader colour it is really drawn with: the one set when the batch is flushed. */
    private static final class Recorder extends GuiGraphics {
        private List<Integer> waiting;
        List<String> drawn;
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
        }

        /** As with a mod that collects what the HUD draws: the text waits for the next flush. */
        @Override
        public int drawString(net.minecraft.client.gui.Font font, String text, int x, int y, int color, boolean shadow) {
            waiting.add(color);
            return 0;
        }

        /** 1.12.2's text goes here: its positions are fractions. */
        @Override
        public int drawString(net.minecraft.client.gui.Font font, String text, float x, float y, int color, boolean shadow) {
            waiting.add(color);
            return 0;
        }

        @Override
        public void blit(ResourceLocation texture, int x, int y, int u, int v, int width, int height) {
            float[] c = RenderSystem.getShaderColor();
            drawn.add(String.format("picture %02x%02x%02x%02x", Math.round(c[3] * 255), Math.round(c[0] * 255), Math.round(c[1] * 255), Math.round(c[2] * 255)));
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

    private static final class Gui1122 extends legacyconnector.v1_12_2.net.minecraft.client.gui.Gui {
        void gradient(int color) {
            drawGradientRect(0, 0, 10, 10, color, color);
        }
    }

    private static final class Gui1710 extends legacyconnector.v1_7_10.net.minecraft.client.gui.Gui {
        void gradient(int color) {
            drawGradientRect(0, 0, 10, 10, color, color);
        }
    }

    private Object threadBefore;
    private Recorder gui;

    /** A switch of the graphics driver that only notes its setting: a test has no driver, and a call to one ends the whole test run. */
    private static final class NotedSwitch extends com.mojang.blaze3d.platform.GlStateManager.BooleanState {
        NotedSwitch() {
            super(0);
        }

        @Override
        public void setEnabled(boolean on) {
            enabled = on;
        }
    }

    private Object blendSwitch, depthSwitch;

    private static Object replaceSwitch(Object state, Object by) throws ReflectiveOperationException {
        var mode = state.getClass().getDeclaredField("mode");
        mode.setAccessible(true);
        Object before = mode.get(state);
        mode.set(state, by);
        return before;
    }

    /** The driver's blending and depth test are noted only; their functions stand at the values the old screens set, so that nothing asks for a change. */
    private void withoutADriver() throws ReflectiveOperationException {
        var blend = com.mojang.blaze3d.platform.GlStateManager.BLEND;
        var depth = com.mojang.blaze3d.platform.GlStateManager.DEPTH;
        blendSwitch = replaceSwitch(blend, new NotedSwitch());
        depthSwitch = replaceSwitch(depth, new NotedSwitch());
        blend.srcRgb = 770;
        blend.dstRgb = 771;
        blend.srcAlpha = 1;
        blend.dstAlpha = 0;
        depth.func = 515;
    }

    private void driverAsBefore() throws ReflectiveOperationException {
        var blend = com.mojang.blaze3d.platform.GlStateManager.BLEND;
        var depth = com.mojang.blaze3d.platform.GlStateManager.DEPTH;
        replaceSwitch(blend, blendSwitch);
        replaceSwitch(depth, depthSwitch);
        blend.srcRgb = 1;
        blend.dstRgb = 0;
        depth.func = 513;
    }

    private static java.lang.reflect.Field renderThread() throws ReflectiveOperationException {
        var field = RenderSystem.class.getDeclaredField("renderThread");
        field.setAccessible(true);
        return field;
    }

    @BeforeEach
    void openAScreen() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
        withoutADriver();
        threadBefore = renderThread().get(null);
        renderThread().set(null, Thread.currentThread());
        gui = Recorder.make();
        RenderContext.beginGui(gui);
    }

    @AfterEach
    void closeIt() throws ReflectiveOperationException {
        if (DisplayLists.recording()) GL11.glEndList(); // a list a failed test left open
        if (gui != null) {
            RenderContext.color(1, 1, 1, 1);
            RenderContext.setTexture2d(true);
            gui.closing = true;
        }
        renderThread().set(null, threadBefore); // on the render thread the end of a screen talks to the graphics driver
        if (gui != null) RenderContext.end();
        driverAsBefore();
    }

    @Test
    void aFlatRectangleHasTheCurrentColourOnce1710() {
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 0.2F);
        RenderContext.mcc$fill(gui, 0, 0, 10, 10, RenderContext.argb()); // drawTexturedModalRect with the texture off, after its call to the driver
        gui.flush();
        assertEquals(List.of("alpha 51 red 255"), gui.drawn);
        assertArrayEquals(new float[] {1, 1, 1, 0.2F}, RenderSystem.getShaderColor(), "the mod's colour stays set");
    }

    /** A key list: a translucent black box, the line on it in white, the box of the next line (#151). */
    @Test
    void aTextKeepsItsColourWhenTheNextThingIsDrawn() {
        for (int line = 0; line < 2; line++) {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glColor4f(0.0F, 0.0F, 0.0F, 0.2F);
            RenderContext.mcc$fill(gui, 0, 0, 10, 10, RenderContext.argb());
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            RenderContext.mcc$drawString(gui, null, "line", 0, 0, 0xFFFFFFFF, false);
        }
        assertEquals(List.of("alpha 51 red 0", "alpha 255 red 255", "alpha 51 red 0", "alpha 255 red 255"), gui.drawn);
    }

    @Test
    void aRectangleKeepsItsColourWhenTheColourChangesAfterIt() {
        RenderContext.mcc$fill(gui, 0, 0, 10, 10, 0xFFFF0000);
        GL11.glColor4f(0.0F, 0.0F, 0.0F, 0.2F);
        gui.flush();
        assertEquals(List.of("alpha 255 red 255"), gui.drawn);
    }

    private static final class Font1122 extends legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer {
        void line(String text, int color) {
            drawString(text, 0, 0, color, false);
        }
    }

    private static void line1710(String text, int color) {
        new legacyconnector.v1_7_10.net.minecraft.client.gui.FontRenderer().drawString(text, 0, 0, color, false);
    }

    /** The old fonts and drawRect set glColor and left it: a picture without a colour of its own has the last text's. */
    @Test
    void aPictureAfterATextHasTheTextsColour() {
        GL11.glColor4f(0.5F, 0.5F, 0.5F, 1.0F);
        line1710("a", 0x404040);
        new Gui1710().drawTexturedModalRect(0, 0, 0, 0, 10, 10);
        line1710("a\u00a7cb", 0x404040);
        new Gui1710().drawTexturedModalRect(0, 0, 0, 0, 10, 10);
        line1710("a\u00a7cb\u00a7r", 0x80FFFFFF);
        new Gui1710().drawTexturedModalRect(0, 0, 0, 0, 10, 10);
        legacyconnector.v1_7_10.net.minecraft.client.gui.Gui.drawRect(0, 0, 10, 10, 0x80102030);
        new Gui1710().drawTexturedModalRect(0, 0, 0, 0, 10, 10);
        assertEquals(List.of("picture ff404040", "picture ffff5555", "picture 80ffffff", "picture 80102030"), pictures(), "1.7.10");
        gui.drawn.clear();
        GlStateManager.color(0.5F, 0.5F, 0.5F, 1.0F);
        new Font1122().line("a", 0x404040);
        new Gui1122().drawTexturedModalRect(0, 0, 0, 0, 10, 10);
        new Font1122().line("a\u00a7cb", 0x404040);
        new Gui1122().drawTexturedModalRect(0, 0, 0, 0, 10, 10);
        legacyconnector.v1_12_2.net.minecraft.client.gui.Gui.drawRect(0, 0, 10, 10, 0x80102030);
        new Gui1122().drawTexturedModalRect(0, 0, 0, 0, 10, 10);
        assertEquals(List.of("picture ff404040", "picture ffff5555", "picture 80102030"), pictures(), "1.12.2");
    }

    /** What the modern game draws for the old one (an item, its count) had colours of its own: it does not take the text's. */
    @Test
    void onlyAPictureTakesTheColourLeftBehind() {
        line1710("a", 0x404040);
        assertArrayEquals(new float[] {1, 1, 1, 1}, RenderSystem.getShaderColor());
        gui.drawString(null, "5", 0, 0, 0xFFFFFFFF, false);
        gui.flush();
        assertEquals("alpha 255 red 255", gui.drawn.getLast());
    }

    private List<String> pictures() {
        return gui.drawn.stream().filter(s -> s.startsWith("picture")).toList();
    }

    /** No old font switched blending on, and drawRect leaves it off: a half transparent text after one was solid. */
    @Test
    void aTextIsSolidWhileBlendingIsOff() {
        line1710("a", 0x80FFFFFF);
        legacyconnector.v1_7_10.net.minecraft.client.gui.Gui.drawRect(0, 0, 10, 10, -1);
        line1710("a", 0x80FFFFFF);
        line1710("a", 0x19FFFFFF); // the alpha test's own: 25 of 255 is not above 0.1
        new Font1122().line("a", 0x80FFFFFF);
        GL11.glEnable(GL11.GL_BLEND);
        line1710("a", 0x80FFFFFF);
        new Font1122().line("a", 0x80FFFFFF);
        assertEquals(List.of("alpha 128 red 255", "alpha 255 red 255", "alpha 255 red 255", "alpha 25 red 255", "alpha 255 red 255",
                "alpha 128 red 255", "alpha 128 red 255"), gui.drawn);
    }

    /** A list held the letters and corners themselves: it draws nothing while it is compiled and everything with each call, and leaves the text's colour. */
    @Test
    void aListKeepsTextRectanglesAndPictures() {
        for (boolean newer : new boolean[] {false, true}) {
            int list = GL11.glGenLists(1);
            GL11.glNewList(list, GL11.GL_COMPILE);
            if (newer) {
                legacyconnector.v1_12_2.net.minecraft.client.gui.Gui.drawRect(0, 0, 10, 10, 0xFF102030);
                new Font1122().line("a", 0xFF804020);
                new Gui1122().drawTexturedModalRect(0, 0, 0, 0, 10, 10);
            } else {
                legacyconnector.v1_7_10.net.minecraft.client.gui.Gui.drawRect(0, 0, 10, 10, 0xFF102030);
                line1710("a", 0xFF804020);
                new Gui1710().drawTexturedModalRect(0, 0, 0, 0, 10, 10);
            }
            GL11.glEndList();
            gui.flush();
            assertEquals(List.of(), gui.drawn, "nothing while it is compiled");
            GL11.glCallList(list);
            GL11.glCallList(list);
            gui.flush();
            List<String> once = List.of("alpha 255 red 16", "alpha 255 red 128", "picture ff804020");
            assertEquals(java.util.stream.Stream.concat(once.stream(), once.stream()).toList(), gui.drawn, newer ? "1.12.2" : "1.7.10");
            gui.drawn.clear();
            GL11.glDeleteLists(list, 1);
        }
    }

    /** GL_COMPILE_AND_EXECUTE: drawn now and with each call, the colour it leaves kept once. */
    @Test
    void aListThatAlsoDrawsDrawsOnceEachTime() {
        int list = GL11.glGenLists(1);
        GL11.glNewList(list, GL11.GL_COMPILE_AND_EXECUTE);
        line1710("a", 0xFF804020);
        GL11.glEndList();
        gui.flush();
        assertEquals(List.of("alpha 255 red 128"), gui.drawn);
        GL11.glCallList(list);
        gui.flush();
        assertEquals(List.of("alpha 255 red 128", "alpha 255 red 128"), gui.drawn);
    }

    /** 1.7.10 and 1.12.2 took an unknown code for white and ended the styles with it. */
    @Test
    void anUnknownCodeIsWhite() {
        assertEquals("\u00a7fa\u00a7Cb\u00a7lc\u00a7", org.kylebeep.legacyconnector.core.LegacyText.knownCodes("\u00a7xa\u00a7Cb\u00a7lc\u00a7"));
        line1710("\u00a7xa", 0x404040);
        new Gui1710().drawTexturedModalRect(0, 0, 0, 0, 10, 10);
        assertEquals(List.of("picture ffffffff"), pictures());
    }

    /** 1.12.2 drew each letter in the GL colour: one a mod's font sets in its own renderChar is the letter's. */
    @Test
    void aModsFontColoursEachLetterWithGlColor() {
        new legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer() {
            @Override
            public float renderChar(char ch, boolean italic) {
                GlStateManager.color(ch == 'a' ? 1.0F : 0.5F, 0.0F, 0.0F, 1.0F);
                return super.renderChar(ch, italic);
            }
        }.drawString("ab", 0, 0, 0x0000FF);
        assertEquals(List.of("alpha 255 red 255", "alpha 255 red 128"), gui.drawn);
    }

    @Test
    void aFlatRectangleHasTheCurrentColourOnce1122() {
        GlStateManager.disableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 0.2F);
        new Gui1122().drawTexturedModalRect(0, 0, 0, 0, 10, 10);
        new Gui1122().drawTexturedModalRect(0.5F, 0.5F, 0, 0, 10, 10);
        gui.flush();
        assertEquals(List.of("alpha 51 red 255", "alpha 51 red 255"), gui.drawn);
    }

    @Test
    void aColourLeftBehindDoesNotReachDrawRect1122() {
        GlStateManager.color(0.5F, 1.0F, 1.0F, 0.5F);
        legacyconnector.v1_12_2.net.minecraft.client.gui.Gui.drawRect(0, 0, 10, 10, 0x80FF0000);
        new Gui1122().gradient(0x80FF0000);
        gui.flush();
        assertEquals(List.of("alpha 128 red 255", "alpha 128 red 255"), gui.drawn);
    }

    /** Blending on with an adding function and the alpha test off, in the layer's own record: the driver's already has what the rectangle leaves. */
    private static void anAddingEffect() {
        var host = com.mojang.blaze3d.platform.GlStateManager.BLEND;
        host.mode.enabled = false;
        host.srcRgb = 770;
        host.dstRgb = 771;
        host.srcAlpha = 1;
        host.dstAlpha = 0;
        RenderContext.setBlendFunc(770, 1);
        RenderContext.setBlend(true);
        RenderContext.setAlphaTest(false);
    }

    /** A screen's flush puts the blending back in the driver, which a test has none of; the state left behind is the same without one. */
    private void withoutAScreen() throws ReflectiveOperationException {
        gui.closing = true;
        renderThread().set(null, threadBefore);
        RenderContext.end();
        gui = null;
        renderThread().set(null, Thread.currentThread());
    }

    private static String blend() {
        return RenderContext.blendEnabled() + " " + RenderContext.blendSrc() + " " + RenderContext.blendDst();
    }

    /** Both old games ended a rectangle with blending off and the plain function set; the gradient switched the alpha test on again as well. */
    @Test
    void aRectangleLeavesTheBlendingOff() throws ReflectiveOperationException {
        withoutAScreen();
        anAddingEffect();
        legacyconnector.v1_12_2.net.minecraft.client.gui.Gui.drawRect(0, 0, 10, 10, -1);
        assertEquals("false 770 771", blend(), "1.12.2 drawRect");
        anAddingEffect();
        new Gui1122().gradient(-1);
        assertEquals("false 770 771", blend(), "1.12.2 drawGradientRect");
        assertTrue(RenderContext.fixedFunctionEnabled(3008), "1.12.2 drawGradientRect, alpha test");
        anAddingEffect();
        legacyconnector.v1_12_2.net.minecraftforge.fml.client.config.GuiUtils.drawGradientRect(0, 0, 0, 10, 10, -1, -1);
        assertEquals("false 770 771", blend(), "1.12.2 GuiUtils");
        assertTrue(RenderContext.fixedFunctionEnabled(3008), "1.12.2 GuiUtils, alpha test");
        anAddingEffect();
        legacyconnector.v1_7_10.net.minecraft.client.gui.Gui.drawRect(0, 0, 10, 10, -1);
        assertEquals("false 770 771", blend(), "1.7.10 drawRect");
        anAddingEffect();
        new Gui1710().gradient(-1);
        assertEquals("false 770 771", blend(), "1.7.10 drawGradientRect");
        assertTrue(RenderContext.fixedFunctionEnabled(3008), "1.7.10 drawGradientRect, alpha test");
    }

    /** drawString switched the alpha test on before it looked at the text, through a method a mod's font may have changed. */
    @Test
    void aTextLeavesTheAlphaTestOn() throws ReflectiveOperationException {
        withoutAScreen();
        int[] asked = {0, 0};
        RenderContext.setAlphaTest(false);
        new legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer() {
            public void enableAlpha() {
                asked[0]++;
                RenderContext.setAlphaTest(true);
            }
        }.drawString(null, 0, 0, -1);
        assertTrue(RenderContext.fixedFunctionEnabled(3008), "1.12.2");
        RenderContext.setAlphaTest(false);
        new legacyconnector.v1_7_10.net.minecraft.client.gui.FontRenderer() {
            @Override
            public void enableAlpha() {
                asked[1]++;
                super.enableAlpha();
            }
        }.drawString(null, 0, 0, -1);
        assertTrue(RenderContext.fixedFunctionEnabled(3008), "1.7.10");
        assertArrayEquals(new int[] {1, 1}, asked);
    }

    @Test
    void theTextureIsOnAgainAfterwards() {
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        legacyconnector.v1_7_10.net.minecraft.client.gui.Gui.drawRect(0, 0, 10, 10, -1);
        assertTrue(RenderContext.texture2dEnabled(), "1.7.10 drawRect");
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        new Gui1710().gradient(-1);
        assertTrue(RenderContext.texture2dEnabled(), "1.7.10 drawGradientRect");
        GlStateManager.disableTexture2D();
        legacyconnector.v1_12_2.net.minecraft.client.gui.Gui.drawRect(0, 0, 10, 10, -1);
        assertTrue(RenderContext.texture2dEnabled(), "1.12.2 drawRect");
        GlStateManager.disableTexture2D();
        new Gui1122().gradient(-1);
        assertTrue(RenderContext.texture2dEnabled(), "1.12.2 drawGradientRect");
    }
}
