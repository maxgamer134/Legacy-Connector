package org.kylebeep.legacyconnector.v1_16_5.migrate;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import java.nio.FloatBuffer;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;

/**
 * 1.16 {@code GlStateManager} members of the fixed-function pipeline 1.17 replaced with shaders (round 10, blaze3d rows). Where 1.17 keeps the state
 * (fog, line width, texture bindings) the member answers or sets it. Texture coordinate generation and the texture matrix are kept per texture
 * unit and drawn by the fixed-function programs of 1.16 render types ({@link #texProj}); client-side vertex arrays are drawn by raw draws
 * ({@code ClientArrays1165}); the game's two lights as a mod sets them ({@code glLight}) light the fixed-function programs ({@code GameLights}), as the other removed switches do ({@code Render1165.none}): what the mod
 * drew with them is drawn without that state, or (client arrays) not at all.
 */
public final class GlFixed1165 {
    private GlFixed1165() {}

    // ---- texture coordinate generation and the texture matrix (drawn by the fixed-function programs)

    public static final int GL_EYE_LINEAR = 0x2400, GL_OBJECT_LINEAR = 0x2401, GL_TEXTURE_GEN_MODE = 0x2500, GL_OBJECT_PLANE = 0x2501, GL_EYE_PLANE = 0x2502;
    private static final int GL_TEXTURE0 = 0x84C0, UNITS = 8;

    /**
     * GL's texture coordinate generation and texture matrix of one texture unit (each unit has its own): per coordinate S, T, R, Q the switch, the mode
     * and the object and eye planes (the eye plane as GL keeps it: multiplied by the inverse of the model-view matrix of the call), and the texture
     * matrix stack. GL's initial state: off, eye linear, planes S (1, 0, 0, 0) and T (0, 1, 0, 0), R and Q zero, the identity matrix.
     */
    static final class TexUnit {
        final boolean[] on = new boolean[4];
        final int[] mode = {GL_EYE_LINEAR, GL_EYE_LINEAR, GL_EYE_LINEAR, GL_EYE_LINEAR};
        // (joml's new Vector4f() is (0, 0, 0, 1): GL's R and Q planes are zero)
        final Vector4f[] object = {new Vector4f(1, 0, 0, 0), new Vector4f(0, 1, 0, 0), new Vector4f(0, 0, 0, 0), new Vector4f(0, 0, 0, 0)};
        final Vector4f[] eye = {new Vector4f(1, 0, 0, 0), new Vector4f(0, 1, 0, 0), new Vector4f(0, 0, 0, 0), new Vector4f(0, 0, 0, 0)};
        final Matrix4fStack texture = new Matrix4fStack(32);
    }

    private static final TexUnit[] TEX_UNITS = new TexUnit[UNITS];

    /** The state of the active texture unit (1.16's {@code activeTexture}; 1.21.1's {@code GlStateManager} keeps the unit). */
    static TexUnit unit() {
        int i = 0;
        try {
            i = GlStateManager._getActiveTexture() - GL_TEXTURE0;
        } catch (RuntimeException | LinkageError e) {
            // no GL state (unit tests): unit 0
        }
        return unit(i);
    }

    static TexUnit unit(int i) {
        if (i < 0 || i >= UNITS) i = 0;
        TexUnit u = TEX_UNITS[i];
        if (u == null) TEX_UNITS[i] = u = new TexUnit();
        return u;
    }

    public static void enableTexGen(TexGen1165 coord) {
        unit().on[coord.ordinal()] = true;
    }

    /** Whether the active unit generates {@code coord} ({@code glIsEnabled(GL_TEXTURE_GEN_*)}). */
    public static boolean texGenEnabled(TexGen1165 coord) {
        return unit().on[coord.ordinal()];
    }

    public static void disableTexGen(TexGen1165 coord) {
        unit().on[coord.ordinal()] = false;
    }

    public static void texGenMode(TexGen1165 coord, int mode) {
        unit().mode[coord.ordinal()] = mode;
    }

