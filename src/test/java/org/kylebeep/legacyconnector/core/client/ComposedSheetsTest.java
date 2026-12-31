package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.testsupport.SheetGame;
import org.kylebeep.legacyconnector.v1_12_2.client.MapIcons1122;
import org.kylebeep.legacyconnector.v1_20_1.migrate.Round12ClientCompat;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyBossBarSheet;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyCreativeTabs;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyEntityTextures;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyIcons;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyToastSheet;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyWidgets;

/** After a resource reload every composed sheet in use shows the art of the packs chosen now. */
class ComposedSheetsTest {
    private final Map<ResourceLocation, Set<Integer>> uploads = new HashMap<>();

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private void record(ResourceLocation name, NativeImage image) {
        Set<Integer> colours = new HashSet<>();
        for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++)
            if (image.getPixelRGBA(x, y) != 0) colours.add(image.getPixelRGBA(x, y));
        uploads.put(name, colours);
        image.close();
    }

    @Test
    void everyUsedSheetIsComposedAgainAndNoOther() throws Exception {
        try (SheetGame game = new SheetGame(); AutoCloseable sheets = ComposedSheets.forTests(this::record)) {
            ComposedSheets.reloadForTests();
            assertTrue(uploads.isEmpty());
            LegacyEntityTextures.pigman(64); LegacyEntityTextures.pigman(32); LegacyEntityTextures.paintings();
            LegacyEntityTextures.bat(); LegacyEntityTextures.vex(false); LegacyEntityTextures.vex(true);
            LegacyEntityTextures.steve(); LegacyEntityTextures.alex();
            LegacyIcons.ensure(); LegacyWidgets.ensure(); LegacyToastSheet.ensure(); LegacyBossBarSheet.ensure();
            LegacyCreativeTabs.ensure(); MapIcons1122.sheet();
            Round12ClientCompat.widgetsLocation(); Round12ClientCompat.bundleLocation(); Round12ClientCompat.ensureOriginalBundle();
            assertEquals(17, uploads.size());
            uploads.clear();
            game.colour = SheetGame.BLUE;
            ComposedSheets.reloadForTests();
            assertEquals(17, uploads.size());
            uploads.forEach((name, colours) -> assertEquals(Set.of(SheetGame.BLUE), colours, name.toString()));
        }
    }
}
