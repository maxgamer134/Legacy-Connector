package org.kylebeep.legacyconnector.v1_16_5.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.platform.NativeImage;
import org.junit.jupiter.api.Test;

/** 1.16's luminance and intensity formats answer with as many channels. */
class GlFormats1165Test {
    @Test
    void oneAndTwoChannels() {
        assertEquals(NativeImage.InternalGlFormat.RED, GlFormats1165.format("LUMINANCE"));
        assertEquals(NativeImage.InternalGlFormat.RED, GlFormats1165.format("INTENSITY"));
        assertEquals(NativeImage.InternalGlFormat.RG, GlFormats1165.format("LUMINANCE_ALPHA"));
    }
}
