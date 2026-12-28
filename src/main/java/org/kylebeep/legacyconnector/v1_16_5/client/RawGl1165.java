package org.kylebeep.legacyconnector.v1_16_5.client;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import java.nio.FloatBuffer;
import org.kylebeep.legacyconnector.core.glsl.LineStipple;
import org.kylebeep.legacyconnector.core.glsl.MatrixBuffers;
import org.joml.Matrix4f;
import org.kylebeep.legacyconnector.v1_16_5.migrate.GlFixed1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.TexGen1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.TexEnv1165;

/**
 * The GL 1.x matrix, colour and texture unit calls 1.16 mods make through the raw LWJGL classes ({@code GL11.glMatrixMode}, {@code glLoadMatrixf},
 * {@code glColor4f}, {@code GL13.glActiveTexture}, ...): 1.21.1's core profile has no matrix stacks or current colour, so they go where the
 * layer keeps those of 1.16's {@code RenderSystem} calls ({@link Render1165}: the model-view stack, the projection, the texture matrix of the
 * active unit; the shader colour), and the active unit through {@code GlStateManager} so its cache stays true.
 */
public final class RawGl1165 {
    private RawGl1165() {}

    /**
     * Raw {@code glPushAttrib(mask)}/{@code glPopAttrib()} (gone from the core profile: the driver call did nothing and the state was not restored): the
     * layer's attribute stack, which saves what 1.21.1 still has of the mask's groups ({@link GlAttributes1165}).
     */
    /**
     * Raw {@code glEnable}/{@code glDisable}/{@code glIsEnabled}: the user clip planes ({@code GL_CLIP_PLANE0..5}) are the layer's
     * ({@link GlFixed1165#clipEnable}: in the core profile they would switch on clip distances no 1.21.1 shader writes); any other capability is GL's.
     */
    public static void glEnable(int cap) {
        if (DisplayLists1165.recordState(() -> glEnable(cap))) return;
        if (GlFixed1165.clipEnable(cap, true) || fixedFunction(cap, true)) return;
        org.lwjgl.opengl.GL11.glEnable(cap);
    }

    public static void glDisable(int cap) {
        if (DisplayLists1165.recordState(() -> glDisable(cap))) return;
        if (GlFixed1165.clipEnable(cap, false) || fixedFunction(cap, false)) return;
        org.lwjgl.opengl.GL11.glDisable(cap);
    }

    public static boolean glIsEnabled(int cap) {
        if (cap >= 0x3000 && cap <= 0x3005) return GlFixed1165.clipEnabled(cap - 0x3000);
        if (cap == GL_FOG) return !Render1165.fogOff();
        if (cap >= GL_TEXTURE_GEN_S && cap <= GL_TEXTURE_GEN_Q) return GlFixed1165.texGenEnabled(TexGen1165.values()[cap - GL_TEXTURE_GEN_S]);
        if (cap == GL_TEXTURE_2D) return TexEnv1165.texture2D();
        if (cap == 0x0BC0) return AlphaTest1165.on(); // GL_ALPHA_TEST: also what RenderSystem switched
        if (cap == GL_LINE_STIPPLE) return LineStipple.enabled();
        if (fixedFunctionCap(cap)) return ENABLED.contains(cap);
        return org.lwjgl.opengl.GL11.glIsEnabled(cap);
    }

    static final int GL_LINE_STIPPLE = 0x0B24, GL_TEXTURE_2D = 0x0DE1;
    static final int GL_FOG = 0x0B60, GL_TEXTURE_GEN_S = 0x0C60, GL_TEXTURE_GEN_Q = 0x0C63;

    /** The fixed-function capabilities a 1.16 mod switched with raw calls, as {@code glIsEnabled} answers them (GL's initial state: all off). */
    private static final java.util.Set<Integer> ENABLED = new java.util.HashSet<>();