    public static void texGenParam(TexGen1165 coord, int pname, FloatBuffer params) {
        if (params == null || params.remaining() < 4) return;
        int p = params.position();
        texGenPlane(unit(), coord.ordinal(), pname, new Vector4f(params.get(p), params.get(p + 1), params.get(p + 2), params.get(p + 3)), modelView());
    }

    public static void texGenParam(TexGen1165 coord, int pname, int param) {
        if (pname == GL_TEXTURE_GEN_MODE) texGenMode(coord, param);
    }

    /** {@code glTexGen(coord, GL_OBJECT_PLANE | GL_EYE_PLANE, plane)} with {@code modelView} the model-view matrix of the call. */
    static void texGenPlane(TexUnit u, int coord, int pname, Vector4f plane, Matrix4f modelView) {
        if (pname == GL_OBJECT_PLANE) u.object[coord].set(plane);
        else if (pname == GL_EYE_PLANE) {
            // GL stores p * M^-1 (a row vector): the plane in eye coordinates
            Matrix4f inverse = new Matrix4f(modelView).invert();
            u.eye[coord].set(plane).mulTranspose(inverse);
        }
    }

    private static Matrix4f modelView() {
        return new Matrix4f(RenderSystem.getModelViewMatrix());
    }

    /** Unit {@code i}'s texture matrix, as the multi-texture program applies it to the unit's coordinate set. */
    public static Matrix4f textureMatrix(int i) {
        return new Matrix4f(unit(i).texture);
    }

    /** 1.16's texture matrix of the active unit ({@code matrixMode(GL_TEXTURE)} and the matrix calls after it). */
    public static Matrix4fStack textureMatrix() {
        return unit().texture;
    }

    /**
     * The projective texture coordinates of the fixed-function programs for unit 0 ({@code FixedFunctionPrograms.texProj}: (s, t, r, q) = a * (u, v, 0,
     * 1) + b * (position, 1)) with {@code modelView} the model-view matrix of the draw: a generated coordinate is its plane applied to the object
     * position (object linear) or to the eye position (eye linear), another one the vertex's coordinate; then the texture matrix, as GL does. Null when
     * neither generation nor the texture matrix changes anything (plain texturing). A coordinate in another generation mode (sphere, normal or
     * reflection map: from the normal, not a plane) keeps the vertex's coordinate.
     */
    public static Matrix4f[] texProj(Matrix4f modelView) {
        return texProj(unit(0), modelView);
    }

    static Matrix4f[] texProj(TexUnit u, Matrix4f modelView) {
        boolean any = false;
        Matrix4f a = new Matrix4f();
        Matrix4f b = new Matrix4f().zero();
        for (int i = 0; i < 4; i++) {
            if (!u.on[i]) continue;
            if (u.mode[i] == GL_OBJECT_LINEAR) {
                b.setRow(i, u.object[i]);
            } else if (u.mode[i] == GL_EYE_LINEAR) {
                // the eye plane applied to the eye position ModelViewMat * position: the plane times ModelViewMat, applied to the position
                b.setRow(i, new Vector4f(u.eye[i]).mul(new Matrix4f(modelView).transpose()));
            } else continue;
            a.setRow(i, new Vector4f(0, 0, 0, 0));
            any = true;
        }
        Matrix4f t = new Matrix4f(u.texture); // the current matrix as a plain one (a stack never equals a plain matrix)
        if (!any && t.equals(new Matrix4f())) return null;
        // setRow keeps the matrices' cached properties (identity): recompute them, or multiplication takes a shortcut
        a.determineProperties();
        b.determineProperties();
        t.determineProperties();
        return new Matrix4f[] {t.mul(a, new Matrix4f()), t.mul(b, new Matrix4f())};
    }

    /** Whether unit 0 generates both S and T (a draw without texture coordinates is textured by them). */
    public static boolean generatesST() {
        TexUnit u = unit(0);
        return generated(u, 0) && generated(u, 1);
    }

    private static boolean generated(TexUnit u, int i) {
        return u.on[i] && (u.mode[i] == GL_OBJECT_LINEAR || u.mode[i] == GL_EYE_LINEAR);
    }

    // ---- client-side vertex arrays (drawn by raw draws) and the game's lights (drawn by the fixed-function programs)

