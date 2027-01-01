package legacyconnector.v1_7_10.net.minecraft.client.gui;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.kylebeep.legacyconnector.TracedTitle.named;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.TracedTitle;
import org.kylebeep.legacyconnector.client.TitlePictures;
import org.kylebeep.legacyconnector.util.Declared;

/** The panorama of a mod's version of 1.7.10's title screen, drawn as GuiMainMenu's bytecode does it. */
class TitlePicture1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        Minecraft.getMinecraft(); // the shim client is made before any stand-in game
    }

    static class Title extends GuiMainMenu {}

    private static Title menu() {
        var menu = new Title();
        menu.width = 400;
        menu.height = 300;
        menu.mc = Minecraft.getMinecraft();
        return menu;
    }

    @Test
    void sixtyFourPassesAndSevenBlurs() throws Exception {
        var menu = menu();
        for (int i = 0; i < 100; i++) menu.updateScreen();
        var calls = TracedTitle.skybox(GuiMainMenu.class, menu, 0.5F);
        assertEquals(List.of("[0, 0, 256, 256]", "[0, 0, 854, 480]"), named(calls, "GL11.glViewport"));
        var bound = named(calls, "TM.bindTexture");
        assertEquals(64 * 6 + 7, bound.size());
        assertTrue(bound.get(5).contains("textures/gui/title/background/panorama_5.png"), bound.get(5));
        assertEquals(7, bound.stream().filter(b -> b.contains("background") && !b.contains("panorama")).count());
        var colours = named(calls, "T7.setColorRGBA_I");
        assertEquals("[16777215, 255]", colours.get(0));
        assertEquals("[16777215, 127]", colours.get(6));
        assertEquals("[16777215, 3]", colours.get(383));
        var turns = named(calls, "GL11.glRotatef");
        assertEquals("[180.0, 1.0, 0.0, 0.0]", turns.get(0));
        assertEquals("[90.0, 0.0, 0.0, 1.0]", turns.get(1));
        assertEquals(20.0F + 25.0F * (float) Math.sin(100.5F / 400.0F), Float.parseFloat(turns.get(2).substring(1, turns.get(2).indexOf(','))), 0.01F);
        assertEquals("[-10.05, 0.0, 1.0, 0.0]", turns.get(3));
        assertEquals(2 + 64 * (2 + 5), turns.size());
        assertEquals("[-0.0078125, -0.0078125, 0.0]", named(calls, "GL11.glTranslatef").get(0));
        assertEquals("[0.005859375, 0.005859375, 0.0]", named(calls, "GL11.glTranslatef").get(63));
        assertEquals(java.util.Collections.nCopies(7, "[3553, 0, 0, 0, 0, 0, 256, 256]"), named(calls, "GL11.glCopyTexSubImage2D"));
        var blur = named(calls, "T7.setColorRGBA_F");
        assertEquals(List.of("[1.0, 1.0, 1.0, 1.0]", "[1.0, 1.0, 1.0, 0.5]", "[1.0, 1.0, 1.0, 0.33333334]"), blur.subList(0, 3));
        assertEquals(22, blur.size());
        var corners = named(calls, "T7.addVertexWithUV");
        assertEquals(64 * 6 * 4 + 7 * 3 * 4 + 4, corners.size());
        assertEquals("[400.0, 300.0, 0.0, -0.00390625, 1.0]", corners.get(64 * 6 * 4));
        double[][] stretched = {{0, 300, 0, 0.1484375, 0.96875}, {400, 300, 0, 0.1484375, 0.03125}, {400, 0, 0, 0.8515625, 0.03125}, {0, 0, 0, 0.8515625, 0.96875}};
        for (int i = 0; i < 4; i++) {
            String corner = corners.get(corners.size() - 4 + i);
            double[] at = java.util.Arrays.stream(corner.substring(1, corner.length() - 1).split(", ")).mapToDouble(Double::parseDouble).toArray();
            assertArrayEquals(stretched[i], at, 1e-6, corner);
        }
        assertEquals("[true, true, true, true]", named(calls, "GL11.glColorMask").get(64));
    }

    /** A mod's pictures are in the array: a menu of its own shows them, and the game's title screen too. */
    @Test
    void aModsOwnPictures() throws Exception {
        var field = Declared.openField(GuiMainMenu.class, "titlePanoramaPaths");
        var before = (ResourceLocation[]) field.get(null);
        assertNull(TitlePictures.panorama(), "nothing changed");
        var own = before.clone();
        own[2] = new ResourceLocation("lctest", "textures/sky.png");
        field.set(null, own);
        try {
            assertTrue(named(TracedTitle.skybox(GuiMainMenu.class, menu(), 0.0F), "TM.bindTexture").get(2).contains("lctest:textures/sky.png"));
            var shown = TitlePictures.panorama();
            var images = (Object[]) Declared.openField(net.minecraft.client.renderer.CubeMap.class, "images").get(shown);
            List<String> names = new ArrayList<>();
            for (Object image : images) names.add(image.toString());
            String game = "minecraft:textures/gui/title/background/panorama_";
            assertArrayEquals(new String[] {game + "0.png", game + "1.png", "lctest:textures/sky.png", game + "3.png", game + "4.png", game + "5.png"}, names.toArray());
        } finally {
            field.set(null, before);
        }
        assertNull(TitlePictures.panorama());
    }
}
