package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

/** A 1.19.2 face's glow and ambient occlusion survive in NeoForge's face data. */
class Faces1192Test {
    private static final BlockFaceUV UV = new BlockFaceUV(new float[] {0, 0, 16, 16}, 0);

    @Test
    void glowAndShadingRoundTrip() {
        BlockElementFace face = Faces1192.create(Direction.UP, 0, "#all", UV, 15, false);
        assertEquals(15, Faces1192.emissivity(face));
        assertFalse(Faces1192.hasAmbientOcclusion(face));
    }

    @Test
    void theDefaultsAreTheDefaults() {
        BlockElementFace face = Faces1192.create(null, -1, "#all", UV, 0, true);
        assertEquals(0, Faces1192.emissivity(face));
        assertTrue(Faces1192.hasAmbientOcclusion(face));
    }
}