    /** {@code _vertexPointer}: GL 1.x client-side arrays, drawn by raw draws ({@code ClientArrays1165}). */
    public static void vertexPointer(int size, int type, int stride, long pointer) {
        org.kylebeep.legacyconnector.v1_16_5.client.ClientArrays1165.glVertexPointer(size, type, stride, pointer);
    }

    public static void colorPointer(int size, int type, int stride, long pointer) {
        org.kylebeep.legacyconnector.v1_16_5.client.ClientArrays1165.glColorPointer(size, type, stride, pointer);
    }

    /** {@code _light}: the game's two lights as a mod recolours or moves them ({@code GameLights}), drawn by the fixed-function programs. */
    public static void light(int light, int pname, FloatBuffer params) {
        if (params == null || params.remaining() < 4) return;
        int p = params.position();
        org.kylebeep.legacyconnector.core.glsl.GameLights.light(light, pname,
                new float[] {params.get(p), params.get(p + 1), params.get(p + 2), params.get(p + 3)}, modelView());
    }

    public static void light(int light, int pname, float[] params) {
        org.kylebeep.legacyconnector.core.glsl.GameLights.light(light, pname, params, modelView());
    }

    /** {@code _lightModel}: the light model's ambient colour. */
    public static void lightModel(int pname, FloatBuffer params) {
        if (params == null || params.remaining() < 4) return;
        int p = params.position();
        org.kylebeep.legacyconnector.core.glsl.GameLights.lightModel(pname, new float[] {params.get(p), params.get(p + 1), params.get(p + 2), params.get(p + 3)});
    }

    public static void lightModel(int pname, float[] params) {
        org.kylebeep.legacyconnector.core.glsl.GameLights.lightModel(pname, params);
    }

    // ---- state 1.17 keeps

    /** 1.16 {@code GlStateManager.FOG}: the fog the game draws with now (1.17's shader fog is linear; "no fog" starts beyond every distance). */
    public static FogState1165 fog() {
        FogState1165 fog = new FogState1165();
        float start = RenderSystem.getShaderFogStart();
        float end = RenderSystem.getShaderFogEnd();
        fog.enable.setEnabled(start < Float.MAX_VALUE / 2.0F && start <= end);
        fog.start = start;
        fog.end = end;
        return fog;
    }

    /** 1.16 {@code _lineWidth(width)}: 1.17 draws lines with its line shaders, which take the width from {@code RenderSystem}. */
    public static void lineWidth(float width) {
        RenderSystem.lineWidth(width);
    }

    /** 1.16 {@code getActiveTextureName()}: the texture bound to the active unit. */
    public static int activeTextureName() {
        return GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
    }

    // ---- Forge 36's lightmap coordinates of the last multiTexCoord2f call

    private static float lastBrightnessX;
    private static float lastBrightnessY;

    /**
     * 1.16 {@code glMultiTexCoord2f(target, s, t)}: the fixed-function vertex attribute is gone (1.17 passes light per vertex); Forge 36 remembered the
     * coordinates set for the lightmap unit ({@code GL_TEXTURE1}) in {@code GlStateManager.lastBrightnessX/Y}, which mods read to restore them.
     */
    public static void multiTexCoord2f(int target, float s, float t) {
        int unit = target - 0x84C0; // GL_TEXTURE0
        if (unit >= 0 && unit < CURRENT_TEX.length) {
            CURRENT_TEX[unit][0] = s;
            CURRENT_TEX[unit][1] = t;
        }
        if (target == 0x84C1) {
            lastBrightnessX = s;
            lastBrightnessY = t;
        }
    }

    /** GL's current texture coordinate of units 0 (texture), 1 (overlay) and 2 (lightmap): what a draw without that attribute read. */
    private static final float[][] CURRENT_TEX = new float[3][2];

    /** The current s coordinate of texture unit {@code unit} ({@code glMultiTexCoord2f}; 0 before any call, as GL started). */
    public static float currentTexCoordS(int unit) {
        return unit >= 0 && unit < CURRENT_TEX.length ? CURRENT_TEX[unit][0] : 0.0F;
    }

