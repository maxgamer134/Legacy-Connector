package org.kylebeep.legacyconnector.v1_16_5.client;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.shaders.Program;
import com.mojang.blaze3d.shaders.ProgramManager;
import com.mojang.blaze3d.shaders.Shader;
import java.io.IOException;
import java.io.InputStream;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import org.kylebeep.legacyconnector.core.glsl.LegacyPrograms;

/**
 * Shader programs 1.16 mods build themselves (forward stage A1, {@code forward/1.16.5/mc-calls.tsv}): {@code ShaderLoader.compileShader(type, name, stream,
 * source)} (1.17 added a preprocessor), {@code ShaderLinkHelper.createProgram/linkProgram/useProgram/releaseProgram} and the raw uniform calls of
 * {@code GlStateManager}. Their GLSL is 1.20 of the compatibility profile ({@code gl_ModelViewProjectionMatrix}, {@code gl_TexCoord}, {@code gl_FragColor}),
 * which the core profile rejects, and since 1.17 every draw binds the shader of its render type, so a program the mod binds in its render type's setup is
 * never what draws. Such programs therefore become the layer's virtual programs ({@link LegacyPrograms}, which the 1.7.10 and 1.12.2 shims use): the
 * GLSL is translated when the program links, the uniforms the mod sets are kept, and a draw made while the program is bound uses the program's real
 * shader for the draw's vertex format ({@code BufferUploaderLegacyProgramMixin}). A program that does not translate stays unshaded (the draw uses the
 * render type's own shader), as in the older versions. The real program calls of other code pass through unchanged.
 */
public final class Shaders1165 {
    private Shaders1165() {}

    /** A compiled stage of a 1.16 program: a {@link Program} the mod keeps, whose id is a virtual shader of {@link LegacyPrograms}. */
    public static final class LegacyStage extends Program {
        private final int shader;

        LegacyStage(Program.Type type, int shader, String name) {
            super(type, shader, name);
            this.shader = shader;
        }

        public int shaderId() {
            return shader;
        }

        @Override
        public void attachToShader(Shader program) {
            LegacyPrograms.attach(program.getId(), shader);
        }

        @Override
        public void close() {
            LegacyPrograms.deleteShader(shader);
        }
    }

    /** {@code ShaderLoader.compileShader(type, name, stream, sourceName)} of 1.16. */
    public static Program compileShader(Program.Type type, String name, InputStream stream, String sourceName) throws IOException {
        String source = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        int id = LegacyPrograms.createShader(type == Program.Type.VERTEX ? LegacyPrograms.VERTEX_SHADER : LegacyPrograms.FRAGMENT_SHADER);
        LegacyPrograms.shaderSource(id, source);
        LegacyPrograms.compileShader(id);
        LegacyStage stage = new LegacyStage(type, id, name);
        type.getPrograms().put(name, stage);
        return stage;
    }

    /** {@code Program.compileShader(type, name, stream)} of 1.15, without the source name 1.16 added; an unreadable stream was an {@code IOException}. */
    public static Program compileShader(Program.Type type, String name, InputStream stream) throws IOException {
        if (stream == null) throw new IOException("Could not load program " + type.getName());
        return compileShader(type, name, stream, name);
    }

    /** {@code ShaderLinkHelper.createProgram()}: a virtual program. */
    public static int createProgram() {
        int id = LegacyPrograms.createProgram();
        LegacyPrograms.drawsThroughBufferUploader(id);
        return id;
    }

    /** {@code ShaderLinkHelper.linkProgram(manager)}: attaches the manager's stages and links (translates) the program. */
    public static void linkShader(Shader manager) {
        if (!LegacyPrograms.isProgram(manager.getId())) {
            ProgramManager.linkShader(manager);
            return;
        }
        manager.getVertexProgram().attachToShader(manager);
        manager.getFragmentProgram().attachToShader(manager);
        LegacyPrograms.link(manager.getId());
    }

    /** {@code ShaderLinkHelper.releaseProgram(manager)}. */
    public static void releaseProgram(Shader manager) {
        if (!LegacyPrograms.isProgram(manager.getId())) {
            ProgramManager.releaseProgram(manager);
            return;
        }
        manager.getVertexProgram().close();
        manager.getFragmentProgram().close();
        LegacyPrograms.deleteProgram(manager.getId());
    }

    /** {@code ShaderLinkHelper.useProgram(id)} and {@code GlStateManager._glUseProgram(id)}. */
    public static void useProgram(int id) {
        if (LegacyPrograms.isProgram(id)) {
            LegacyPrograms.use(id);
            return;
        }
        ProgramManager.glUseProgram(id);
        RawPrograms1165.bound(id);
    }

    public static int getUniformLocation(int program, CharSequence name) {
        if (LegacyPrograms.isProgram(program)) return LegacyPrograms.uniformLocation(program, name);
        return RawPrograms1165.isRaw(program) ? RawPrograms1165.glGetUniformLocation(program, name) : GlStateManager._glGetUniformLocation(program, name);
    }

