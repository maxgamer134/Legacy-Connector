package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.embeddedt.embeddium.api.render.texture.SpriteUtil;
import org.junit.jupiter.api.Test;

class AtlasUVMarkTest {
    /** Embeddium's marker is a static method of another class than Sodium's. */
    @Test
    void embeddiumsSpriteMarkerIsFound() throws Throwable {
        var mark = AtlasUV.spriteMarker();
        assertNotNull(mark, "no marker found");
        int before = SpriteUtil.marked;
        mark.invoke((TextureAtlasSprite) null);
        assertEquals(before + 1, SpriteUtil.marked);
    }
}
