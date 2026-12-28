package org.kylebeep.legacyconnector.vb1_7_3;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.vb1_7_3.org.lwjgl.opengl.GL11;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** The alpha test a Beta renderer sets travels with what it draws. */
class AlphaTestB173Test {
    @Test
    void theStyleCarriesTheAlphaTest() {
        GL11.glAlphaFunc(516, 0.5F); // outside a renderer: nothing to set
        try (var scope = RendererContextB173.open(path -> Identifier.withDefaultNamespace("missingno"), (draw, texture) -> {})) {
            var usual = RendererContextB173.style();
            assertTrue(usual.alphaTest());
            assertEquals(516, usual.alphaFunc());
            assertEquals(0.1F, usual.alphaRef());
            GL11.glAlphaFunc(516, 0.01F);
            GL11.glDisable(3008);
            var set = RendererContextB173.style();
            assertFalse(set.alphaTest());
            assertEquals(0.01F, set.alphaRef());
            GL11.glEnable(3008);
            assertTrue(RendererContextB173.style().alphaTest());
        }
    }
}
