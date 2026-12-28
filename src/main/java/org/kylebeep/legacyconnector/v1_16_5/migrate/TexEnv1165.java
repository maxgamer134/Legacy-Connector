package org.kylebeep.legacyconnector.v1_16_5.migrate;

/**
 * GL 1.x's texture environment of each texture unit, as a 1.16 mod set it with raw {@code glTexEnv} calls, and each unit's {@code GL_TEXTURE_2D}
 * switch ({@code RenderSystem.enableTexture}/{@code disableTexture}, raw {@code glEnable(GL_TEXTURE_2D)}). The core profile has neither: GL 1.x combined
 * each enabled unit's texture with the result of the units before it (the vertex colour for unit 0) by the unit's mode ({@code GL_MODULATE},
 * {@code GL_REPLACE}, {@code GL_DECAL}, {@code GL_BLEND}, {@code GL_ADD}, or {@code GL_COMBINE} with its own functions, sources and operands).
 *
 * <p>The multi-texture fixed-function program ({@code legacy_ff_multi.fsh}, a vertex format with texture coordinate sets for units 1 and 2) runs that
 * chain over units 0 to 2 with these values ({@link #uniforms}). Draws of formats with one texture coordinate set modulate unit 0 as before.
 * GL's initial state: every unit {@code GL_MODULATE}, the combine sources texture / previous / constant with colour, colour and alpha operands, scale 1,
 * constant colour 0; unit 0's texturing on (the game left it on), the others off.
 */
public final class TexEnv1165 {
    private TexEnv1165() {}

    public static final int UNITS = 8;
    static final int GL_TEXTURE_ENV = 0x2300, GL_TEXTURE_ENV_MODE = 0x2200, GL_TEXTURE_ENV_COLOR = 0x2201;
    static final int GL_MODULATE = 0x2100, GL_REPLACE = 0x1E01, GL_DECAL = 0x2101, GL_BLEND = 0x0BE2, GL_ADD = 0x0104, GL_COMBINE = 0x8570;
    static final int GL_COMBINE_RGB = 0x8571, GL_COMBINE_ALPHA = 0x8572, GL_RGB_SCALE = 0x8573, GL_ALPHA_SCALE = 0x0D1C;
    static final int GL_SOURCE0_RGB = 0x8580, GL_SOURCE0_ALPHA = 0x8588, GL_OPERAND0_RGB = 0x8590, GL_OPERAND0_ALPHA = 0x8598;
    static final int GL_ADD_SIGNED = 0x8574, GL_INTERPOLATE = 0x8575, GL_SUBTRACT = 0x84E7, GL_DOT3_RGB = 0x86AE, GL_DOT3_RGBA = 0x86AF;
    static final int GL_TEXTURE = 0x1702, GL_CONSTANT = 0x8576, GL_PRIMARY_COLOR = 0x8577, GL_PREVIOUS = 0x8578, GL_TEXTURE0 = 0x84C0;
    static final int GL_SRC_COLOR = 0x0300, GL_ONE_MINUS_SRC_COLOR = 0x0301, GL_SRC_ALPHA = 0x0302, GL_ONE_MINUS_SRC_ALPHA = 0x0303;

    /** One unit's environment. */
    static final class Unit {
        int mode = GL_MODULATE, combineRgb = GL_MODULATE, combineAlpha = GL_MODULATE;
        final int[] sourceRgb = {GL_TEXTURE, GL_PREVIOUS, GL_CONSTANT}, sourceAlpha = {GL_TEXTURE, GL_PREVIOUS, GL_CONSTANT};
        final int[] operandRgb = {GL_SRC_COLOR, GL_SRC_COLOR, GL_SRC_ALPHA}, operandAlpha = {GL_SRC_ALPHA, GL_SRC_ALPHA, GL_SRC_ALPHA};
        float rgbScale = 1.0F, alphaScale = 1.0F;
        final float[] color = new float[4];
        boolean enabled;
    }

    private static final Unit[] STATE = new Unit[UNITS];

