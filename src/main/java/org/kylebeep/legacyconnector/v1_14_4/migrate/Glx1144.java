package org.kylebeep.legacyconnector.v1_14_4.migrate;

/**
 * 1.14's {@code GLX} capability fields: the GL enum values (set at start-up, ARB or core; 1.15 removed them) and the capability flags, answered for the
 * OpenGL 3.2 core context of 1.21.1 (every feature core, no ARB path). Reads of the fields come here (forward/1.14.4/mc-fields.tsv).
 */
public final class Glx1144 {
    private Glx1144() {}

    /**
     * {@code GLX.glClientActiveTexture}: until 1.14 unit 1 was the lightmap and there was no overlay unit. 1.15 put the overlay on unit 1 and the
     * lightmap on unit 2, which is how the client arrays name them.
     */
    public static void clientActiveTexture(int unit) {
        org.kylebeep.legacyconnector.v1_16_5.client.ClientArrays1165.glClientActiveTexture(unit == 33985 ? 33986 : unit == 33986 ? 33985 : unit);
    }

    public static int GL_TEXTURE0() {
        return 33984;
    }

    public static int GL_TEXTURE1() {
        return 33985;
    }

    public static int GL_TEXTURE2() {
        return 33986;
    }

    public static int GL_FRAMEBUFFER() {
        return 36160;
    }

    public static int GL_RENDERBUFFER() {
        return 36161;
    }

    public static int GL_COLOR_ATTACHMENT0() {
        return 36064;
    }

    public static int GL_DEPTH_ATTACHMENT() {
        return 36096;
    }

    public static int GL_FRAMEBUFFER_COMPLETE() {
        return 36053;
    }

    public static int GL_LINK_STATUS() {
        return 35714;
    }

    public static int GL_COMPILE_STATUS() {
        return 35713;
    }

    public static int GL_VERTEX_SHADER() {
        return 35633;
    }

    public static int GL_FRAGMENT_SHADER() {
        return 35632;
    }

    public static int GL_COMBINE() {
        return 34160;
    }

    public static int GL_INTERPOLATE() {
        return 34165;
    }

    public static int GL_PRIMARY_COLOR() {
        return 34167;
    }

    public static int GL_CONSTANT() {
        return 34166;
    }

    public static int GL_PREVIOUS() {
        return 34168;
    }

    public static int GL_COMBINE_RGB() {
        return 34161;
    }

    public static int GL_SOURCE0_RGB() {
        return 34176;
    }

    public static int GL_SOURCE1_RGB() {
        return 34177;
    }

    public static int GL_SOURCE2_RGB() {
        return 34178;
    }

    public static int GL_OPERAND0_RGB() {
        return 34192;
    }

    public static int GL_OPERAND1_RGB() {
        return 34193;
    }

    public static int GL_OPERAND2_RGB() {
        return 34194;
    }

    public static int GL_COMBINE_ALPHA() {
        return 34162;
    }

    public static int GL_SOURCE0_ALPHA() {
        return 34184;
    }

    public static int GL_SOURCE1_ALPHA() {
        return 34185;
    }

    public static int GL_SOURCE2_ALPHA() {
        return 34186;
    }

    public static int GL_OPERAND0_ALPHA() {
        return 34200;
    }

    public static int GL_OPERAND1_ALPHA() {
        return 34201;
    }

    public static int GL_OPERAND2_ALPHA() {
        return 34202;
    }

    public static int GL_ARRAY_BUFFER() {
        return 34962;
    }

    public static int GL_STATIC_DRAW() {
        return 35044;
    }

    public static boolean useFbo() {
        return true;
    }

    public static boolean hasShaders() {
        return true;
    }

    public static boolean useVbo() {
        return true;
    }

    public static boolean separateBlend() {
        return true;
    }

    public static boolean usePostProcess() {
        return true;
    }

    public static boolean isOpenGl21() {
        return true;
    }

    public static boolean useMultitextureArb() {
        return false;
    }

    public static boolean useTexEnvCombineArb() {
        return false;
    }

    public static boolean useShaderArb() {
        return false;
    }

    public static boolean useSeparateBlendExt() {
        return false;
    }

    public static boolean useVboArb() {
        return false;
    }

    public static boolean needVbo() {
        return false;
    }

    public static boolean isNvidia() {
        return false;
    }

    public static boolean isAmd() {
        return false;
    }

    /** {@code GLX.glBindBuffer(target, buffer)}. */
    public static void glBindBuffer(int target, int buffer) {
        com.mojang.blaze3d.opengl.GlStateManager._glBindBuffer(target, buffer);
    }
}
