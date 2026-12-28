package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** A texture whose .mcmeta says "blur" is remembered for legacy draws until it is loaded again without it. */
class TextureFileFilter1710Test {
    @Test
    void theFilesFilterIsRememberedPerTexture() {
        SimpleTexture smooth = new SimpleTexture(Identifier.fromNamespaceAndPath("test", "textures/smooth.png"));
        SimpleTexture plain = new SimpleTexture(Identifier.fromNamespaceAndPath("test", "textures/plain.png"));
        LegacyTextureFilters.file(smooth, true);
        LegacyTextureFilters.file(plain, false);
        assertTrue(LegacyTextureFilters.isBlurred(smooth));
        assertFalse(LegacyTextureFilters.isBlurred(plain));
        LegacyTextureFilters.file(smooth, false);
        assertFalse(LegacyTextureFilters.isBlurred(smooth), "a pack without the setting took its place");
    }
}