    static Unit unit(int i) {
        if (i < 0 || i >= UNITS) i = 0;
        Unit u = STATE[i];
        if (u == null) {
            STATE[i] = u = new Unit();
            u.enabled = i == 0;
        }
        return u;
    }

    /** The active texture unit (0 without GL state, in unit tests). */
    static int activeUnit() {
        try {
            int u = com.mojang.blaze3d.opengl.GlStateManager._getActiveTexture() - GL_TEXTURE0;
            return u >= 0 && u < UNITS ? u : 0;
        } catch (Throwable noGl) {
            return 0;
        }
    }

    // ------------------------------------------------------------------ the mod's calls

    /** {@code glTexEnvi/f(GL_TEXTURE_ENV, pname, value)} on the active unit; other targets are ignored. */
    public static void set(int target, int pname, float value) {
        if (target == GL_TEXTURE_ENV) set(unit(activeUnit()), pname, value);
    }

    static void set(Unit u, int pname, float value) {
        int v = (int) value;
        if (pname == GL_TEXTURE_ENV_MODE) u.mode = v;
        else if (pname == GL_COMBINE_RGB) u.combineRgb = v;
        else if (pname == GL_COMBINE_ALPHA) u.combineAlpha = v;
        else if (pname == GL_RGB_SCALE) u.rgbScale = value;
        else if (pname == GL_ALPHA_SCALE) u.alphaScale = value;
        else if (pname >= GL_SOURCE0_RGB && pname <= GL_SOURCE0_RGB + 2) u.sourceRgb[pname - GL_SOURCE0_RGB] = v;
        else if (pname >= GL_SOURCE0_ALPHA && pname <= GL_SOURCE0_ALPHA + 2) u.sourceAlpha[pname - GL_SOURCE0_ALPHA] = v;
        else if (pname >= GL_OPERAND0_RGB && pname <= GL_OPERAND0_RGB + 2) u.operandRgb[pname - GL_OPERAND0_RGB] = v;
        else if (pname >= GL_OPERAND0_ALPHA && pname <= GL_OPERAND0_ALPHA + 2) u.operandAlpha[pname - GL_OPERAND0_ALPHA] = v;
    }

    /** {@code glTexEnvfv(GL_TEXTURE_ENV, GL_TEXTURE_ENV_COLOR, rgba)} (and a single-valued pname given as a vector). */
    public static void set(int target, int pname, float[] values) {
        if (target != GL_TEXTURE_ENV || values == null || values.length == 0) return;
        Unit u = unit(activeUnit());
        if (pname == GL_TEXTURE_ENV_COLOR) {
            for (int i = 0; i < 4 && i < values.length; i++) u.color[i] = Math.max(0.0F, Math.min(1.0F, values[i]));
        } else {
            set(u, pname, values[0]);
        }
    }

    /** {@code glGetTexEnvi(GL_TEXTURE_ENV, pname)} of the active unit (0 for the colour and other targets). */
    public static int get(int target, int pname) {
        if (target != GL_TEXTURE_ENV) return 0;
        Unit u = unit(activeUnit());
        if (pname == GL_TEXTURE_ENV_MODE) return u.mode;
        if (pname == GL_COMBINE_RGB) return u.combineRgb;
        if (pname == GL_COMBINE_ALPHA) return u.combineAlpha;
        if (pname == GL_RGB_SCALE) return (int) u.rgbScale;
        if (pname == GL_ALPHA_SCALE) return (int) u.alphaScale;
        if (pname >= GL_SOURCE0_RGB && pname <= GL_SOURCE0_RGB + 2) return u.sourceRgb[pname - GL_SOURCE0_RGB];
        if (pname >= GL_SOURCE0_ALPHA && pname <= GL_SOURCE0_ALPHA + 2) return u.sourceAlpha[pname - GL_SOURCE0_ALPHA];
        if (pname >= GL_OPERAND0_RGB && pname <= GL_OPERAND0_RGB + 2) return u.operandRgb[pname - GL_OPERAND0_RGB];
        if (pname >= GL_OPERAND0_ALPHA && pname <= GL_OPERAND0_ALPHA + 2) return u.operandAlpha[pname - GL_OPERAND0_ALPHA];
        return 0;
    }

