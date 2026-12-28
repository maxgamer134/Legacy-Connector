package org.kylebeep.legacyconnector.v1_16_5.client;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.vertex.BufferUploader;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/**
 * Keeps a mod's vertex attribute calls off the game's vertex arrays. Up to 1.16 GL had one set of arrays and every draw set its own up, so a mod
 * could switch them on, point and switch them off at any time. Since 1.17 they live in vertex array objects, and the game sets a buffer's array up
 * only when the buffer's format changes: a mod's setup or clear made while one of the game's arrays is bound stays in it for good (positions
 * switched off, or pointers into the mod's buffer, which may be freed). A call made while the bound array is not the mod's own (one it bound itself,
 * through a {@code VertexBuffer} or {@code glBindVertexArray}) goes to an array of this class instead, and {@code clearBufferState} binds back what
 * was bound. Render thread only.
 */
public final class ModVertexArray1165 {
    private ModVertexArray1165() {}

    private static final int ATTRIBUTES = 16;

    /** The vertex array the mod bound last; the one of this class (0: not made yet); what was bound when this class's was put in its place. */
    private static int modArray, own, replaced = -1;

    /** The mod bound this vertex array itself. */
    public static void bound(int array) {
        modArray = array;
    }

    private static int current() {
        return GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
    }

    private static boolean modsOwn(int array) {
        return array != 0 && (array == modArray || array == own);
    }

    /** Before the mod sets attributes up: its own array stays, any other is replaced by this class's (with the same index buffer). */
    private static void enter() {
        int bound = current();
        if (modsOwn(bound)) return;
        int elements = GL11.glGetInteger(GL15.GL_ELEMENT_ARRAY_BUFFER_BINDING);
        if (own == 0) own = GL30.glGenVertexArrays();
        replaced = bound;
        BufferUploader.invalidate(); // the game's next draw binds its array again
        GlStateManager._glBindVertexArray(own);
        for (int i = 0; i < ATTRIBUTES; i++) GL20.glDisableVertexAttribArray(i);
        GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, elements);
    }

    /** {@code format.setupBufferState()} of the mod. */
    public static void setup(Runnable state) {
        enter();
        state.run();
    }

    /**
     * {@code format.clearBufferState()} of the mod: nothing is switched off in an array the mod only borrowed (a later draw of it may set up
     * nothing); where this class's array stands in, it is cleared and the replaced one bound again.
     */
    public static void clear() {
        if (replaced < 0) return;
        if (current() == own) {
            for (int i = 0; i < ATTRIBUTES; i++) GL20.glDisableVertexAttribArray(i);
            BufferUploader.invalidate();
            GlStateManager._glBindVertexArray(replaced);
        }
        replaced = -1;
    }

    public static void glEnableVertexAttribArray(int index) {
        enter();
        GL20.glEnableVertexAttribArray(index);
    }

    /** Only in an array of the mod's: in any other it would take a draw of the game's apart. */
    public static void glDisableVertexAttribArray(int index) {
        if (modsOwn(current())) GL20.glDisableVertexAttribArray(index);
    }

    public static void glVertexAttribPointer(int index, int size, int type, boolean normalized, int stride, long offset) {
        enter();
        GL20.glVertexAttribPointer(index, size, type, normalized, stride, offset);
    }
}