    public static int getAttribLocation(int program, CharSequence name) {
        return LegacyPrograms.isProgram(program) ? LegacyPrograms.attribLocation(program, name) : GlStateManager._glGetAttribLocation(program, name);
    }

    public static void bindAttribLocation(int program, int index, CharSequence name) {
        if (LegacyPrograms.isProgram(program)) LegacyPrograms.bindAttrib(program, index, name);
        else GlStateManager._glBindAttribLocation(program, index, name);
    }

    // uniform values: they belong to the program bound now (GL semantics), so they go to the virtual program when one is bound

    public static void uniform1i(int location, int value) {
        if (RawPrograms1165.rawBound()) { RawPrograms1165.glUniform1i(location, value); return; }
        if (LegacyPrograms.anyCurrent()) LegacyPrograms.uniformI(location, 1, value);
        else GlStateManager._glUniform1i(location, value);
    }

    public static void uniform1(int location, IntBuffer b) {
        if (RawPrograms1165.rawBound()) { RawPrograms1165.glUniform1iv(location, b); return; }
        if (LegacyPrograms.anyCurrent()) LegacyPrograms.uniformIv(location, 1, b);
        else GlStateManager._glUniform1(location, b);
    }

    public static void uniform2(int location, IntBuffer b) {
        if (RawPrograms1165.rawBound()) { RawPrograms1165.glUniform2iv(location, b); return; }
        if (LegacyPrograms.anyCurrent()) LegacyPrograms.uniformIv(location, 2, b);
        else GlStateManager._glUniform2(location, b);
    }

    public static void uniform3(int location, IntBuffer b) {
        if (RawPrograms1165.rawBound()) { RawPrograms1165.glUniform3iv(location, b); return; }
        if (LegacyPrograms.anyCurrent()) LegacyPrograms.uniformIv(location, 3, b);
        else GlStateManager._glUniform3(location, b);
    }

    public static void uniform4(int location, IntBuffer b) {
        if (RawPrograms1165.rawBound()) { RawPrograms1165.glUniform4iv(location, b); return; }
        if (LegacyPrograms.anyCurrent()) LegacyPrograms.uniformIv(location, 4, b);
        else GlStateManager._glUniform4(location, b);
    }

    public static void uniform1(int location, FloatBuffer b) {
        if (RawPrograms1165.rawBound()) { RawPrograms1165.glUniform1fv(location, b); return; }
        if (LegacyPrograms.anyCurrent()) LegacyPrograms.uniformFv(location, 1, b);
        else GlStateManager._glUniform1(location, b);
    }

    public static void uniform2(int location, FloatBuffer b) {
        if (RawPrograms1165.rawBound()) { RawPrograms1165.glUniform2fv(location, b); return; }
        if (LegacyPrograms.anyCurrent()) LegacyPrograms.uniformFv(location, 2, b);
        else GlStateManager._glUniform2(location, b);
    }

    public static void uniform3(int location, FloatBuffer b) {
        if (RawPrograms1165.rawBound()) { RawPrograms1165.glUniform3fv(location, b); return; }
        if (LegacyPrograms.anyCurrent()) LegacyPrograms.uniformFv(location, 3, b);
        else GlStateManager._glUniform3(location, b);
    }

    public static void uniform4(int location, FloatBuffer b) {
        if (RawPrograms1165.rawBound()) { RawPrograms1165.glUniform4fv(location, b); return; }
        if (LegacyPrograms.anyCurrent()) LegacyPrograms.uniformFv(location, 4, b);
        else GlStateManager._glUniform4(location, b);
    }

    public static void uniformMatrix2(int location, boolean transpose, FloatBuffer b) {
        if (RawPrograms1165.rawBound()) { RawPrograms1165.glUniformMatrix2fv(location, transpose, b); return; }
        if (LegacyPrograms.anyCurrent()) LegacyPrograms.uniformMatrix(location, 2, transpose, b);
        else GlStateManager._glUniformMatrix2(location, transpose, b);
    }

    public static void uniformMatrix3(int location, boolean transpose, FloatBuffer b) {
        if (RawPrograms1165.rawBound()) { RawPrograms1165.glUniformMatrix3fv(location, transpose, b); return; }
        if (LegacyPrograms.anyCurrent()) LegacyPrograms.uniformMatrix(location, 3, transpose, b);
        else GlStateManager._glUniformMatrix3(location, transpose, b);
    }

    public static void uniformMatrix4(int location, boolean transpose, FloatBuffer b) {
        if (RawPrograms1165.rawBound()) { RawPrograms1165.glUniformMatrix4fv(location, transpose, b); return; }
        if (LegacyPrograms.anyCurrent()) LegacyPrograms.uniformMatrix(location, 4, transpose, b);
        else GlStateManager._glUniformMatrix4(location, transpose, b);
    }
}
