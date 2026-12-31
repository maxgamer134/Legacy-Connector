package org.kylebeep.legacyconnector.core.client;

import com.mojang.blaze3d.platform.Window;
import java.util.ArrayList;
import java.util.List;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWVidMode;

/** What LWJGL 2's {@code Display} remembered of the one window, for the facades of every old version: a mod reads back what it, or another mod, set. */
public final class OldWindow {
    private static volatile String title;
    private static volatile boolean resizable = true;

    private OldWindow() {}

    /** The title a mod set last, null while the window has the game's own. The old games set theirs once at the start and never again. */
    public static String title() {
        return title;
    }

    /** Remembers the title, as LWJGL 2 did even without a window, and answers what it made of it: none is an empty one. */
    public static String title(String set) {
        return title = set == null ? "" : set;
    }

    /** The old games made their window resizable. */
    public static boolean resizable() {
        return resizable;
    }

    public static void resizable(boolean on) {
        resizable = on;
    }

    private static int width = -1, height = -1;
    private static long asked = -1;
    private static boolean resized;

    /** Whether the window's size changed since the frame before the one this was last asked in; the same answer for everyone who asks in one frame. */
    public static synchronized boolean wasResized(long frame, int nowWidth, int nowHeight) {
        if (frame != asked) {
            asked = frame;
            resized = width >= 0 && (width != nowWidth || height != nowHeight);
            width = nowWidth;
            height = nowHeight;
        }
        return resized;
    }

    /** {@code setDisplayMode} of a window that is not full screen: it takes the mode's size. (Full screen, LWJGL 2 switched the monitor: the game's video settings do.) */
    public static void resize(Window window, int toWidth, int toHeight) {
        if (toWidth > 0 && toHeight > 0 && !window.isFullscreen() && (window.getScreenWidth() != toWidth || window.getScreenHeight() != toHeight)) {
            window.setWindowed(toWidth, toHeight);
        }
    }

    /** The modes of the main monitor, each once: width, height, bits, frequency. Empty without a monitor. */
    public static List<int[]> modes() {
        var found = new ArrayList<int[]>();
        var seen = new java.util.HashSet<List<Integer>>();
        long monitor = GLFW.glfwGetPrimaryMonitor();
        GLFWVidMode.Buffer modes = monitor == 0L ? null : GLFW.glfwGetVideoModes(monitor);
        if (modes == null) return found;
        for (GLFWVidMode m : modes) {
            int bits = m.redBits() + m.greenBits() + m.blueBits();
            if (seen.add(List.of(m.width(), m.height(), bits, m.refreshRate()))) found.add(new int[] {m.width(), m.height(), bits, m.refreshRate()});
        }
        return found;
    }
}
