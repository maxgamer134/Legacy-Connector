package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The GL state the scrolling lists of FML (1.7.10) and Forge (1.12.2) leave, whatever a slot or a list without a background had set. */
class ScrollingListState1710Test {
    @BeforeAll
    static void boot() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    private Object threadBefore;

    private static java.lang.reflect.Field renderThread() throws ReflectiveOperationException {
        var field = com.mojang.blaze3d.systems.RenderSystem.class.getDeclaredField("renderThread");
        field.setAccessible(true);
        return field;
    }

    /** The driver's state as the game caches it is what the lists leave, so nothing is asked of a driver. */
    @org.junit.jupiter.api.BeforeEach
    void onTheRenderThread() throws ReflectiveOperationException {
        threadBefore = renderThread().get(null);
        renderThread().set(null, Thread.currentThread());
        var host = com.mojang.blaze3d.platform.GlStateManager.BLEND;
        host.mode.enabled = false;
        host.srcRgb = host.srcAlpha = 770;
        host.dstRgb = host.dstAlpha = 771;
        com.mojang.blaze3d.platform.GlStateManager.DEPTH.mode.enabled = false;
    }

    @AfterEach
    void plain() throws ReflectiveOperationException {
        renderThread().set(null, threadBefore);
        RenderContext.setBlend(false);
        RenderContext.setAlphaTest(true);
        RenderContext.setTexture2d(true);
        RenderContext.setDepthTest(true);
        RenderContext.setBlendFunc(770, 771);
    }

    private static final class Old extends legacyconnector.v1_7_10.cpw.mods.fml.client.GuiScrollingList {
        Old() {
            super(null, 100, 100, 0, 100, 0, 10);
        }

        public int getSize() {
            return 0;
        }

        public void elementClicked(int index, boolean doubleClick) {}

        public boolean isSelected(int index) {
            return false;
        }

        public void drawBackground() {
            drawing();
        }

        public void drawSlot(int index, int right, int top, int height, legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator t) {}
    }

    private static final class Later extends legacyconnector.v1_12_2.net.minecraftforge.fml.client.GuiScrollingList {
        Later() {
            super(null, 100, 100, 0, 100, 0, 10, 100, 100);
        }

        public int getSize() {
            return 0;
        }

        public void elementClicked(int index, boolean doubleClick) {}

        public boolean isSelected(int index) {
            return false;
        }

        public void drawBackground() {
            drawing();
        }

        public void drawSlot(int index, int right, int top, int height, legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator t) {}
    }

    /** What a list's own drawing may leave on. */
    private static void drawing() {
        RenderContext.setBlend(true);
        RenderContext.setAlphaTest(false);
        RenderContext.setTexture2d(false);
        RenderContext.setDepthTest(true);
    }

    private static String state() {
        return "blend " + RenderContext.blendEnabled() + ", alpha test " + RenderContext.fixedFunctionEnabled(3008) + ", texture " + RenderContext.texture2dEnabled()
                + ", depth test " + RenderContext.depthTest();
    }

    @Test
    void theListLeavesItsOwnState1710() {
        RenderContext.setBlendFunc(770, 1);
        new Old().drawScreen(-1, -1, 0.0F);
        assertEquals("blend false, alpha test true, texture true, depth test false", state());
        assertEquals("770 771", RenderContext.blendSrc() + " " + RenderContext.blendDst());
    }

    @Test
    void theListLeavesItsOwnState1122() {
        new Later().drawScreen(-1, -1, 0.0F);
        assertEquals("blend false, alpha test true, texture true, depth test false", state());
    }
}