    /**
     * A capability the core profile does not have (GL_INVALID_ENUM there): fog and texture generation switch the layer's state as 1.16's
     * {@code RenderSystem} switches did, and the line stipple is applied to the line draws ({@link LineStipple}); the rest (alpha test, lighting and its lights, colour material, normalize, rescale normal, the stipples,
     * point smoothing, the evaluator maps, 1D/2D texturing) are what the render types and the fixed-function programs decide, as 1.16's
     * {@code RenderSystem.enableAlphaTest()} and the like are no-ops here; they are remembered for {@code glIsEnabled}. False for a core capability.
     */
    static boolean fixedFunction(int cap, boolean on) {
        if (cap == GL_FOG) {
            if (on) Render1165.enableFog();
            else Render1165.noFog();
            return true;
        }
        if (cap >= GL_TEXTURE_GEN_S && cap <= GL_TEXTURE_GEN_Q) {
            TexGen1165 coord = TexGen1165.values()[cap - GL_TEXTURE_GEN_S];
            if (on) GlFixed1165.enableTexGen(coord);
            else GlFixed1165.disableTexGen(coord);
            return true;
        }
        if (!fixedFunctionCap(cap)) return false;
        if (cap == GL_LINE_STIPPLE) LineStipple.enable(on);
        if (cap == 0x0BC0) AlphaTest1165.cap(on); // GL_ALPHA_TEST
        if (cap == GL_TEXTURE_2D) TexEnv1165.texture2D(on); // per unit, for the multi-texture program
        if (on) ENABLED.add(cap);
        else ENABLED.remove(cap);
        return true;
    }

    /** The remembered switches, for {@code glPushAttrib}. */
    static java.util.Set<Integer> caps() {
        return ENABLED.isEmpty() ? java.util.Set.of() : new java.util.HashSet<>(ENABLED);
    }

    /** {@code glPopAttrib}: every switch ({@code GL_ENABLE_BIT}), or the lighting ones ({@code GL_LIGHTING_BIT}). Texturing is the texture environment's. */
    static void restoreCaps(java.util.Set<Integer> saved, boolean all) {
        java.util.function.IntPredicate kept = cap -> cap == GL_TEXTURE_2D || !all && cap != 0x0B50 && cap != 0x0B57 && (cap < 0x4000 || cap > 0x4007);
        ENABLED.removeIf(cap -> !kept.test(cap));
        for (int cap : saved) if (!kept.test(cap)) ENABLED.add(cap);
    }

    static boolean fixedFunctionCap(int cap) {
        return switch (cap) {
            case 0x0BC0, // GL_ALPHA_TEST
                 0x0B50, // GL_LIGHTING
                 0x0B57, // GL_COLOR_MATERIAL
                 0x0BA1, // GL_NORMALIZE
                 0x803A, // GL_RESCALE_NORMAL
                 0x0B24, // GL_LINE_STIPPLE
                 0x0B42, // GL_POLYGON_STIPPLE
                 0x0B10, // GL_POINT_SMOOTH
                 0x0D80, // GL_AUTO_NORMAL
                 0x0DE0, // GL_TEXTURE_1D
                 0x0DE1 // GL_TEXTURE_2D
                    -> true;
            default -> (cap >= 0x4000 && cap <= 0x4007) // GL_LIGHT0..7
                    || (cap >= 0x0D90 && cap <= 0x0D98) // GL_MAP1_*
                    || (cap >= 0x0DB0 && cap <= 0x0DB8); // GL_MAP2_*
        };
    }

    /** Raw {@code glShadeModel}: gone from the core profile; the layer keeps it for the mods' own draws ({@link ShadeModel1165}). */
    public static void glShadeModel(int mode) {
        if (DisplayLists1165.recordState(() -> glShadeModel(mode))) return;
        ShadeModel1165.shadeModel(mode);
    }

    /**
     * Raw {@code glLineWidth}: the core profile accepts only 1 for lines GL draws (a wider one was a GL error and changed nothing; JEI 1.16's ghost
     * drag sets 2); kept as the line width 1.21.1's line shaders read ({@code RenderSystem.lineWidth}, as 1.16's {@code GlStateManager._lineWidth}
     * maps), recorded by a list being compiled.
     */
    public static void glLineWidth(float width) {
        if (DisplayLists1165.recordState(() -> glLineWidth(width))) return;
        com.mojang.blaze3d.systems.RenderSystem.lineWidth(width);
    }

    /** Raw {@code glLineStipple}: gone from the core profile; line draws made while the stipple is on are cut by it ({@link LineStipple}). */
    public static void glLineStipple(int factor, short pattern) {
        if (DisplayLists1165.recordState(() -> glLineStipple(factor, pattern))) return;
        LineStipple.set(factor, pattern);
    }

    public static void glPushAttrib(int mask) {
        if (DisplayLists1165.recordState(() -> glPushAttrib(mask))) return;
        GlAttributes1165.push(mask);
    }

    public static void glPopAttrib() {
        if (DisplayLists1165.recordState(() -> glPopAttrib())) return;
        GlAttributes1165.pop();
    }

    /**
     * Raw {@code glTexEnvi}/{@code glTexEnvf}/{@code glTexEnvfv}: the texture environment is gone from the core profile. Each unit's is kept
     * ({@link TexEnv1165}) and drawn by the multi-texture program (a format with texture coordinates for units 1 and 2); single-texture draws
     * modulate as before. {@code glGetTexEnvi} answers what was set.
     */
    public static void glTexEnvi(int target, int pname, int param) {
        if (DisplayLists1165.recordState(() -> glTexEnvi(target, pname, param))) return;
        TexEnv1165.set(target, pname, (float) param);
    }

