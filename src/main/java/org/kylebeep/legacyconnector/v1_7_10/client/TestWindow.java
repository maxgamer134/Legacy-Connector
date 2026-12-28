package org.kylebeep.legacyconnector.v1_7_10.client;

import net.minecraft.client.Minecraft;
import org.kylebeep.legacyconnector.core.flags.Flags;

/**
 * Unattended test clients (the screenshot test and the client self test) run on the developer's desktop: their window is
 * hidden and never captures the mouse, unless {@code -Dlegacyconnector.testWindow=visible}. The game still renders into
 * its main render target, which is what screenshots read, so a hidden window loses nothing.
 */
public final class TestWindow {
    private TestWindow() {}

    /** A test client that must stay out of the user's way. */
    public static boolean hidden() {
        if (Flags.SCREENSHOT_TEST.get() == null && Flags.CLIENT_SELF_TEST.get() == null) return false;
        return !"visible".equalsIgnoreCase(Flags.TEST_WINDOW.get("hidden"));
    }

    private static boolean registered;

    /** Keeps a test client's window hidden from the first client tick on (called by the test entry points). */
    public static synchronized void register() {
        if (registered || !hidden()) return;
        registered = true;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Pre e) -> hide(Minecraft.getInstance()));
    }

    /** Hides the window and releases the mouse (call on the render thread; again whenever something showed it). */
    public static void hide(Minecraft mc) {
        if (!hidden()) return;
        long window = mc.getWindow().handle();
        if (org.lwjgl.glfw.GLFW.glfwGetWindowAttrib(window, org.lwjgl.glfw.GLFW.GLFW_VISIBLE) != 0) org.lwjgl.glfw.GLFW.glfwHideWindow(window);
        if (mc.mouseHandler.isMouseGrabbed()) mc.mouseHandler.releaseMouse();
    }
}
