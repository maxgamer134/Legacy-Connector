package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PackedColor1201Test {
    @Test
    void alphaIsTheTopByteAsAFloat() {
        assertEquals(1.0F, PackedColor1201.alpha(0xFF123456));
        assertEquals(0.0F, PackedColor1201.alpha(0x00123456));
        assertEquals(128 / 255.0F, PackedColor1201.alpha(0x80FFFFFF));
    }

    @Test
    void withAlphaKeepsTheColourAndClamps() {
        assertEquals(0x80123456, PackedColor1201.withAlpha(0xFF123456, 128 / 255.0F));
        assertEquals(0xFF123456, PackedColor1201.withAlpha(0x00123456, 2.0F));
        assertEquals(0x00123456, PackedColor1201.withAlpha(0xFF123456, -1.0F));
    }
}