    public static void glTexEnvf(int target, int pname, float param) {
        if (DisplayLists1165.recordState(() -> glTexEnvf(target, pname, param))) return;
        TexEnv1165.set(target, pname, param);
    }

    public static void glTexEnvfv(int target, int pname, FloatBuffer params) {
        float[] v = new float[Math.min(4, params.remaining())];
        for (int i = 0; i < v.length; i++) v[i] = params.get(params.position() + i);
        glTexEnvfv(target, pname, v);
    }

    public static void glTexEnvfv(int target, int pname, float[] params) {
        float[] v = params.clone();
        if (DisplayLists1165.recordState(() -> glTexEnvfv(target, pname, v))) return;
        TexEnv1165.set(target, pname, v);
    }

    /** Raw {@code glGetTexEnvi}: what the active unit was set to ({@code GL_MODULATE} at first). */
    public static int glGetTexEnvi(int target, int pname) {
        return TexEnv1165.get(target, pname);
    }

    public static void glMatrixMode(int mode) {
        if (DisplayLists1165.recordState(() -> glMatrixMode(mode))) return;
        Render1165.matrixMode(mode);
    }

    public static void glPushMatrix() {
        if (DisplayLists1165.recordState(() -> glPushMatrix())) return;
        Render1165.pushMatrix();
    }

    public static void glPopMatrix() {
        if (DisplayLists1165.recordState(() -> glPopMatrix())) return;
        Render1165.popMatrix();
    }

    public static void glLoadIdentity() {
        if (DisplayLists1165.recordState(() -> glLoadIdentity())) return;
        Render1165.loadIdentity();
    }

    /**
     * {@code glLoadMatrixf}: sixteen floats in column order replace the current matrix. Read through {@link MatrixBuffers}: LWJGL 2 took heap
     * buffers, which JOML's raw-address path would read at a wrong address.
     */
    public static void glLoadMatrixf(FloatBuffer m) {
        loadMatrix(MatrixBuffers.read(m));
    }

    public static void glLoadMatrixf(float[] m) {
        loadMatrix(new Matrix4f().set(m));
    }

    public static void glLoadMatrixd(java.nio.DoubleBuffer m) {
        loadMatrix(matrix(m));
    }

    public static void glMultMatrixf(FloatBuffer m) {
        multMatrix(MatrixBuffers.read(m));
    }

    public static void glMultMatrixf(float[] m) {
        multMatrix(new Matrix4f().set(m));
    }

    public static void glMultMatrixd(java.nio.DoubleBuffer m) {
        multMatrix(matrix(m));
    }

    /** A matrix load, the matrix read when the call was made (a list records its values, as GL). */
    private static void loadMatrix(Matrix4f m) {
        if (DisplayLists1165.recordState(() -> loadMatrix(m))) return;
        Render1165.loadIdentity();
        Render1165.multMatrix(new Matrix4f(m));
    }

    private static void multMatrix(Matrix4f m) {
        if (DisplayLists1165.recordState(() -> multMatrix(m))) return;
        Render1165.multMatrix(new Matrix4f(m));
    }

    private static Matrix4f matrix(java.nio.DoubleBuffer m) {
        return MatrixBuffers.read(m);
    }

    public static void glTranslatef(float x, float y, float z) {
        if (DisplayLists1165.recordState(() -> glTranslatef(x, y, z))) return;
        Render1165.translatef(x, y, z);
    }

    public static void glTranslated(double x, double y, double z) {
        if (DisplayLists1165.recordState(() -> glTranslated(x, y, z))) return;
        Render1165.translated(x, y, z);
    }

    public static void glScalef(float x, float y, float z) {
        if (DisplayLists1165.recordState(() -> glScalef(x, y, z))) return;
        Render1165.scalef(x, y, z);
    }

    public static void glScaled(double x, double y, double z) {
        if (DisplayLists1165.recordState(() -> glScaled(x, y, z))) return;
        Render1165.scaled(x, y, z);
    }

    public static void glRotatef(float angle, float x, float y, float z) {
        if (DisplayLists1165.recordState(() -> glRotatef(angle, x, y, z))) return;
        Render1165.rotatef(angle, x, y, z);
    }

    public static void glRotated(double angle, double x, double y, double z) {
        if (DisplayLists1165.recordState(() -> glRotated(angle, x, y, z))) return;
        Render1165.rotatef((float) angle, (float) x, (float) y, (float) z);
    }

