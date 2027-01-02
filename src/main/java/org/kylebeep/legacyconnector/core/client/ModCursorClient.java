package org.kylebeep.legacyconnector.core.client;

import net.minecraft.client.Minecraft;
import org.kylebeep.legacyconnector.core.input.ModCursor;
import org.lwjgl.glfw.GLFW;

/** {@link ModCursor} on the running client. */
public final class ModCursorClient implements ModCursor.Game {
    public static final ModCursor CURSOR = new ModCursor();
    public static final ModCursorClient GAME = new ModCursorClient();

    private ModCursorClient() {}

    /** {@code Mouse.setGrabbed}. */
    public static void set(boolean grab) {
        var mc = Minecraft.getInstance();
        if (mc == null || mc.mouseHandler == null || mc.getWindow() == null) return;
        if (mc.isSameThread()) CURSOR.set(grab, GAME);
        else mc.execute(() -> CURSOR.set(grab, GAME));
    }

    @Override
    public boolean screenOpen() {
        return Minecraft.getInstance().screen != null;
    }

    @Override
    public boolean grabbed() {
        return Minecraft.getInstance().mouseHandler.isMouseGrabbed();
    }

    @Override
    public void grab() {
        Minecraft.getInstance().mouseHandler.grabMouse();
    }

    @Override
    public void release() {
        Minecraft.getInstance().mouseHandler.releaseMouse();
    }

    @Override
    public void hidePointer(boolean hidden) {
        GLFW.glfwSetInputMode(Minecraft.getInstance().getWindow().getWindow(), GLFW.GLFW_CURSOR, hidden ? GLFW.GLFW_CURSOR_HIDDEN : GLFW.GLFW_CURSOR_NORMAL);
    }
}
