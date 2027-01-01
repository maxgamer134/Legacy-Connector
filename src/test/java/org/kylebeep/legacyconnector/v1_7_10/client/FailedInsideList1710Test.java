package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.EventBus;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.event.ReflectiveEventBus;

/** An old renderer that throws between glNewList and glEndList: what is drawn after it goes on the screen, not into its open list. */
class FailedInsideList1710Test {
    private final PoseStack pose = new PoseStack();

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    void clean() {
        RenderContext.resetState();
    }

    @AfterEach
    void nothingIsLeft() {
        while (DisplayLists.recording()) DisplayLists.end();
        while (RenderContext.active()) RenderContext.end();
        ReflectiveEventBus.drawGuard = null;
        RenderContext.resetState();
    }

    private void begin() {
        RenderContext.beginWorld(pose, type -> null, 0, OverlayTexture.NO_OVERLAY);
    }

    private static void breakDown(int list) {
        GL11.glNewList(list, DisplayLists.GL_COMPILE);
        GL11.glTranslatef(5, 6, 7);
        throw new IllegalStateException("the renderer");
    }

    private void failingFrame(int list) {
        begin();
        try {
            breakDown(list);
        } catch (IllegalStateException e) {
            RenderContext.failed();
        } finally {
            RenderContext.end();
        }
    }

    /** Whether a GL call reaches the matrix now, and is not kept in a list. */
    private boolean arrives() {
        float before = pose.last().pose().m30();
        GL11.glTranslatef(3, 0, 0);
        return pose.last().pose().m30() == before + 3;
    }

    @Test
    void whatIsDrawnAfterwardsArrives() {
        int list = DisplayLists.generate(1);
        failingFrame(list);
        assertFalse(DisplayLists.recording());
        assertFalse(DisplayLists.exists(list), "a list half made is not kept");
        begin();
        assertTrue(arrives());
    }

    @Test
    void theNextListIsMadeAsUsual() {
        failingFrame(DisplayLists.generate(1));
        int list = DisplayLists.generate(1);
        begin();
        GL11.glNewList(list, DisplayLists.GL_COMPILE);
        GL11.glTranslatef(2, 0, 0);
        GL11.glEndList();
        assertFalse(DisplayLists.recording());
        float before = pose.last().pose().m30();
        GL11.glCallList(list);
        assertEquals(before + 2, pose.last().pose().m30());
    }

    /** A list somebody else has open around the failed renderer is his: it goes on, and holds what he draws after the failure. */
    @Test
    void theListAroundItGoesOn() {
        begin();
        int list = DisplayLists.generate(1);
        GL11.glNewList(list, DisplayLists.GL_COMPILE);
        var mark = RenderContext.mark();
        try {
            throw new IllegalStateException("the renderer");
        } catch (IllegalStateException e) {
            RenderContext.back(mark);
        }
        assertTrue(DisplayLists.recording());
        GL11.glTranslatef(2, 0, 0);
        GL11.glEndList();
        assertTrue(DisplayLists.exists(list));
        float before = pose.last().pose().m30();
        GL11.glCallList(list);
        assertEquals(before + 2, pose.last().pose().m30());
    }

    public static class Drawn extends Event {}

    public static class Failing {
        @SubscribeEvent
        public void on(Drawn e) {
            breakDown(DisplayLists.generate(1));
        }
    }

    private static void post() {
        RenderContext.guardListeners();
        EventBus bus = new EventBus();
        bus.register(new Failing());
        bus.post(new Drawn());
    }

    @Test
    void aHandlerInAFrame() {
        begin();
        post();
        assertFalse(DisplayLists.recording());
        assertTrue(arrives());
    }

    @Test
    void aHandlerOutsideEveryFrame() {
        post();
        assertFalse(DisplayLists.recording());
        begin();
        assertTrue(arrives());
    }
}
