package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_6_4.bridge.Redirects147;

/** {@code renderBlocks.overrideBlockTexture = 35} is tile 35 of the sheet in use, not of the vanilla one. */
class OverrideTileTest {
    private static final String SHEET = "/override/sheet.png";

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theOverrideIsATileOfTheSheetInUse() {
        var block = new Block(Material.wood) {};
        var renderer = new RenderBlocks();
        Redirects147.setOverrideBlockTexture(renderer, 35);
        assertEquals(35, renderer.mcc$overrideIndex());
        // the sheet's image is the bound texture: with the block atlas bound, as another test of the run may have left it, the answer is a sprite of the atlas
        RenderContext.beginCapture();
        try {
            RenderContext.bindTexture(net.minecraft.resources.Identifier.parse("override:sheet.png"));
        } finally {
            RenderContext.endCapture();
        }
        RenderContext.setSheet(SHEET);
        try {
            var icon = renderer.getBlockIcon(block, null, 0, 0, 0, 0); // a position in the bound sheet: column 3, row 2
            assertEquals(3 / 16.0F, icon.getMinU());
            assertEquals(2 / 16.0F, icon.getMinV());
        } finally {
            RenderContext.setSheet(null);
        }
        Redirects147.setOverrideBlockTexture(renderer, -1);
        assertNull(renderer.overrideBlockTexture);
        assertEquals(-1, renderer.mcc$overrideIndex());
    }
}
