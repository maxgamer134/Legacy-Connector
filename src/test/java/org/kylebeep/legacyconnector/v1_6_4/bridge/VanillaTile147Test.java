package org.kylebeep.legacyconnector.v1_6_4.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** {@code Block.blockIndexInTexture} of a vanilla block whose sheet tile is named after its texture, not after the block (#940). */
class VanillaTile147Test {
    @Test
    void theTextureNamesTheTileWhereTheBlockNameDoesNot() {
        assertEquals(36, SpriteSheets147.terrainIndexOf("mossy_cobblestone", "cobblestone_mossy"));
        assertEquals(1, SpriteSheets147.terrainIndexOf("stone", "stone"));
        assertEquals(-1, SpriteSheets147.terrainIndexOf("no_such_block", null));
    }
}
