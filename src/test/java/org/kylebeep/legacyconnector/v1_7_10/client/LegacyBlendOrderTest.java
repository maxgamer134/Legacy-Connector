package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Blended geometry of old mods is drawn in the order it was given: 1.7.10 and 1.12.2 never sorted it by distance, today's types do. */
class LegacyBlendOrderTest {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("testmod", "textures/entity/hull.png");

    @BeforeAll
    static void boot() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @Test
    void blendedTypesKeepTheOrder() {
        for (RenderType type : List.of(LegacyRenderTypes.translucent(TEXTURE, false), LegacyRenderTypes.translucent(TEXTURE, true),
                LegacyRenderTypes.translucentNoDepth(TEXTURE), LegacyRenderTypes.translucentUnlitNoDepth(TEXTURE),
                LegacyRenderTypes.armorTranslucent(TEXTURE), LegacyRenderTypes.untextured(), LegacyRenderTypes.untexturedNoDepth())) {
            assertFalse(type.sortOnUpload(), type.toString());
        }
    }

    @Test
    void theyAreTheGamesTypesOtherwise() {
        RenderType ours = LegacyRenderTypes.translucent(TEXTURE, false), games = net.minecraft.client.renderer.rendertype.RenderTypes.entityTranslucent(TEXTURE);
        assertTrue(games.sortOnUpload(), "the reason for a type of our own");
        assertSame(games.format(), ours.format());
        assertSame(games.mode(), ours.mode());
        assertSame(ours, LegacyRenderTypes.translucent(TEXTURE, false), "one type per texture, or nothing is drawn together");
        assertNotSame(ours, LegacyRenderTypes.translucent(TEXTURE, true));
    }
}
