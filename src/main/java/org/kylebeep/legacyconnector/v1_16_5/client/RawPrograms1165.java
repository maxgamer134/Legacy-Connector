package org.kylebeep.legacyconnector.v1_16_5.client;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import com.mojang.blaze3d.systems.RenderSystem;
import org.kylebeep.legacyconnector.core.glsl.GlslTranslator;
import org.kylebeep.legacyconnector.core.glsl.LegacyPrograms;
import org.kylebeep.legacyconnector.core.glsl.LegacyShaderSources;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ShaderCompat1201;
import org.lwjgl.opengl.ARBShaderObjects;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL31;

/**
 * Shader programs 1.16 mods build with raw LWJGL calls ({@code GL20}, {@code ARBShaderObjects}). A 1.16 mod binds such a program in its render
 * type's setup and draws through the game's buffer path, where 1.21.1's {@code ShaderInstance.apply()} replaces whatever program is bound, so
 * the program alone would never draw. Each program therefore gets a virtual twin in {@link LegacyPrograms} fed the same sources, attachments,
 * uniforms and bindings; a buffer-path draw made while the program is bound uses the twin's translated shader for the draw's vertex format
 * ({@code BufferUploaderLegacyProgramMixin}). The real program stays as it was (its GLSL translated by {@link ShaderCompat1201}) for mods that
 * draw their own vertex arrays with it: a raw draw marks the program as such, and its twin then never replaces a buffer-path shader.
 * <p>
 * Uniform locations handed to the mod are small per-program handles that stand for both the real and the twin's location (-1 when neither has
 * the uniform), so a uniform the driver optimised away in one still reaches the other.
 */
public final class RawPrograms1165 {
    private RawPrograms1165() {}

    private static final Map<Integer, Integer> SHADER_TWIN = new ConcurrentHashMap<>();
    private static final Map<Integer, Prog> PROGRAMS = new ConcurrentHashMap<>();
    /** The raw program the mod bound last (render thread), 0 for none or another program. */
    private static volatile int current;

    private static final class Prog {
        final int twin;
        volatile boolean rawDraws;
        /** Where the real program takes the alpha test's reference ({@link GlslTranslator#RAW_ALPHA}), -1 when it has none, and what it holds. */
        int alphaLocation = -1;
        float alpha;
        final List<int[]> handles = new ArrayList<>(); // handle -> {real location, twin location}
        final Map<String, Integer> byName = new ConcurrentHashMap<>();

        Prog(int twin) {
            this.twin = twin;
        }

        synchronized int handle(String name, int real, int virtual) {
            Integer h = byName.get(name);
            if (h != null) return h;
            if (real < 0 && virtual < 0) return -1;
            handles.add(new int[] {real, virtual});
            byName.put(name, handles.size() - 1);
            return handles.size() - 1;
        }

        synchronized int[] at(int handle) {
            return handle >= 0 && handle < handles.size() ? handles.get(handle) : null;
        }

        synchronized void relinked() {
            handles.clear();
            byName.clear();
        }
    }

    private static boolean on() {
        return LegacyPrograms.enabled();
    }

    // ------------------------------------------------------------------ shaders

    public static int glCreateShader(int type) {
        int id = GL20.glCreateShader(type);
        if (id != 0 && on()) SHADER_TWIN.put(id, LegacyPrograms.createShader(type));
        return id;
    }

    public static int glCreateShaderObjectARB(int type) {
        int id = ARBShaderObjects.glCreateShaderObjectARB(type);
        if (id != 0 && on()) SHADER_TWIN.put(id, LegacyPrograms.createShader(type));
        return id;
    }

    public static void glShaderSource(int shader, CharSequence source) {
        ShaderCompat1201.glShaderSource(shader, tested(shader, source));
        Integer t = SHADER_TWIN.get(shader);
        if (t != null) LegacyPrograms.shaderSource(t, source);
    }

