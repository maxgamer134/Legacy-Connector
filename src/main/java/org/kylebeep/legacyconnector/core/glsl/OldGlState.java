package org.kylebeep.legacyconnector.core.glsl;

import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;

/**
 * Settings the old pipeline took and the core profile refuses. Each call either has a meaning there and arrives as what it means, or had no effect in the old
 * game either and does not reach the driver. Render thread only, like the calls it stands for.
 */
public final class OldGlState {
    private OldGlState() {}

    private static final int FRONT = 0x0404, BACK = 0x0405, FRONT_AND_BACK = 0x0408, FILL = 0x1B02;

    /** The driver; tests put a recording one here. */
    interface Gl {
        void hint(int target, int mode);

        void polygonMode(int mode);

        /** The framebuffer object that is drawn into or read from; 0 for the window. */
        int framebuffer(boolean drawn);

        void buffer(boolean drawn, int name);
    }

    static Gl gl = new Gl() {
        @Override
        public void hint(int target, int mode) {
            GL11C.glHint(target, mode);
        }

        @Override
        public void polygonMode(int mode) {
            GL11C.glPolygonMode(FRONT_AND_BACK, mode);
        }

        @Override
        public int framebuffer(boolean drawn) {
            return GL11C.glGetInteger(drawn ? GL30C.GL_DRAW_FRAMEBUFFER_BINDING : GL30C.GL_READ_FRAMEBUFFER_BINDING);
        }

        @Override
        public void buffer(boolean drawn, int name) {
            if (drawn) GL11C.glDrawBuffer(name);
            else GL11C.glReadBuffer(name);
        }
    };

    private static int front = FILL, back = FILL;

    static void forget() {
        front = back = FILL;
    }

    /** Line and polygon smoothing, texture compression and derivatives are left; the others advised the fixed pipeline. */
    public static void glHint(int target, int mode) {
        if (target == 0x0C52 || target == 0x0C53 || target == 0x84EF || target == 0x8B8B) gl.hint(target, mode);
    }

    /** One mode for both sides is all the core profile has: what was said of a side counts once the other agrees. */
    public static void glPolygonMode(int face, int mode) {
        if (face != FRONT && face != BACK) {
            if (face == FRONT_AND_BACK) front = back = mode;
            gl.polygonMode(mode);
            return;
        }
        if (face == FRONT) front = mode;
        else back = mode;
        if (front == back) gl.polygonMode(mode);
    }

    public static void glReadBuffer(int name) {
        buffer(false, name);
    }

    public static void glDrawBuffer(int name) {
        buffer(true, name);
    }

    /** The window's buffers (GL_FRONT_LEFT to GL_AUX3) are not a framebuffer object's: GL leaves the choice as it was, in the old game too. */
    private static void buffer(boolean drawn, int name) {
        if (name >= 0x0400 && name <= 0x040C && gl.framebuffer(drawn) != 0) return;
        gl.buffer(drawn, name);
    }
}
