package org.kylepitcock.legacyconnector.v1_20_1.migrate;

/**
 * The alpha of a packed ARGB colour as the float 1.20.1's {@code EntityModel.renderToBuffer} took, and back. A legacy coremod patch that hooked
 * the alpha float before that call (an entity that fades) runs between the two on 1.21.1's packed int (loader {@code JsCoremods1201.GUARD}).
 */
public final class PackedColor1201 {
    private PackedColor1201() {}

    public static float alpha(int argb) {
        return (argb >>> 24) / 255.0F;
    }

    public static int withAlpha(int argb, float alpha) {
        int a = Math.round(Math.max(0.0F, Math.min(1.0F, alpha)) * 255.0F);
        return (a << 24) | (argb & 0xFFFFFF);
    }
}
