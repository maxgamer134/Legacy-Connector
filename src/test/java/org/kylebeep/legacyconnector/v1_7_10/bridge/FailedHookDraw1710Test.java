package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Array;
import java.util.function.Consumer;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix4f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.event.ReflectiveEventBus;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** A coremod's hook that throws while it draws: whatever way the place asks it, the drawing around it goes on as before. */
class FailedHookDraw1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static int calls;

    @SuppressWarnings("unused")
    private static Object hook() {
        calls++;
        Tessellator.mcc$get$instance().setTranslation(-120, 64, 300);
        Tessellator.mcc$get$instance().startDrawingQuads();
        RenderContext.push();
        RenderContext.translate(5, 6, 7);
        throw new IllegalStateException("the hook");
    }

    private static CoremodSites.Site site() throws Exception {
        MethodHandle hook = MethodHandles.lookup().findStatic(FailedHookDraw1710Test.class, "hook", MethodType.methodType(Object.class));
        Class<?> bound = Class.forName(CoremodSites.class.getName() + "$Bound");
        var makeBound = bound.getDeclaredConstructors()[0];
        makeBound.setAccessible(true);
        Object one = makeBound.newInstance("hook", MethodHandles.dropArguments(hook, 0, Object[].class), new int[0], new Class<?>[0], new Object[0], false, null, null, "");
        Object hooks = Array.newInstance(bound, 1);
        Array.set(hooks, 0, one);
        var makeSite = CoremodSites.Site.class.getDeclaredConstructor(String.class, Class[].class, String[].class);
        makeSite.setAccessible(true);
        var site = (CoremodSites.Site) makeSite.newInstance("a place", new Class<?>[0], new String[0]);
        var field = CoremodSites.Site.class.getDeclaredField("hooks");
        field.setAccessible(true);
        field.set(site, hooks);
        return site;
    }

    private static void leavesNothing(Consumer<CoremodSites.Site> asked) throws Exception {
        CoremodSites.Site site = site();
        Tessellator t = Tessellator.mcc$get$instance();
        PoseStack pose = new PoseStack();
        calls = 0;
        RenderContext.guardListeners();
        RenderContext.beginWorld(pose, type -> null, 0, OverlayTexture.NO_OVERLAY);
        try {
            t.setTranslation(1, 2, 3);
            Matrix4f before = new Matrix4f(pose.last().pose());
            asked.accept(site);
            assertEquals(1, calls);
            assertEquals(1, site.failureCount());
            assertEquals("1.0 2.0 3.0", Tessellator.mcc$get$xOffset(t) + " " + Tessellator.mcc$get$yOffset(t) + " " + Tessellator.mcc$get$zOffset(t));
            assertFalse(t.isDrawing);
            assertEquals(before, pose.last().pose());
        } finally {
            RenderContext.end();
            ReflectiveEventBus.drawGuard = null;
            t.mcc$reset();
            t.setTranslation(0, 0, 0);
            RenderContext.resetState();
        }
    }

    @Test
    void askedWhetherItStands() throws Exception {
        leavesNothing(site -> site.stands());
    }

    @Test
    void askedForItsAnswer() throws Exception {
        leavesNothing(site -> site.answer());
    }

    @Test
    void fired() throws Exception {
        leavesNothing(site -> site.fire());
    }
}