    public static void glShaderSource(int shader, CharSequence... sources) {
        if (sources == null || sources.length == 0) ShaderCompat1201.glShaderSource(shader, sources);
        else ShaderCompat1201.glShaderSource(shader, tested(shader, join(sources)));
        Integer t = SHADER_TWIN.get(shader);
        if (t != null) LegacyPrograms.shaderSource(t, join(sources));
    }

    /** LWJGL's unchecked {@code nglShaderSource} (a mod's own pointer array, Flywheel 0.2's {@code GlCompat}): as {@link #glShaderSource(int, CharSequence...)}. */
    public static void nglShaderSource(int shader, int count, long strings, long lengths) {
        glShaderSource(shader, ShaderCompat1201.sources(count, strings, lengths));
    }

    /** The source for the real shader: a legacy fragment stage is translated here, with GL's alpha test after it (core profile: none). */
    private static CharSequence tested(int shader, CharSequence source) {
        if (source == null || !on() || GL20.glGetShaderi(shader, GL20.GL_SHADER_TYPE) != GL20.GL_FRAGMENT_SHADER) return source;
        return testedFragment("raw shader " + shader, source.toString());
    }

    static String testedFragment(String name, String source) {
        if (!LegacyShaderSources.isLegacy(source)) return source;
        String translated = LegacyShaderSources.translate(false, name, source);
        return translated.equals(source) ? source : GlslTranslator.withRawAlphaTest(translated);
    }

    public static void glShaderSourceARB(int shader, CharSequence source) {
        ShaderCompat1201.glShaderSourceARB(shader, source);
        Integer t = SHADER_TWIN.get(shader);
        if (t != null) LegacyPrograms.shaderSource(t, source);
    }

    public static void glShaderSourceARB(int shader, CharSequence... sources) {
        ShaderCompat1201.glShaderSourceARB(shader, sources);
        Integer t = SHADER_TWIN.get(shader);
        if (t != null) LegacyPrograms.shaderSource(t, join(sources));
    }

    private static String join(CharSequence[] parts) {
        if (parts == null) return "";
        StringBuilder sb = new StringBuilder();
        for (CharSequence p : parts) if (p != null) sb.append(p);
        return sb.toString();
    }

    public static void glCompileShader(int shader) {
        GL20.glCompileShader(shader);
        Integer t = SHADER_TWIN.get(shader);
        if (t != null) LegacyPrograms.compileShader(t);
    }

    public static void glCompileShaderARB(int shader) {
        ARBShaderObjects.glCompileShaderARB(shader);
        Integer t = SHADER_TWIN.get(shader);
        if (t != null) LegacyPrograms.compileShader(t);
    }

    public static void glDeleteShader(int shader) {
        GL20.glDeleteShader(shader);
        Integer t = SHADER_TWIN.remove(shader);
        if (t != null) LegacyPrograms.deleteShader(t);
    }

    /** {@code glDeleteObjectARB}: a shader or a program. */
    public static void glDeleteObjectARB(int object) {
        ARBShaderObjects.glDeleteObjectARB(object);
        Integer t = SHADER_TWIN.remove(object);
        if (t != null) LegacyPrograms.deleteShader(t);
        Prog p = PROGRAMS.remove(object);
        if (p != null) LegacyPrograms.deleteProgram(p.twin);
    }

    // ------------------------------------------------------------------ programs

    public static int glCreateProgram() {
        int id = GL20.glCreateProgram();
        if (id != 0 && on()) PROGRAMS.put(id, new Prog(LegacyPrograms.createProgram()));
        return id;
    }

    public static int glCreateProgramObjectARB() {
        int id = ARBShaderObjects.glCreateProgramObjectARB();
        if (id != 0 && on()) PROGRAMS.put(id, new Prog(LegacyPrograms.createProgram()));
        return id;
    }

