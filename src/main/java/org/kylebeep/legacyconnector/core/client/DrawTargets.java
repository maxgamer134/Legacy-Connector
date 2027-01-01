package org.kylebeep.legacyconnector.core.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import org.lwjgl.opengl.GL11C;

/**
 * The size of the drawing area, set by a mod with OpenGL's own call. The game of every old version set its own again whenever it went on drawing, so a mod
 * need not put it back. Today a performance mod leaves out the call when it repeats the last size it saw, and it does not see OpenGL's own: the whole game
 * stayed in the mod's small corner. So the game is told first, then the call is made.
 */
public final class DrawTargets {
    private DrawTargets() {}

    public static void glViewport(int x, int y, int width, int height) {
        if (RenderSystem.isOnRenderThread()) GlStateManager._viewport(x, y, width, height);
        GL11C.glViewport(x, y, width, height);
    }
}
