package legacyconnector.v1_12_2.org.lwjgl.opengl;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWVidMode;

/**
 * LWJGL 2's window facade over the modern client's GLFW window. The window is created and owned by the game, so
 * lifecycle calls (create, destroy, update, sync) are accepted and do nothing; every query reads the real window.
 */
public class Display {
    private Display() {
    }

    private static Window window() {
        try {
            return Minecraft.getInstance().getWindow();
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    public static void create() {
    }

    /** The window is there already, with the pixels the game chose. (LWJGL 2 refused to make a second one; a mod asks where the game made its first.) */
    public static void create(PixelFormat pixelFormat) throws legacyconnector.v1_12_2.org.lwjgl.LWJGLException {
        create(pixelFormat, (Drawable) null);
    }

    public static void create(PixelFormat pixelFormat, Drawable sharedDrawable) throws legacyconnector.v1_12_2.org.lwjgl.LWJGLException {
        if (pixelFormat == null) throw new NullPointerException("pixel_format cannot be null");
    }

    /** Puts the game's window into an AWT canvas, which a GLFW window cannot be: refused with LWJGL 2's own exception. Null leaves the window as it is. */
    public static void setParent(java.awt.Canvas parent) throws legacyconnector.v1_12_2.org.lwjgl.LWJGLException {
        if (parent != null) throw new legacyconnector.v1_12_2.org.lwjgl.LWJGLException("The game's window cannot be put into a canvas");
    }

    /**
     * Sets the window icon from square RGBA images (LWJGL 2 took 16x16, 32x32 and 128x128); answers how many were used.
     * The pixels are copied, and GLFW is called on the main thread.
     */
    public static int setIcon(java.nio.ByteBuffer[] icons) {
        Window w = window();
        if (w == null || icons == null || icons.length == 0) return 0;
        java.util.List<java.nio.ByteBuffer> pixels = new java.util.ArrayList<>();
        java.util.List<Integer> sizes = new java.util.ArrayList<>();
        for (java.nio.ByteBuffer icon : icons) {
            if (icon == null) continue;
            int size = (int) Math.sqrt(icon.remaining() / 4.0);
            if (size <= 0 || size * size * 4 > icon.remaining()) continue;
            java.nio.ByteBuffer copy = org.lwjgl.system.MemoryUtil.memAlloc(size * size * 4);
            java.nio.ByteBuffer src = icon.duplicate();
            src.limit(src.position() + size * size * 4);
            copy.put(src).flip();
            pixels.add(copy);
            sizes.add(size);
        }
        if (pixels.isEmpty()) return 0;
        Runnable apply = () -> {
            try (org.lwjgl.glfw.GLFWImage.Buffer images = org.lwjgl.glfw.GLFWImage.malloc(pixels.size())) {
                for (int i = 0; i < pixels.size(); i++) images.position(i).width(sizes.get(i)).height(sizes.get(i)).pixels(pixels.get(i));
                images.position(0);
                GLFW.glfwSetWindowIcon(w.getWindow(), images);
            } catch (RuntimeException e) {
                // platforms without window icons (macOS, Wayland) refuse it; LWJGL 2 ignored it there too
            } finally {
                for (java.nio.ByteBuffer b : pixels) org.lwjgl.system.MemoryUtil.memFree(b);
            }
        };
        if (com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) apply.run();
        else Minecraft.getInstance().execute(apply);
        return pixels.size();
    }

    /** The window has the version and profile the game asked for. */
    public static void create(PixelFormat pixelFormat, ContextAttribs attribs) throws legacyconnector.v1_12_2.org.lwjgl.LWJGLException {
        create(pixelFormat, null, attribs);
    }

    public static void create(PixelFormat pixelFormat, Drawable sharedDrawable, ContextAttribs attribs) throws legacyconnector.v1_12_2.org.lwjgl.LWJGLException {
        if (pixelFormat == null) throw new NullPointerException("pixel_format cannot be null");
    }

    public static void destroy() {
    }

    /**
     * GLFW window calls must run on the thread that owns the window (macOS aborts the whole process with "NSWindow geometry should only be
     * modified on the main thread" otherwise): legacy mods call {@code Display.setTitle} and friends from the mod loading threads, so they are
     * queued onto the game's render thread unless the caller already is that thread.
     */
    private static void onMainThread(Runnable action) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.isSameThread()) action.run();
        else mc.execute(action);
    }

    public static void update() {
    }

    public static void update(boolean processMessages) {
    }

    public static void processMessages() {
    }

    public static void sync(int fps) {
    }

    public static void swapBuffers() {
    }

    /** The AWT canvas the game is drawn into: none, the game has a window of its own (as it had in 1.12.2 without a launcher's applet frame). */
    public static java.awt.Canvas getParent() {
        return null;
    }

    public static boolean isCreated() {
        return window() != null;
    }

    public static boolean isActive() {
        Window w = window();
        return w != null && GLFW.glfwGetWindowAttrib(w.getWindow(), GLFW.GLFW_FOCUSED) != 0;
    }

    public static boolean isVisible() {
        Window w = window();
        return w != null && GLFW.glfwGetWindowAttrib(w.getWindow(), GLFW.GLFW_ICONIFIED) == 0;
    }

    public static boolean isDirty() {
        return false;
    }