    public static void glAttachShader(int program, int shader) {
        GL20.glAttachShader(program, shader);
        attachTwin(program, shader);
    }

    public static void glAttachObjectARB(int program, int shader) {
        ARBShaderObjects.glAttachObjectARB(program, shader);
        attachTwin(program, shader);
    }

    private static void attachTwin(int program, int shader) {
        Prog p = PROGRAMS.get(program);
        Integer t = SHADER_TWIN.get(shader);
        if (p != null && t != null) LegacyPrograms.attach(p.twin, t);
    }

    public static void glDetachShader(int program, int shader) {
        GL20.glDetachShader(program, shader);
        detachTwin(program, shader);
    }

    public static void glDetachObjectARB(int program, int shader) {
        ARBShaderObjects.glDetachObjectARB(program, shader);
        detachTwin(program, shader);
    }

    private static void detachTwin(int program, int shader) {
        Prog p = PROGRAMS.get(program);
        Integer t = SHADER_TWIN.get(shader);
        if (p != null && t != null) LegacyPrograms.detach(p.twin, t);
    }

    public static void glBindAttribLocation(int program, int index, CharSequence name) {
        GL20.glBindAttribLocation(program, index, name);
        Prog p = PROGRAMS.get(program);
        if (p != null) LegacyPrograms.bindAttrib(p.twin, index, name);
    }

    public static void glLinkProgram(int program) {
        GL20.glLinkProgram(program);
        linkTwin(program);
    }

    public static void glLinkProgramARB(int program) {
        ARBShaderObjects.glLinkProgramARB(program);
        linkTwin(program);
    }

    private static void linkTwin(int program) {
        Prog p = PROGRAMS.get(program);
        if (p == null) return;
        p.relinked();
        p.alphaLocation = GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == 0 ? -1 : GL20.glGetUniformLocation(program, GlslTranslator.RAW_ALPHA);
        p.alpha = 0.0F;
        LegacyPrograms.link(p.twin);
        LegacyPrograms.drawsThroughBufferUploader(p.twin);
    }

    public static void glDeleteProgram(int program) {
        GL20.glDeleteProgram(program);
        Prog p = PROGRAMS.remove(program);
        if (p != null) LegacyPrograms.deleteProgram(p.twin);
        if (current == program) current = 0;
    }

    public static void glUseProgram(int program) {
        GL20.glUseProgram(program);
        use(program);
    }

    public static void glUseProgramObjectARB(int program) {
        ARBShaderObjects.glUseProgramObjectARB(program);
        use(program);
    }

    /** A program bound through {@code GlStateManager}/{@code ShaderLinkHelper} that is not virtual ({@link Shaders1165#useProgram}). */
    public static void bound(int program) {
        use(program);
    }

    /** Whether {@code program} is one of these raw programs. */
    public static boolean isRaw(int program) {
        return program != 0 && PROGRAMS.containsKey(program);
    }

    /** Whether the program bound now is one of these raw programs (uniform calls then carry this class's handles). */
    public static boolean rawBound() {
        return current != 0;
    }

    private static void use(int program) {
        if (org.kylebeep.legacyconnector.core.glsl.UniformCache.ON) org.kylebeep.legacyconnector.core.glsl.UniformCache.rawProgram();
        if (!RenderSystem.isOnRenderThread()) return;
        Prog p = program == 0 ? null : PROGRAMS.get(program);
        current = p == null ? 0 : program;
        LegacyPrograms.use(p == null || p.rawDraws ? 0 : p.twin);
    }

    // ------------------------------------------------------------------ uniforms

    public static int glGetUniformLocation(int program, CharSequence name) {
        // a name GLSL 1.50 took for itself (uniform sampler2D texture;) has another one in the translated source
        int real = name == null ? GL20.glGetUniformLocation(program, name) : GlslTranslator.location(name.toString(), n -> GL20.glGetUniformLocation(program, n));
        return handle(program, name, real);
    }