    /** {@code glOrtho}: GL's orthographic matrix multiplied onto the current one. */
    public static void glOrtho(double left, double right, double bottom, double top, double near, double far) {
        if (DisplayLists1165.recordState(() -> glOrtho(left, right, bottom, top, near, far))) return;
        Render1165.multMatrix(new Matrix4f().setOrtho((float) left, (float) right, (float) bottom, (float) top, (float) near, (float) far));
    }

    /** {@code glFrustum}: GL's perspective matrix multiplied onto the current one. */
    public static void glFrustum(double left, double right, double bottom, double top, double near, double far) {
        if (DisplayLists1165.recordState(() -> glFrustum(left, right, bottom, top, near, far))) return;
        Render1165.multMatrix(new Matrix4f().setFrustum((float) left, (float) right, (float) bottom, (float) top, (float) near, (float) far));
    }

    /**
     * Raw {@code glColor}: inside {@code glBegin} the colour of the vertices that follow; outside, GL's current colour
     * ({@link org.kylebeep.legacyconnector.core.glsl.GlCurrentColour}: the mod's own draws without colours per vertex take it, the game's draws
     * are not tinted), recorded by a list being compiled.
     */
    public static void glColor4f(float r, float g, float b, float a) {
        if (Immediate1165.color(r, g, b, a)) return;
        if (DisplayLists1165.recordState(() -> glColor4f(r, g, b, a))) return;
        org.kylebeep.legacyconnector.core.glsl.GlCurrentColour.set(r, g, b, a);
    }

    public static void glColor3f(float r, float g, float b) {
        glColor4f(r, g, b, 1.0F);
    }

    public static void glColor4ub(byte r, byte g, byte b, byte a) {
        glColor4f((r & 255) / 255.0F, (g & 255) / 255.0F, (b & 255) / 255.0F, (a & 255) / 255.0F);
    }

    public static void glColor4d(double r, double g, double b, double a) {
        glColor4f((float) r, (float) g, (float) b, (float) a);
    }

    // ------------------------------------------------------------------ matrix queries

    static final int GL_MODELVIEW_MATRIX = 0x0BA6, GL_PROJECTION_MATRIX = 0x0BA7, GL_TEXTURE_MATRIX = 0x0BA8;

    /**
     * The matrix {@code glGet*(pname)} asks for, or null for any other query: the core profile has no matrix queries (it answered nothing, and a
     * mod that builds its transform on the read-back model-view, as one that draws its own vertex buffers does, drew nowhere). The model-view
     * the game draws with now (in 1.21.1 it holds what 1.16 kept in the pose stack it handed out, and the pose stack does not: the product a
     * mod forms is the same), the projection, the texture matrix of the active unit.
     */
    static Matrix4f queried(int pname) {
        return switch (pname) {
            case GL_MODELVIEW_MATRIX -> new Matrix4f(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix());
            case GL_PROJECTION_MATRIX -> new Matrix4f(com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrix());
            case GL_TEXTURE_MATRIX -> new Matrix4f(GlFixed1165.textureMatrix());
            default -> null;
        };
    }

    /**
     * The fixed-function value {@code glGet*(pname)} asks for (one, or four for a colour), or null for state GL still has. The core profile answered
     * nothing: a renderer that saves the current colour, the alpha test or the shade model and puts it back afterwards put back zeros (Universal Mod
     * Core draws everything after its models in a colour of alpha 0).
     */
    static float[] fixed(int pname) {
        switch (pname) {
            case 0x0B00: return RenderSystem.getShaderColor().clone(); // GL_CURRENT_COLOR
            case 0x0B21: return new float[] {RenderSystem.getShaderLineWidth()}; // GL_LINE_WIDTH
            case 0x0B25: return new float[] {LineStipple.pattern()}; // GL_LINE_STIPPLE_PATTERN
            case 0x0B26: return new float[] {LineStipple.factor()}; // GL_LINE_STIPPLE_REPEAT
            case 0x0B54: return new float[] {ShadeModel1165.get()}; // GL_SHADE_MODEL
            case 0x0BA0: return new float[] {Render1165.matrixMode()}; // GL_MATRIX_MODE
            case 0x0BC1: return new float[] {AlphaTest1165.func()}; // GL_ALPHA_TEST_FUNC
            case 0x0BC2: return new float[] {AlphaTest1165.ref()}; // GL_ALPHA_TEST_REF
            case 0x0B62: return new float[] {GlState1165.fogDensityValue()}; // GL_FOG_DENSITY
            case 0x0B63: return new float[] {RenderSystem.getShaderFogStart()}; // GL_FOG_START
            case 0x0B64: return new float[] {RenderSystem.getShaderFogEnd()}; // GL_FOG_END
            case 0x0B65: return new float[] {GlState1165.fogEquation()}; // GL_FOG_MODE
            case 0x0B66: return RenderSystem.getShaderFogColor().clone(); // GL_FOG_COLOR
            default:
        }
        if (pname == GL_FOG || pname >= GL_TEXTURE_GEN_S && pname <= GL_TEXTURE_GEN_Q || pname >= 0x3000 && pname <= 0x3005 || fixedFunctionCap(pname)) {
            return new float[] {glIsEnabled(pname) ? 1.0F : 0.0F};
        }
        return null;
    }

