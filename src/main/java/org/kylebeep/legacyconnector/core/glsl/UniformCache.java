package org.kylebeep.legacyconnector.core.glsl;

import java.io.IOException;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.kylebeep.legacyconnector.core.flags.Flags;

/**
 * Off unless {@code legacyconnector.render.uniformCache=true}: the fixed-function programs ({@link FixedFunctionPrograms}) send only the uniforms whose
 * value changed since they last sent them. The game sends every uniform of a program for every batch. Render thread only.
 *
 * <p>A value GL holds is known only under these conditions; when one fails, everything is sent:
 * <ul>
 * <li>the game's own path binds the program inside this very {@code apply()} ({@link #binding}, at the real {@code glUseProgram} call): then the
 * uniforms reach it. A program the game believes bound already may have been replaced by a raw call, so such an apply sends all and remembers nothing;
 * <li>nobody else could write to it: a program left bound ({@code apply()} without the {@code clear()} that unbinds it) may have been written to by
 * anyone, raw calls included, so that window ends every value known ({@link #begin}); so does a uniform call through the game's path that is not the
 * program's own from its {@code apply()} on ({@link #foreign}), a raw program bound by a mod, and any program deleted or linked, whose id or uniforms may
 * be another's afterwards ({@link #programsChanged}).
 * </ul>
 * Why it stays off: a native mod's LWJGL calls do not pass the game or this layer. A raw {@code glUniform} made between {@code apply()} and {@code clear()}
 * (a hook in either, or in the draw call) and {@code glProgramUniform}, which needs no bound program, are not seen; the game repairs such a write with the
 * next batch, the cache would keep it. The programs are also a subclass of the game's shader then, which Iris may treat differently.
 */
public final class UniformCache {
    private UniformCache() {}

    public static final boolean ON = Flags.UNIFORM_CACHE.on();
    /** Whether unchanged values are skipped now; what was sent is remembered either way (for comparing both in one game). */
    private static boolean skipping = true;

    /** Values remembered under an older number are not known any more. */
    private static int epoch;
    private static Object applying;
    private static int applyingProgram;
    private static boolean bound, open, sending;

    public static void setSkipping(boolean on) {
        skipping = on;
    }

    /** {@code owner}'s {@code apply()} begins. */
    static void begin(Object owner, int program) {
        if (open) epoch++;
        open = true;
        applying = owner;
        applyingProgram = program;
        bound = false;
        sending = false;
    }

    /** The game's path is about to call the real {@code glUseProgram}. */
    public static void binding(int program) {
        if (applying != null) bound = program == applyingProgram;
    }

    static void end() {
        applying = null;
        bound = false;
        sending = false;
    }

    /** The program was unbound through the game's path. */
    static void cleared() {
        open = false;
    }

    /** A uniform of the game's sends its value (true) or has sent it (false): the GL call in between is its own. */
    public static void sending(boolean on) {
        sending = on;
    }

    /**
     * A uniform call through the game's path. {@code sampler}: the call the game sets a texture unit with while it applies a shader; integer
     * uniforms are never remembered ({@link Sent#skip}), so there it can hit nothing that is.
     */
    public static void foreign(boolean sampler) {
        if (!open || applying != null && (sending || sampler)) return;
        epoch++;
    }

    /** A program was deleted or linked: its id may be another program's next, and linking resets every uniform. */
    public static void programsChanged() {
        epoch++;
    }

    /** A mod bound a program of its own past the game. */
    public static void rawProgram() {
        epoch++;
        bound = false;
    }

    /** What one uniform of a program last sent. */
    public static final class Sent {
        private int[] bits;
        private int at;
        private boolean known;

        /** Whether the upload of these values can be left out; remembers them when they reach the program. Integers always are sent. */
        public boolean skip(Object owner, IntBuffer ints, FloatBuffer floats) {
            if (ints != null || owner == null || owner != applying || !bound) {
                known = false;
                return false;
            }
            int n = floats.capacity();
            if (bits == null || bits.length != n) {
                bits = new int[n];
                known = false;
            }
            boolean same = known && at == epoch;
            for (int i = 0; i < n; i++) {
                int v = Float.floatToRawIntBits(floats.get(i));
                if (bits[i] != v) {
                    bits[i] = v;
                    same = false;
                }
            }
            known = true;
            at = epoch;
            return same && skipping;
        }
    }

    /** A fixed-function program that tells the cache when it is bound. */
    static final class Program extends ShaderInstance {
        Program(ResourceProvider resources, Identifier name, com.mojang.blaze3d.vertex.VertexFormat format) throws IOException {
            super(resources, name, format);
        }

        @Override
        public void apply() {
            begin(this, getId());
            try {
                super.apply();
            } finally {
                end();
            }
        }

        @Override
        public void clear() {
            super.clear();
            cleared();
        }
    }
}