    public static boolean isCurrent() {
        return com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread();
    }

    public static void makeCurrent() {
    }

    public static void releaseContext() {
    }

    public static boolean isCloseRequested() {
        Window w = window();
        return w != null && GLFW.glfwWindowShouldClose(w.getWindow());
    }

    public static int getWidth() {
        Window w = window();
        return w == null ? 854 : w.getScreenWidth();
    }

    public static int getHeight() {
        Window w = window();
        return w == null ? 480 : w.getScreenHeight();
    }

    public static int getX() {
        Window w = window();
        if (w == null) return 0;
        int[] x = new int[1];
        GLFW.glfwGetWindowPos(w.getWindow(), x, new int[1]);
        return x[0];
    }

    public static int getY() {
        Window w = window();
        if (w == null) return 0;
        int[] y = new int[1];
        GLFW.glfwGetWindowPos(w.getWindow(), new int[1], y);
        return y[0];
    }

    public static float getPixelScaleFactor() {
        Window w = window();
        return w == null || w.getScreenWidth() == 0 ? 1.0F : (float) w.getWidth() / w.getScreenWidth();
    }

    public static boolean isFullscreen() {
        Window w = window();
        return w != null && w.isFullscreen();
    }

    public static void setFullscreen(boolean fullscreen) {
        Window w = window();
        if (w != null) onMainThread(() -> {
            if (w.isFullscreen() != fullscreen) w.toggleFullScreen();
        });
    }

    /** The title set last; before that the one the old game gave its window. */
    public static String getTitle() {
        String set = org.kylebeep.legacyconnector.core.client.OldWindow.title();
        return set == null ? "Minecraft 1.12.2" : set;
    }

    public static void setTitle(String title) {
        String set = org.kylebeep.legacyconnector.core.client.OldWindow.title(title);
        Window w = window();
        if (w != null) onMainThread(() -> w.setTitle(set));
    }

    public static void setVSyncEnabled(boolean enabled) {
        Window w = window();
        if (w != null) w.updateVsync(enabled);
    }

    public static boolean isResizable() {
        return org.kylebeep.legacyconnector.core.client.OldWindow.resizable();
    }

    public static void setResizable(boolean resizable) {
        org.kylebeep.legacyconnector.core.client.OldWindow.resizable(resizable);
        Window w = window();
        if (w != null) onMainThread(() -> GLFW.glfwSetWindowAttrib(w.getWindow(), GLFW.GLFW_RESIZABLE, resizable ? 1 : 0));
    }

    public static boolean wasResized() {
        Window w = window();
        return w != null && org.kylebeep.legacyconnector.core.client.OldWindow.wasResized(org.kylebeep.legacyconnector.v1_7_10.client.KeptDraw.frame(), w.getScreenWidth(), w.getScreenHeight());
    }

    public static void setLocation(int x, int y) {
        Window w = window();
        if (w != null && !w.isFullscreen()) onMainThread(() -> GLFW.glfwSetWindowPos(w.getWindow(), x, y));
    }

    public static DisplayMode getDisplayMode() {
        return new DisplayMode(getWidth(), getHeight(), 32, 60);
    }

    /** The window takes the size of the mode. */
    public static void setDisplayMode(DisplayMode mode) {
        if (mode == null) throw new NullPointerException("mode must be non-null");
        Window w = window();
        if (w != null) onMainThread(() -> org.kylebeep.legacyconnector.core.client.OldWindow.resize(w, mode.getWidth(), mode.getHeight()));
    }

    public static DisplayMode getDesktopDisplayMode() {
        try {
            GLFWVidMode mode = GLFW.glfwGetVideoMode(GLFW.glfwGetPrimaryMonitor());
            if (mode != null) return new DisplayMode(mode.width(), mode.height(), mode.redBits() + mode.greenBits() + mode.blueBits(), mode.refreshRate());
        } catch (RuntimeException | LinkageError e) {
            // fall through to the window size
        }
        return getDisplayMode();
    }

    public static DisplayMode[] getAvailableDisplayModes() {
        try {
            var modes = org.kylebeep.legacyconnector.core.client.OldWindow.modes();
            if (!modes.isEmpty()) return modes.stream().map(m -> new DisplayMode(m[0], m[1], m[2], m[3])).toArray(DisplayMode[]::new);
        } catch (RuntimeException | LinkageError e) {
            // fall through to the desktop's
        }
        return new DisplayMode[] {getDesktopDisplayMode()};
    }

    public static String getAdapter() {
        return "Generic";
    }

    public static String getVersion() {
        return "1.21.1";
    }

    /** The window's context. It belongs to the game's render thread for good: a mod can ask for it, but not move it to another thread. */
    private static final Drawable WINDOW = new Drawable() {
        @Override
        public boolean isCurrent() {
            return com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread();
        }

        @Override
        public void makeCurrent() throws legacyconnector.v1_12_2.org.lwjgl.LWJGLException {
            if (!isCurrent()) throw new legacyconnector.v1_12_2.org.lwjgl.LWJGLException("The game's render thread holds the OpenGL context");
        }

        @Override
        public void releaseContext() {
        }

        @Override
        public void destroy() {
        }
    };

    public static Drawable getDrawable() {
        return WINDOW;
    }
}