    public static int glGetUniformLocationARB(int program, CharSequence name) {
        int real = name == null ? ARBShaderObjects.glGetUniformLocationARB(program, name)
                : GlslTranslator.location(name.toString(), n -> ARBShaderObjects.glGetUniformLocationARB(program, n));
        return handle(program, name, real);
    }

    private static int handle(int program, CharSequence name, int real) {
        Prog p = PROGRAMS.get(program);
        if (p == null || name == null) return real;
        int virtual = LegacyPrograms.uniformLocation(p.twin, name);
        return p.handle(name.toString(), real, virtual);
    }

    /** The real and twin location behind a handle of the program bound now; a location of another program as {real, -1}. */
    private static int[] resolve(int location) {
        int cur = current;
        Prog p = cur == 0 ? null : PROGRAMS.get(cur);
        if (p == null) return new int[] {location, -1};
        int[] l = p.at(location);
        return l == null ? new int[] {-1, -1} : l;
    }

    public static void glUniform1f(int location, float a) {
        int[] l = resolve(location);
        if (l[0] >= 0) GL20.glUniform1f(l[0], a);
        if (l[1] >= 0) LegacyPrograms.uniformF(l[1], 1, a);
    }

    public static void glUniform2f(int location, float a, float b) {
        int[] l = resolve(location);
        if (l[0] >= 0) GL20.glUniform2f(l[0], a, b);
        if (l[1] >= 0) LegacyPrograms.uniformF(l[1], 2, a, b);
    }

    public static void glUniform3f(int location, float a, float b, float c) {
        int[] l = resolve(location);
        if (l[0] >= 0) GL20.glUniform3f(l[0], a, b, c);
        if (l[1] >= 0) LegacyPrograms.uniformF(l[1], 3, a, b, c);
    }

    public static void glUniform4f(int location, float a, float b, float c, float d) {
        int[] l = resolve(location);
        if (l[0] >= 0) GL20.glUniform4f(l[0], a, b, c, d);
        if (l[1] >= 0) LegacyPrograms.uniformF(l[1], 4, a, b, c, d);
    }

    public static void glUniform1i(int location, int a) {
        int[] l = resolve(location);
        if (l[0] >= 0) GL20.glUniform1i(l[0], a);
        if (l[1] >= 0) LegacyPrograms.uniformI(l[1], 1, a);
    }

    public static void glUniform2i(int location, int a, int b) {
        int[] l = resolve(location);
        if (l[0] >= 0) GL20.glUniform2i(l[0], a, b);
        if (l[1] >= 0) LegacyPrograms.uniformI(l[1], 2, a, b);
    }

    public static void glUniform3i(int location, int a, int b, int c) {
        int[] l = resolve(location);
        if (l[0] >= 0) GL20.glUniform3i(l[0], a, b, c);
        if (l[1] >= 0) LegacyPrograms.uniformI(l[1], 3, a, b, c);
    }

    public static void glUniform4i(int location, int a, int b, int c, int d) {
        int[] l = resolve(location);
        if (l[0] >= 0) GL20.glUniform4i(l[0], a, b, c, d);
        if (l[1] >= 0) LegacyPrograms.uniformI(l[1], 4, a, b, c, d);
    }

    public static void glUniform1fv(int location, FloatBuffer v) {
        vecF(location, 1, v);
    }

    public static void glUniform2fv(int location, FloatBuffer v) {
        vecF(location, 2, v);
    }

    public static void glUniform3fv(int location, FloatBuffer v) {
        vecF(location, 3, v);
    }

    public static void glUniform4fv(int location, FloatBuffer v) {
        vecF(location, 4, v);
    }

    public static void glUniform1fv(int location, float[] v) {
        vecF(location, 1, v == null ? null : FloatBuffer.wrap(v));
    }

    public static void glUniform2fv(int location, float[] v) {
        vecF(location, 2, v == null ? null : FloatBuffer.wrap(v));
    }

