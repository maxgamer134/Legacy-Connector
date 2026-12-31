package org.kylebeep.legacyconnector.vb1_7_3.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import net.minecraft.server.packs.PackType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.client.ComposedSheets;
import org.kylebeep.legacyconnector.testsupport.SheetGame;
import org.kylebeep.legacyconnector.vb1_7_3.MobTexturesB173;

/** Beta's sheets made from the game's own follow the packs chosen now, on a screen and in the generated pack. */
class SheetReloadB173Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void guiTextureOfAVanillaPathFollowsThePacks() throws Exception {
        var seen = new ArrayList<Integer>();
        try (SheetGame game = new SheetGame();
             AutoCloseable sheets = ComposedSheets.forTests((name, image) -> { seen.add(image.getPixelRGBA(0, 0)); image.close(); })) {
            var gui = new ClientGuiB173();
            var first = gui.locationOf(gui.textureId("/gui/inventory.png"));
            game.colour = SheetGame.BLUE;
            ComposedSheets.reloadForTests();
            assertEquals(List.of(SheetGame.RED, SheetGame.BLUE), seen);
            assertEquals(first, gui.locationOf(gui.textureId("/gui/inventory.png")));
        }
    }

    @Test
    void vanillaSheetsAreBuiltWhenReadNotWhenThePackIs() throws Exception {
        try (SheetGame game = new SheetGame()) {
            var files = new HashMap<String, Supplier<byte[]>>();
            new MobTexturesB173().contribute(PackType.CLIENT_RESOURCES, files);
            assertEquals(0, game.reads);
            game.colour = SheetGame.BLUE; // the packs being reloaded
            for (String path : new String[] {"gui/inventory.png", "mob/zombie.png"}) {
                var bytes = files.get("assets/legacyconnector/textures/b173/" + path).get();
                var image = ImageIO.read(new ByteArrayInputStream(bytes));
                assertEquals(0xFF0000FF, image.getRGB(0, 0), path); // ARGB blue
            }
        }
    }
}
