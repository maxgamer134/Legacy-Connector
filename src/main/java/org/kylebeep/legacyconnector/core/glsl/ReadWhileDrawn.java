package org.kylebeep.legacyconnector.core.glsl;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;

/**
 * A mod's program that reads a texture while it draws into the same one: a heat haze that bends the frame it is drawn on, a glow mixed with the frame behind
 * it. OpenGL gives such a read no value (3.2 core, 4.4.3); drivers showed the frame as it was before the draw, or parts of the new one. The program gets a
 * copy made before the draw, so it always reads the frame before it. Render thread only.
 */
public final class ReadWhileDrawn {
    private ReadWhileDrawn() {}

    private static final int COLOUR = 0x8CE0; // GL_COLOR_ATTACHMENT0
    private static final int[] SAMPLING = {GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_TEXTURE_WRAP_S, GL11C.GL_TEXTURE_WRAP_T};

    /** The calls that reach the driver. */
    interface Gl {
        int drawFramebuffer();

        /** How many outputs a program may have, and the attachment one of them goes to. */
        int outputs();

        int output(int n);

        /** The texture at an attachment of the framebuffer drawn into, 0 for none. */
        int attached(int attachment);

        /** The size and format of a texture's first image. */
        int[] shape(int texture);

        /** Copies what an attachment of the framebuffer drawn into holds into {@code copy}, a new texture for 0; the copy is read as {@code texture} is. */
        int copy(int framebuffer, int attachment, int texture, int copy, int[] shape, boolean sameShape);
    }

    static Gl gl = new Driver();

    /** Every texture that was attached once. It only says for which the driver has to be asked, so names deleted since do no harm. */
    private static final IntOpenHashSet ATTACHED = new IntOpenHashSet();

    private record Copy(int texture, int[] shape) {}

    /** One copy for each attachment; a draw rarely needs more than one. */
    private static final Copy[] COPIES = new Copy[8];

    /** How many copies were made since the start, for a test that wants to know what a scene costs. */
    private static long made;

    public static long made() {
        return made;
    }

    /** A texture has become part of a framebuffer. */
    public static void attached(int attachment, int texture) {
        if (texture > 0 && attachment >= COLOUR && attachment < COLOUR + 16) ATTACHED.add(texture);
    }

    /**
     * What to bind for a texture the next draw reads: itself, or a copy when that draw also writes to it. The copy is of the whole texture and made for every
     * such draw: a heat haze reads beside the pixel it writes, so it also reads outside the rectangle it covers, and the draw before it has changed the frame.
     * A copy of that rectangle alone, or one kept for the next draw, would show old content there.
     */
    static int toRead(int texture) {
        if (texture <= 0 || !ATTACHED.contains(texture)) return texture;
        int framebuffer = gl.drawFramebuffer();
        if (framebuffer == 0) return texture;
        for (int n = 0, outputs = Math.min(gl.outputs(), COPIES.length); n < outputs; n++) {
            int attachment = gl.output(n);
            if (attachment < COLOUR || gl.attached(attachment) != texture) continue;
            int[] shape = gl.shape(texture);
            Copy old = COPIES[n];
            boolean same = old != null && java.util.Arrays.equals(old.shape, shape);
            int copy = gl.copy(framebuffer, attachment, texture, old == null ? 0 : old.texture, shape, same);
            made++;
            if (!same) COPIES[n] = new Copy(copy, shape);
            return copy;
        }
        return texture;
    }

    static void forget() {
        ATTACHED.clear();
        java.util.Arrays.fill(COPIES, null);
    }

    private static final class Driver implements Gl {
        @Override
        public int drawFramebuffer() {
            return GL11C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING);
        }

        @Override
        public int outputs() {
            return GL11C.glGetInteger(GL20C.GL_MAX_DRAW_BUFFERS);
        }

        @Override
        public int output(int n) {
            return GL11C.glGetInteger(GL20C.GL_DRAW_BUFFER0 + n);
        }

        @Override
        public int attached(int attachment) {
            int target = GL30C.GL_DRAW_FRAMEBUFFER;
            if (GL30C.glGetFramebufferAttachmentParameteri(target, attachment, GL30C.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE) != GL11C.GL_TEXTURE) return 0;
            return GL30C.glGetFramebufferAttachmentParameteri(target, attachment, GL30C.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME);
        }

        @Override
        public int[] shape(int texture) {
            int was = bind(texture), t = GL11C.GL_TEXTURE_2D;
            int[] shape = {GL11C.glGetTexLevelParameteri(t, 0, GL11C.GL_TEXTURE_WIDTH), GL11C.glGetTexLevelParameteri(t, 0, GL11C.GL_TEXTURE_HEIGHT),
                GL11C.glGetTexLevelParameteri(t, 0, GL11C.GL_TEXTURE_INTERNAL_FORMAT)};
            GL11C.glBindTexture(t, was);
            return shape;
        }

        @Override
        public int copy(int framebuffer, int attachment, int texture, int copy, int[] shape, boolean sameShape) {
            int t = GL11C.GL_TEXTURE_2D, was = bind(texture), read = GL11C.glGetInteger(GL30C.GL_READ_FRAMEBUFFER_BINDING);
            int[] sampling = new int[SAMPLING.length];
            for (int i = 0; i < sampling.length; i++) sampling[i] = GL11C.glGetTexParameteri(t, SAMPLING[i]);
            if (copy == 0) copy = GL11C.glGenTextures();
            GL11C.glBindTexture(t, copy);
            GL30C.glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, framebuffer);
            int from = GL11C.glGetInteger(GL11C.GL_READ_BUFFER);
            GL11C.glReadBuffer(attachment);
            if (sameShape) GL11C.glCopyTexSubImage2D(t, 0, 0, 0, 0, 0, shape[0], shape[1]);
            else GL11C.glCopyTexImage2D(t, 0, shape[2], 0, 0, shape[0], shape[1], 0);
            GL11C.glReadBuffer(from);
            GL30C.glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, read);
            for (int i = 0; i < sampling.length; i++) GL11C.glTexParameteri(t, SAMPLING[i], sampling[i]);
            if (sampling[0] > GL11C.GL_LINEAR) GL30C.glGenerateMipmap(t);
            GL11C.glBindTexture(t, was);
            return copy;
        }

        /** Binds a texture to the unit in use and gives back what was there. */
        private static int bind(int texture) {
            int was = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
            GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, texture);
            return was;
        }
    }
}