    /** GL's conversion to integers: colours map 1 to the largest one, other values are rounded. */
    private static int integer(int pname, float value) {
        return pname == 0x0B00 || pname == 0x0B66 || pname == 0x0BC2 ? (int) (value * 2147483647.0D) : Math.round(value);
    }

    public static int glGetInteger(int pname) {
        float[] v = fixed(pname);
        return v == null ? org.lwjgl.opengl.GL11.glGetInteger(pname) : integer(pname, v[0]);
    }

    public static float glGetFloat(int pname) {
        float[] v = fixed(pname);
        return v == null ? org.lwjgl.opengl.GL11.glGetFloat(pname) : v[0];
    }

    public static double glGetDouble(int pname) {
        float[] v = fixed(pname);
        return v == null ? org.lwjgl.opengl.GL11.glGetDouble(pname) : v[0];
    }

    public static boolean glGetBoolean(int pname) {
        float[] v = fixed(pname);
        return v == null ? org.lwjgl.opengl.GL11.glGetBoolean(pname) : v[0] != 0.0F;
    }

    public static void glGetIntegerv(int pname, java.nio.IntBuffer out) {
        float[] v = fixed(pname);
        if (v == null) org.lwjgl.opengl.GL11.glGetIntegerv(pname, out);
        else for (int i = 0; i < v.length; i++) out.put(out.position() + i, integer(pname, v[i]));
    }

    public static void glGetIntegerv(int pname, int[] out) {
        float[] v = fixed(pname);
        if (v == null) org.lwjgl.opengl.GL11.glGetIntegerv(pname, out);
        else for (int i = 0; i < v.length; i++) out[i] = integer(pname, v[i]);
    }

    public static void glGetFloatv(int pname, FloatBuffer out) {
        float[] v = fixed(pname);
        if (v != null) {
            for (int i = 0; i < v.length; i++) out.put(out.position() + i, v[i]);
            return;
        }
        Matrix4f m = queried(pname);
        if (m != null) MatrixBuffers.put(m, out);
        else org.lwjgl.opengl.GL11.glGetFloatv(pname, out);
    }

    public static void glGetFloatv(int pname, float[] out) {
        float[] v = fixed(pname);
        if (v != null) {
            System.arraycopy(v, 0, out, 0, v.length);
            return;
        }
        Matrix4f m = queried(pname);
        if (m != null) m.get(out);
        else org.lwjgl.opengl.GL11.glGetFloatv(pname, out);
    }

    public static void glGetDoublev(int pname, java.nio.DoubleBuffer out) {
        Matrix4f m = queried(pname);
        if (m == null) {
            org.lwjgl.opengl.GL11.glGetDoublev(pname, out);
            return;
        }
        float[] f = m.get(new float[16]);
        for (int i = 0; i < 16; i++) out.put(out.position() + i, f[i]);
    }

    public static void glGetDoublev(int pname, double[] out) {
        Matrix4f m = queried(pname);
        if (m == null) {
            org.lwjgl.opengl.GL11.glGetDoublev(pname, out);
            return;
        }
        float[] f = m.get(new float[16]);
        for (int i = 0; i < 16; i++) out[i] = f[i];
    }

    /** Raw {@code glBindTexture}: a 2D texture also goes to the shader texture slot of the active unit ({@code Render1165.bindTexture}). */
    public static void glBindTexture(int target, int texture) {
        if (DisplayLists1165.recordState(() -> glBindTexture(target, texture))) return;
        if (target == org.lwjgl.opengl.GL11.GL_TEXTURE_2D) Render1165.bindTexture(texture);
        else org.lwjgl.opengl.GL11.glBindTexture(target, texture);
    }

    public static void glActiveTexture(int unit) {
        if (DisplayLists1165.recordState(() -> glActiveTexture(unit))) return;
        GlStateManager._activeTexture(unit);
    }
}
