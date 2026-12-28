package org.kylebeep.legacyconnector.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.Sheets;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The item types of 1.12.2 models are the game's own but for the sorting. */
class DrawnInOrderTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** What the type sets, without the type's name. */
    private static String state(RenderType type) {
        String s = type.toString();
        return s.substring(s.indexOf(':') + 1);
    }

    @Test
    void onlyTheSortingDiffers() {
        for (RenderType sorted : List.of(Sheets.translucentItemSheet(), Sheets.translucentCullBlockSheet())) {
            RenderType kept = DrawnInOrder.of(sorted);
            assertNotSame(sorted, kept);
            assertTrue(sorted.sortOnUpload());
            assertFalse(kept.sortOnUpload());
            assertSame(sorted.format(), kept.format());
            assertSame(sorted.mode(), kept.mode());
            assertEquals(sorted.affectsCrumbling(), kept.affectsCrumbling());
            assertEquals(state(sorted), state(kept));
        }
    }

    /** The game takes the glint of the item target for its see-through item sheet; the twin draws there too, the other sheets do not. */
    @Test
    void theTwinCountsAsTheItemSheetForItsGlint() {
        RenderType sheet = Sheets.translucentItemSheet();
        RenderType kept = DrawnInOrder.of(sheet);
        assertSame(kept, DrawnInOrder.itemSheet(kept, sheet));
        assertSame(sheet, DrawnInOrder.itemSheet(sheet, sheet));
        RenderType cull = DrawnInOrder.of(Sheets.translucentCullBlockSheet());
        assertSame(sheet, DrawnInOrder.itemSheet(cull, sheet));
        assertSame(sheet, DrawnInOrder.itemSheet(Sheets.cutoutBlockSheet(), sheet));
    }

    @Test
    void otherTypesStay() {
        List<RenderType> cutout = List.of(Sheets.cutoutBlockSheet());
        assertSame(cutout, DrawnInOrder.of(cutout));
        assertEquals(List.of(Sheets.cutoutBlockSheet(), DrawnInOrder.of(Sheets.translucentItemSheet())),
                DrawnInOrder.of(List.of(Sheets.cutoutBlockSheet(), Sheets.translucentItemSheet())));
    }
}