    public static void glUniform3fv(int location, float[] v) {
        vecF(location, 3, v == null ? null : FloatBuffer.wrap(v));
    }

    public static void glUniform4fv(int location, float[] v) {
        vecF(location, 4, v == null ? null : FloatBuffer.wrap(v));
    }

    private static void vecF(int location, int n, FloatBuffer v) {
        if (v == null) return;
        int[] l = resolve(location);
        if (l[0] >= 0) {
            float[] a = new float[v.remaining()];
            v.duplicate().get(a);
            switch (n) {
                case 1 -> GL20.glUniform1fv(l[0], a);
                case 2 -> GL20.glUniform2fv(l[0], a);
                case 3 -> GL20.glUniform3fv(l[0], a);
                default -> GL20.glUniform4fv(l[0], a);
            }
        }
        if (l[1] >= 0) LegacyPrograms.uniformFv(l[1], n, v);
    }

    public static void glUniform1iv(int location, IntBuffer v) {
        vecI(location, 1, v);
    }

    public static void glUniform2iv(int location, IntBuffer v) {
        vecI(location, 2, v);
    }

    public static void glUniform3iv(int location, IntBuffer v) {
        vecI(location, 3, v);
    }

    public static void glUniform4iv(int location, IntBuffer v) {
        vecI(location, 4, v);
    }

    private static void vecI(int location, int n, IntBuffer v) {
        if (v == null) return;
        int[] l = resolve(location);
        if (l[0] >= 0) {
            int[] a = new int[v.remaining()];
            v.duplicate().get(a);
            switch (n) {
                case 1 -> GL20.glUniform1iv(l[0], a);
                case 2 -> GL20.glUniform2iv(l[0], a);
                case 3 -> GL20.glUniform3iv(l[0], a);
                default -> GL20.glUniform4iv(l[0], a);
            }
        }
        if (l[1] >= 0) LegacyPrograms.uniformIv(l[1], n, v);
    }

    public static void glUniformMatrix2fv(int location, boolean transpose, FloatBuffer v) {
        matrix(location, 2, transpose, v);
    }

    public static void glUniformMatrix3fv(int location, boolean transpose, FloatBuffer v) {
        matrix(location, 3, transpose, v);
    }

    public static void glUniformMatrix4fv(int location, boolean transpose, FloatBuffer v) {
        matrix(location, 4, transpose, v);
    }

    public static void glUniformMatrix2fv(int location, boolean transpose, float[] v) {
        matrix(location, 2, transpose, v == null ? null : FloatBuffer.wrap(v));
    }

    public static void glUniformMatrix3fv(int location, boolean transpose, float[] v) {
        matrix(location, 3, transpose, v == null ? null : FloatBuffer.wrap(v));
    }

    public static void glUniformMatrix4fv(int location, boolean transpose, float[] v) {
        matrix(location, 4, transpose, v == null ? null : FloatBuffer.wrap(v));
    }

    private static void matrix(int location, int dim, boolean transpose, FloatBuffer v) {
        if (v == null) return;
        int[] l = resolve(location);
        if (l[0] >= 0) {
            float[] a = new float[v.remaining()];
            v.duplicate().get(a);
            switch (dim) {
                case 2 -> GL20.glUniformMatrix2fv(l[0], transpose, a);
                case 3 -> GL20.glUniformMatrix3fv(l[0], transpose, a);
                default -> GL20.glUniformMatrix4fv(l[0], transpose, a);
            }
        }
        if (l[1] >= 0) LegacyPrograms.uniformMatrix(l[1], dim, transpose, v);
    }

    // ------------------------------------------------------------------ raw draws

