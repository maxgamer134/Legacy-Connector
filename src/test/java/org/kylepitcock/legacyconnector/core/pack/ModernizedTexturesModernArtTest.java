package org.kylepitcock.legacyconnector.core.pack;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Which mods' textures the modernizer skips: 1.14 replaced every vanilla texture, so mods from 1.14 on already carry the modern art. */
class ModernizedTexturesModernArtTest {
    @Test
    void oldVersionsAreScanned() {
        for (String v : new String[] {"b1.7.3", "1.2.5", "1.6.4", "1.7.10", "1.12.2", "1.13.2"}) {
            assertFalse(ModernizedTextures.modernArt(v), v);
        }
    }

    @Test
    void versionsFrom114OnAreSkipped() {
        for (String v : new String[] {"1.14.4", "1.16.5", "1.18.2", "1.19.2", "1.20.1", "1.21.1"}) {
            assertTrue(ModernizedTextures.modernArt(v), v);
        }
    }

    @Test
    void unknownVersionsAreScanned() {
        assertFalse(ModernizedTextures.modernArt((String) null));
        assertFalse(ModernizedTextures.modernArt(""));
        assertFalse(ModernizedTextures.modernArt("unknown"));
    }
}