    /** The current t coordinate of texture unit {@code unit}. */
    public static float currentTexCoordT(int unit) {
        return unit >= 0 && unit < CURRENT_TEX.length ? CURRENT_TEX[unit][1] : 0.0F;
    }

    /** Forge 36 {@code GlStateManager.lastBrightnessX}. */
    public static float lastBrightnessX() {
        return lastBrightnessX;
    }

    /** Forge 36 {@code GlStateManager.lastBrightnessY}. */
    public static float lastBrightnessY() {
        return lastBrightnessY;
    }

    /** A mod writes {@code GLX.lastBrightnessX/Y} (1.14) back after it changed the light. */
    public static void lastBrightnessX(float value) {
        lastBrightnessX = value;
    }

    public static void lastBrightnessY(float value) {
        lastBrightnessY = value;
    }

    // ------------------------------------------------------------------ clip planes

    /** User clip planes ({@code glClipPlane}) in eye space, and which of {@code GL_CLIP_PLANE0..5} are on. */
    private static final float[][] CLIP = new float[6][4];
    private static int clipMask;

    /**
     * {@code glClipPlane}: the plane (a, b, c, d) in the coordinates of the current model-view, kept in eye space as GL does (multiplied by the
     * inverse of the model-view at the call), so later matrix changes do not move it. The core profile has no {@code glClipPlane} (LWJGL aborted
     * the JVM); the fixed-function programs of 1.16 render types clip with it ({@link #clip}).
     */
    public static void clipPlane(int plane, double a, double b, double c, double d) {
        clipPlane(plane, a, b, c, d, new Matrix4f(RenderSystem.getModelViewMatrix()));
    }

    /** {@link #clipPlane(int, double, double, double, double)} under the model-view {@code m}. */
    static void clipPlane(int plane, double a, double b, double c, double d, Matrix4f m) {
        int index = plane - 0x3000;
        if (index < 0 || index >= 6) return;
        Vector4f v = new Vector4f((float) a, (float) b, (float) c, (float) d);
        if (Math.abs(m.determinant()) > 1e-20) m.invert().transformTranspose(v);
        CLIP[index][0] = v.x;
        CLIP[index][1] = v.y;
        CLIP[index][2] = v.z;
        CLIP[index][3] = v.w;
    }

    public static void clipPlane(int plane, java.nio.DoubleBuffer equation) {
        int p = equation.position();
        clipPlane(plane, equation.get(p), equation.get(p + 1), equation.get(p + 2), equation.get(p + 3));
    }

    public static void clipPlane(int plane, double[] equation) {
        clipPlane(plane, equation[0], equation[1], equation[2], equation[3]);
    }

    /** {@code glEnable}/{@code glDisable} of {@code GL_CLIP_PLANE0..5}: false for any other capability. */
    public static boolean clipEnable(int cap, boolean on) {
        int index = cap - 0x3000;
        if (index < 0 || index >= 6) return false;
        clipMask = on ? clipMask | 1 << index : clipMask & ~(1 << index);
        return true;
    }

    public static boolean clipEnabled(int index) {
        return (clipMask & 1 << index) != 0;
    }

    /** The planes that are on, written to {@code out} (a, b, c, d each); answers how many (0: none). No allocation ({@code ClipMesh}). */
    public static int planes(float[][] out) {
        if (clipMask == 0) return 0;
        int n = 0;
        for (int i = 0; i < 6; i++) {
            if ((clipMask & 1 << i) == 0) continue;
            System.arraycopy(CLIP[i], 0, out[n++], 0, 4);
        }
        return n;
    }

    /** The planes that are on as the programs' columns (four in the first matrix, two in the second, an off plane (0, 0, 0, 1)); null: none on. */
    public static Matrix4f[] clip() {
        if (clipMask == 0) return null;
        float[] m = new float[32];
        for (int i = 0; i < 8; i++) {
            boolean on = i < 6 && (clipMask & 1 << i) != 0;
            for (int k = 0; k < 4; k++) m[i * 4 + k] = on ? CLIP[i][k] : (k == 3 ? 1.0F : 0.0F);
        }
        return new Matrix4f[] {new Matrix4f().set(m, 0), new Matrix4f().set(m, 16)};
    }
}