    /** A draw of the mod's own vertex arrays while one of these programs is bound: the real program draws it, the twin stays out of the way. */
    private static void rawDraw() {
        org.kylebeep.legacyconnector.client.WorldLastDepth.using();
        int cur = current;
        if (cur == 0) return;
        Prog p = PROGRAMS.get(cur);
        if (p != null && !p.rawDraws) {
            p.rawDraws = true;
            LegacyPrograms.use(0);
        }
        if (p != null) alphaTest(p);
    }

    /** GL's alpha test for a draw with the real program, which is bound. */
    private static void alphaTest(Prog p) {
        if (p.alphaLocation < 0) return;
        float ref = AlphaTest1165.ownProgramRef(), value = ref < 0.0F ? 0.0F : ref + 1.0F;
        if (p.alpha == value) return;
        p.alpha = value;
        GL20.glUniform1f(p.alphaLocation, value);
    }

    /**
     * A kept vertex buffer drawn ({@code VertexBuffer.draw}) while a mod's raw program is bound. 1.16 drew it with that program, whatever it was; the
     * game's shaders would replace it. A program that reads only attributes of its own, which the mod has pointed at the buffer, draws as it is; one
     * that reads {@code gl_Vertex} and the like needs its twin for the buffer's format. Answers whether the buffer was drawn.
     */
    public static boolean drawKept(com.mojang.blaze3d.vertex.VertexBuffer buffer) {
        int cur = current;
        Prog p = cur == 0 || !RenderSystem.isOnRenderThread() ? null : PROGRAMS.get(cur);
        if (p == null || buffer.getFormat() == null || !LegacyPrograms.readsOwnVertices(p.twin)) return false;
        buffer.bind();
        GL20.glUseProgram(cur); // a game shader applied in between has unbound it
        alphaTest(p);
        buffer.draw(); // the buffer stays bound: the mod switches its attributes off in it and unbinds it, as in 1.16
        return true;
    }

    public static void glDrawArrays(int mode, int first, int count) {
        rawDraw();
        // GL 1.x client-side arrays on: drawn through the emulation (ClientArrays1165)
        if (ClientArrays1165.drawArrays(mode, first, count)) return;
        GL11.glDrawArrays(mode, first, count);
    }

    public static void glDrawElements(int mode, int count, int type, long indices) {
        rawDraw();
        if (ClientArrays1165.drawElements(mode, count, type, indices)) return;
        GL11.glDrawElements(mode, count, type, indices);
    }

    public static void glDrawElements(int mode, int type, java.nio.ByteBuffer indices) {
        rawDraw();
        if (ClientArrays1165.drawElements(mode, type, indices)) return;
        GL11.glDrawElements(mode, type, indices);
    }

    public static void glDrawElements(int mode, java.nio.ByteBuffer indices) {
        rawDraw();
        if (ClientArrays1165.drawElements(mode, indices)) return;
        GL11.glDrawElements(mode, indices);
    }

    public static void glDrawElements(int mode, java.nio.ShortBuffer indices) {
        rawDraw();
        if (ClientArrays1165.drawElements(mode, indices)) return;
        GL11.glDrawElements(mode, indices);
    }

    public static void glDrawElements(int mode, java.nio.IntBuffer indices) {
        rawDraw();
        if (ClientArrays1165.drawElements(mode, indices)) return;
        GL11.glDrawElements(mode, indices);
    }

    /** The raw program a mod made current ({@code glUseProgram}), 0 for none (fixed function). */
    static int currentProgram() {
        return current;
    }

    public static void glDrawArraysInstanced(int mode, int first, int count, int instances) {
        rawDraw();
        GL31.glDrawArraysInstanced(mode, first, count, instances);
    }

    public static void glDrawElementsInstanced(int mode, int count, int type, long indices, int instances) {
        rawDraw();
        GL31.glDrawElementsInstanced(mode, count, type, indices, instances);
    }

    /** Tests: the twin of a raw program id, or 0. */
    static int twinOf(int program) {
        Prog p = PROGRAMS.get(program);
        return p == null ? 0 : p.twin;
    }
}