    /** {@code GL_TEXTURE_2D} on the active unit switched ({@code enableTexture}/{@code disableTexture}, raw {@code glEnable}/{@code glDisable}). */
    public static void texture2D(boolean on) {
        unit(activeUnit()).enabled = on;
    }

    /** {@code glIsEnabled(GL_TEXTURE_2D)} of the active unit. */
    public static boolean texture2D() {
        return unit(activeUnit()).enabled;
    }

    public static void enableTexture() {
        texture2D(true);
    }

    public static void disableTexture() {
        texture2D(false);
    }

    // ------------------------------------------------------------------ the program's uniforms

    /** The mode's number in the program (0 modulate, 1 replace, 2 decal, 3 blend, 4 add, 5 combine); an unknown mode modulates. */
    static int modeIndex(int mode) {
        return switch (mode) {
            case GL_REPLACE -> 1;
            case GL_DECAL -> 2;
            case GL_BLEND -> 3;
            case GL_ADD -> 4;
            case GL_COMBINE -> 5;
            default -> 0;
        };
    }

    /** A combine function's number (0 replace, 1 modulate, 2 add, 3 add signed, 4 interpolate, 5 subtract, 6 dot3 rgb, 7 dot3 rgba). */
    static int combineIndex(int function) {
        return switch (function) {
            case GL_REPLACE -> 0;
            case GL_ADD -> 2;
            case GL_ADD_SIGNED -> 3;
            case GL_INTERPOLATE -> 4;
            case GL_SUBTRACT -> 5;
            case GL_DOT3_RGB -> 6;
            case GL_DOT3_RGBA -> 7;
            default -> 1;
        };
    }

    /**
     * A combine argument as the program reads it: source * 4 + operand. Sources: 0 the unit's texture, 1 the constant colour, 2 the primary (vertex)
     * colour, 3 the previous unit's result, 4 + n texture unit n ({@code GL_TEXTUREn}, the crossbar); operands: 0 colour, 1 one minus colour,
     * 2 alpha, 3 one minus alpha.
     */
    static int argument(int source, int operand) {
        int s = switch (source) {
            case GL_CONSTANT -> 1;
            case GL_PRIMARY_COLOR -> 2;
            case GL_PREVIOUS -> 3;
            default -> source >= GL_TEXTURE0 && source < GL_TEXTURE0 + 3 ? 4 + source - GL_TEXTURE0 : 0;
        };
        int o = switch (operand) {
            case GL_ONE_MINUS_SRC_COLOR -> 1;
            case GL_SRC_ALPHA -> 2;
            case GL_ONE_MINUS_SRC_ALPHA -> 3;
            default -> 0;
        };
        return s * 4 + o;
    }

    /**
     * Unit {@code i}'s environment as four vec4 of the program: (mode, rgb function, alpha function, texturing on), (three rgb arguments, rgb scale),
     * (three alpha arguments, alpha scale), the constant colour. {@code textured}: the draw has texture coordinates for the unit and its state
     * textures (a unit that does not is passed through, as a disabled unit was).
     */
    public static float[] uniforms(int i, boolean textured) {
        Unit u = unit(i);
        float[] out = new float[16];
        out[0] = modeIndex(u.mode);
        out[1] = combineIndex(u.combineRgb);
        out[2] = combineIndex(u.combineAlpha);
        out[3] = u.enabled && textured ? 1.0F : 0.0F;
        for (int k = 0; k < 3; k++) {
            out[4 + k] = argument(u.sourceRgb[k], u.operandRgb[k]);
            out[8 + k] = argument(u.sourceAlpha[k], u.operandAlpha[k]);
        }
        out[7] = u.rgbScale;
        out[11] = u.alphaScale;
        System.arraycopy(u.color, 0, out, 12, 4);
        return out;
    }

    /** Every unit back to GL's initial state (tests). */
    static void reset() {
        java.util.Arrays.fill(STATE, null);
    }
}
