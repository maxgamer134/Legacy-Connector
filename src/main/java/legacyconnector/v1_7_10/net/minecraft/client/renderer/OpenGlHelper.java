package legacyconnector.v1_7_10.net.minecraft.client.renderer;

import com.mojang.blaze3d.systems.RenderSystem;
import org.kylebeep.legacyconnector.compat.jdk.GlCompat;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** 1.7.10 OpenGlHelper: texture units, separate blending, and the lightmap coordinates used as vertex light. */
public class OpenGlHelper {
    public static int defaultTexUnit = 33984;
    public static int lightmapTexUnit = 33985;
    public static float lastBrightnessX;
    public static float lastBrightnessY;
    /**
     * True as on every machine 1.7.10 ran on: mods assume it (DragonAPI's shader registry returned null otherwise and its mods
     * failed to load). Shader programs are translated and run by GlCompat / LegacyPrograms.
     */
    public static boolean shadersSupported = true;
    public static boolean openGL21 = false;
    public static boolean framebufferSupported = true;
    public static boolean anisotropicFilteringSupported = true;

    /** The unit later GL_TEXTURE_2D switches and binds apply to (emulated, see RenderContext.setActiveTexture). */
    public static void setActiveTexture(int unit) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("OGH.setActiveTexture", unit);
        if (org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.recording() && org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.recordBind(null, false, () -> setActiveTexture(unit))) return;
        RenderContext.setActiveTexture(unit);
    }

    /** The unit later glTexCoordPointer calls and GL_TEXTURE_COORD_ARRAY switches mean: the texture's coordinates or the lightmap's. */
    public static void setClientActiveTexture(int unit) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.clientUnit(unit);
    }

    /** Legacy code sets the lightmap (block, sky) coordinates for full-bright or custom lighting. */
    public static void setLightmapTextureCoords(int unit, float blockLight, float skyLight) {
        if (unit == lightmapTexUnit) {
            lastBrightnessX = blockLight;
            lastBrightnessY = skyLight;
            // The lightmap texture matrix clamped the coordinates to 0..240 (16 steps of 16): the idiom 61680 (0xF0F0, the spider eyes light)
            // is block light 15. Packed as it is, the value is a negative short in the vertex's light attribute and the shader's clamp
            // reads it as the darkest light, so every glow layer written that way drew black (invisible when added).
            int block = Math.max(0, Math.min(240, (int) blockLight)), sky = Math.max(0, Math.min(240, (int) skyLight));
            int packed = block | sky << 16;
            // glMultiTexCoord is part of a display list: a list that lights its own glow keeps doing so at every call
            if (org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.recording()
                    && org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.record(() -> RenderContext.setForcedLight(packed))) return;
            RenderContext.setForcedLight(packed);
        }
    }

    public static void glBlendFunc(int srcRgb, int dstRgb, int srcAlpha, int dstAlpha) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("OGH.glBlendFunc", srcRgb, dstRgb, srcAlpha, dstAlpha);
        if (org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.recording() && org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.record(() -> glBlendFunc(srcRgb, dstRgb, srcAlpha, dstAlpha))) return;
        if (!RenderSystem.isOnRenderThread()) return; // as GL11.glBlendFunc: a block renderer on a chunk-building thread has nothing to draw into
        RenderContext.setBlendFunc(srcRgb, dstRgb, srcAlpha, dstAlpha);
        RenderContext.mcc$beforeGlChange(0x0BE1); // GL_BLEND_SRC
        RenderSystem.blendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
    }

    public static boolean isFramebufferEnabled() {
        return true;
    }

    /** Whether framebuffers are available (always on a modern GL context). */
    public static boolean func_153193_b() {
        return true;
    }

    // ------------------------------------------------------------------ GLSL programs (GL 2.0; 1.7.10 fell back to the ARB extension)
    // Virtual shader objects, translated to GLSL 1.50 when a program links and run when a draw uses them (see GlCompat, LegacyPrograms).

    public static int glCreateProgram() {
        return GlCompat.glCreateProgram();
    }

    public static int glCreateShader(int type) {
        return GlCompat.glCreateShader(type);
    }

    /** The source is the buffer's remaining bytes (1.7.10's ShaderLoader passes the file's bytes). */
    public static void glShaderSource(int shader, java.nio.ByteBuffer source) {
        GlCompat.glShaderSource(shader, source);
    }

    public static void glCompileShader(int shader) {
        GlCompat.glCompileShader(shader);
    }

    public static void glAttachShader(int program, int shader) {
        GlCompat.glAttachShader(program, shader);
    }

    public static void glLinkProgram(int program) {
        GlCompat.glLinkProgram(program);
    }

    public static int glGetShaderi(int shader, int pname) {
        return GlCompat.glGetShaderi(shader, pname);
    }

    public static String glGetShaderInfoLog(int shader, int maxLength) {
        return GlCompat.glGetShaderInfoLog(shader, maxLength);
    }

    public static int glGetProgrami(int program, int pname) {
        return GlCompat.glGetProgrami(program, pname);
    }

    public static String glGetProgramInfoLog(int program, int maxLength) {
        return GlCompat.glGetProgramInfoLog(program, maxLength);
    }

    public static void glDeleteProgram(int program) {
        GlCompat.glDeleteProgram(program);
    }

    public static void glDeleteShader(int shader) {
        GlCompat.glDeleteShader(shader);
    }

    /** The uniform's virtual location in a linked program; -1 when it has no such uniform. */
    public static int glGetUniformLocation(int program, CharSequence name) {
        return GlCompat.glGetUniformLocation(program, name);
    }

    /** Binds the program: legacy geometry drawn while it is bound is drawn through it (see LegacyProgramTypes). */
    public static void glUseProgram(int program) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("OGH.glUseProgram", program);
        GlCompat.glUseProgram(program);
    }

    // Uniforms of the current program, by the element type of the buffer.

    public static void glUniform1(int location, java.nio.IntBuffer values) {
        GlCompat.glUniform1vi(location, values);
    }

    public static void glUniform1(int location, java.nio.FloatBuffer values) {
        GlCompat.glUniform1vf(location, values);
    }

    public static void glUniform2(int location, java.nio.IntBuffer values) {
        GlCompat.glUniform2vi(location, values);
    }

    public static void glUniform2(int location, java.nio.FloatBuffer values) {
        GlCompat.glUniform2vf(location, values);
    }

    public static void glUniform3(int location, java.nio.IntBuffer values) {
        GlCompat.glUniform3vi(location, values);
    }

    public static void glUniform3(int location, java.nio.FloatBuffer values) {
        GlCompat.glUniform3vf(location, values);
    }

    public static void glUniform4(int location, java.nio.IntBuffer values) {
        GlCompat.glUniform4vi(location, values);
    }

    public static void glUniform4(int location, java.nio.FloatBuffer values) {
        GlCompat.glUniform4vf(location, values);
    }

    public static void glUniform1i(int location, int value) {
        GlCompat.glUniform1i(location, value);
    }

    public static void glUniformMatrix2(int location, boolean transpose, java.nio.FloatBuffer matrices) {
        GlCompat.glUniformMatrix2(location, transpose, matrices);
    }

    public static void glUniformMatrix3(int location, boolean transpose, java.nio.FloatBuffer matrices) {
        GlCompat.glUniformMatrix3(location, transpose, matrices);
    }

    public static int glGetAttribLocation(int program, CharSequence name) {
        return GlCompat.glGetAttribLocation(program, name);
    }

    /** Sets a 4x4 matrix uniform of the current program. */
    public static void glUniformMatrix4(int location, boolean transpose, java.nio.FloatBuffer matrices) {
        GlCompat.glUniformMatrix4(location, transpose, matrices);
    }

    // ------------------------------------------------------------------ framebuffer objects (GL 3.0 on every modern context)

    public static int func_153165_e() {
        return RenderSystem.isOnRenderThread() ? com.mojang.blaze3d.platform.GlStateManager.glGenFramebuffers() : -1;
    }

    public static int func_153185_f() {
        return RenderSystem.isOnRenderThread() ? com.mojang.blaze3d.platform.GlStateManager.glGenRenderbuffers() : -1;
    }

    public static int func_153167_i(int target) {
        return RenderSystem.isOnRenderThread() ? com.mojang.blaze3d.platform.GlStateManager.glCheckFramebufferStatus(target) : -1;
    }

    /**
     * Binds a framebuffer. Framebuffer 0 was the screen in 1.7.10; the modern game draws into its main render target instead, so
     * a mod "returning to the screen" gets that target.
     */
    public static void func_153171_g(int target, int framebuffer) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("OGH.func_153171_g", target, framebuffer);
        if (!RenderSystem.isOnRenderThread()) return;
        RenderContext.mcc$beforeTargetChange();
        boolean own = framebuffer != 0;
        if (framebuffer == 0) {
            var main = net.minecraft.client.Minecraft.getInstance().getMainRenderTarget();
            if (main != null) framebuffer = main.frameBufferId;
        }
        com.mojang.blaze3d.platform.GlStateManager._glBindFramebuffer(target, framebuffer);
        if (own) org.kylebeep.legacyconnector.v1_7_10.client.TickDrawing.ownTarget();
    }

    public static void func_153174_h(int framebuffer) {
        if (RenderSystem.isOnRenderThread()) com.mojang.blaze3d.platform.GlStateManager._glDeleteFramebuffers(framebuffer);
    }

    public static void func_153176_h(int target, int renderbuffer) {
        if (RenderSystem.isOnRenderThread()) org.kylebeep.legacyconnector.client.SharedDepth.bind(target, renderbuffer);
    }

    public static void func_153184_g(int renderbuffer) {
        if (RenderSystem.isOnRenderThread()) com.mojang.blaze3d.platform.GlStateManager._glDeleteRenderbuffers(renderbuffer);
    }

    public static void func_153186_a(int target, int internalFormat, int width, int height) {
        if (RenderSystem.isOnRenderThread()) com.mojang.blaze3d.platform.GlStateManager._glRenderbufferStorage(target, internalFormat, width, height);
    }

    public static void func_153188_a(int target, int attachment, int textureTarget, int texture, int level) {
        if (RenderSystem.isOnRenderThread()) com.mojang.blaze3d.platform.GlStateManager._glFramebufferTexture2D(target, attachment, textureTarget, texture, level);
    }

    public static void func_153190_b(int target, int attachment, int renderbufferTarget, int renderbuffer) {
        if (RenderSystem.isOnRenderThread()) {
            org.kylebeep.legacyconnector.client.SharedDepth.attach(target, attachment, renderbufferTarget, renderbuffer);
        }
    }

    // The framebuffer constants of the GL 3.0 branch 1.7.10 took on every machine this game runs on (no names in MCP).
    public static int field_153198_e = 36160; // GL_FRAMEBUFFER
    public static int field_153199_f = 36161; // GL_RENDERBUFFER
    public static int field_153200_g = 36064; // GL_COLOR_ATTACHMENT0
    public static int field_153201_h = 36096; // GL_DEPTH_ATTACHMENT
    public static int field_153202_i = 36053; // GL_FRAMEBUFFER_COMPLETE
    public static int field_153203_j = 36054; // GL_FRAMEBUFFER_INCOMPLETE_ATTACHMENT
    public static int field_153204_k = 36055; // GL_FRAMEBUFFER_INCOMPLETE_MISSING_ATTACHMENT
    public static int field_153205_l = 36059; // GL_FRAMEBUFFER_INCOMPLETE_DRAW_BUFFER
    public static int field_153206_m = 36060; // GL_FRAMEBUFFER_INCOMPLETE_READ_BUFFER
    // What a mod passes to glCreateShader, glGetShaderi and glGetProgrami (the same numbers in the GL 2.1 and the ARB branch).
    public static int GL_LINK_STATUS = 35714, GL_COMPILE_STATUS = 35713, GL_VERTEX_SHADER = 35633, GL_FRAGMENT_SHADER = 35632;
}
