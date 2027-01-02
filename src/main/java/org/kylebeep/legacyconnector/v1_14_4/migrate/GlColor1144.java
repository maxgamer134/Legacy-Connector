package org.kylebeep.legacyconnector.v1_14_4.migrate;

import com.mojang.blaze3d.systems.RenderSystem;

/** 1.14's {@code GlStateManager.Color}, the colour drawn with now; a mod reads {@code GlStateManager.COLOR} to put it back afterwards. */
public final class GlColor1144 {
    public float r = 1.0F, g = 1.0F, b = 1.0F, a = 1.0F;

    /** {@code GlStateManager.COLOR}: a copy of the colour at the time of the read. */
    public static GlColor1144 current() {
        float[] color = RenderSystem.getShaderColor();
        GlColor1144 out = new GlColor1144();
        out.r = color[0];
        out.g = color[1];
        out.b = color[2];
        out.a = color[3];
        return out;
    }
}
