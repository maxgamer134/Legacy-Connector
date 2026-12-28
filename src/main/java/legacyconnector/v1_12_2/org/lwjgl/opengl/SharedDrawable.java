package legacyconnector.v1_12_2.org.lwjgl.opengl;

import legacyconnector.v1_12_2.org.lwjgl.LWJGLException;
import org.lwjgl.glfw.GLFW;

/**
 * LWJGL 2's {@code SharedDrawable} (not in LWJGL 3): a second OpenGL context that sees the textures and buffers of the first, for a thread that loads in the
 * background. Here a hidden window that shares with the game's. It is made on the render thread, as GLFW asks. The render thread itself keeps the game's
 * context whatever a mod makes current there: it sees the same objects, and the game could not draw with the other one.
 */
public final class SharedDrawable implements Drawable {
    private long window;

    public SharedDrawable(Drawable drawable) throws LWJGLException {
        if (drawable == null) throw new LWJGLException("No drawable to share with");
        if (!com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) throw new LWJGLException("A shared context can only be made on the render thread");
        long game;
        try {
            game = net.minecraft.client.Minecraft.getInstance().getWindow().handle();
        } catch (RuntimeException | LinkageError e) {
            throw new LWJGLException("There is no window to share with", e);
        }
        GLFW.glfwDefaultWindowHints();
        try {
            GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
            for (int same : new int[] {GLFW.GLFW_CLIENT_API, GLFW.GLFW_CONTEXT_CREATION_API, GLFW.GLFW_CONTEXT_VERSION_MAJOR, GLFW.GLFW_CONTEXT_VERSION_MINOR,
                    GLFW.GLFW_OPENGL_PROFILE, GLFW.GLFW_OPENGL_FORWARD_COMPAT}) {
                GLFW.glfwWindowHint(same, GLFW.glfwGetWindowAttrib(game, same));
            }
            window = GLFW.glfwCreateWindow(1, 1, "", 0L, game);
        } finally {
            GLFW.glfwDefaultWindowHints();
        }
        if (window == 0L) throw new LWJGLException("Could not make a shared OpenGL context");
    }

    private long window() throws LWJGLException {
        if (window == 0L) throw new LWJGLException("The shared context is destroyed");
        return window;
    }

    @Override
    public boolean isCurrent() throws LWJGLException {
        return GLFW.glfwGetCurrentContext() == window();
    }

    @Override
    public void makeCurrent() throws LWJGLException {
        long own = window();
        if (com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) return;
        GLFW.glfwMakeContextCurrent(own);
        if (GLFW.glfwGetCurrentContext() != own) throw new LWJGLException("The shared context is in use by another thread");
        org.lwjgl.opengl.GL.createCapabilities();
    }

    @Override
    public void releaseContext() throws LWJGLException {
        if (!isCurrent()) return;
        org.lwjgl.opengl.GL.setCapabilities(null);
        GLFW.glfwMakeContextCurrent(0L);
    }

    @Override
    public void destroy() {
        long own = window;
        window = 0L;
        if (own == 0L) return;
        if (GLFW.glfwGetCurrentContext() == own) {
            org.lwjgl.opengl.GL.setCapabilities(null);
            GLFW.glfwMakeContextCurrent(0L);
        }
        var game = net.minecraft.client.Minecraft.getInstance();
        if (game == null || game.isSameThread()) GLFW.glfwDestroyWindow(own);
        else game.execute(() -> GLFW.glfwDestroyWindow(own));
    }
}
