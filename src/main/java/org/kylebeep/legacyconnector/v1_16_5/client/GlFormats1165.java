package org.kylebeep.legacyconnector.v1_16_5.client;

import com.mojang.blaze3d.platform.NativeImage;

/** 1.16's legacy texture formats (luminance, intensity), which the core profile of 1.17 on has no more: their one or two channels. */
public final class GlFormats1165 {
    private GlFormats1165() {}

    public static NativeImage.InternalGlFormat format(String field) {
        return "LUMINANCE_ALPHA".equals(field) ? NativeImage.InternalGlFormat.RG : NativeImage.InternalGlFormat.RED;
    }
}
