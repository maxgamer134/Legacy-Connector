package legacyconnector.v1_12_2.net.minecraft.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.kylebeep.legacyconnector.TracedTitle.named;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.TracedTitle;
import org.kylebeep.legacyconnector.client.TitlePictures;

/** A mod's version of 1.12.2's title screen that calls super.drawScreen: all of the title, as GuiMainMenu's bytecode draws it. */
class TitlePicture1122Test {
    private static final List<String> CALLS = new ArrayList<>();

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        Minecraft.getMinecraft(); // the shim client is made before any stand-in game
    }

    /** Six pixels a letter. */
    static class Letters extends FontRenderer {
        @Override
        public int getStringWidth(String text) {
            return text.length() * 6;
        }
    }

    static class Title extends GuiMainMenu {
        @Override
        public void drawGradientRect(int left, int top, int right, int bottom, int from, int to) {
            CALLS.add("gradient " + from + " " + to);
        }

        @Override
        public void drawTexturedModalRect(int x, int y, int u, int v, int width, int height) {
            CALLS.add("logo " + x + " " + v);
        }

        @Override
        public void drawCenteredString(FontRenderer font, String text, int x, int y, int color) {
            CALLS.add("splash " + color);
        }

        @Override
        public void drawString(FontRenderer font, String text, int x, int y, int color) {
            CALLS.add(text + " " + x + " " + y);
        }
    }

    private static Title menu() throws ReflectiveOperationException {
        var menu = new Title();
        menu.width = 400;
        menu.height = 300;
        menu.mc = Minecraft.getMinecraft();
        menu.fontRenderer = Allocated.of(Letters.class);
        menu.fontRenderer.FONT_HEIGHT = 9;
        return menu;
    }

    @Test
    void allOfTheTitle() throws Exception {
        CALLS.clear();
        var menu = menu();
        menu.initGui();
        menu.buttonList.clear(); // they are drawn by themselves
        menu.drawScreen(0, 0, 0.25F);
        assertEquals(List.of("gradient -2130706433 16777215", "gradient 0 -2147483648", "logo 63 0"), CALLS.subList(0, 3));
        assertTrue(CALLS.contains("logo 218 45") && CALLS.contains("splash -256"), CALLS.toString());
        assertTrue(CALLS.stream().anyMatch(c -> c.startsWith("Minecraft 1.12.2 2 ")), CALLS.toString());
        assertEquals("Copyright Mojang AB. Do not distribute! 164 290", CALLS.get(CALLS.size() - 1));
    }

    /** 1.12.2 turns it in drawScreen, older versions in updateScreen: never by both. */
    @Test
    void itTurnsOnce() throws Exception {
        var menu = menu();
        menu.drawScreen(0, 0, 0.5F);
        menu.drawScreen(0, 0, 0.5F);
        menu.updateScreen();
        assertEquals(1, GuiMainMenu.mcc$panoramaTicks(menu));
        menu.updateScreen();
        menu.updateScreen();
        assertEquals(3, GuiMainMenu.mcc$panoramaTicks(menu), "a subclass that draws its own title");
    }

    @Test
    void sixtyFourPassesAndSevenBlurs() throws Exception {
        var menu = menu();
        GuiMainMenu.mcc$setPanoramaTicks(menu, 100);
        var calls = TracedTitle.skybox(GuiMainMenu.class, menu, 0.5F);
        assertEquals(List.of("[0, 0, 256, 256]", "[0, 0, 854, 480]"), named(calls, "GSM.viewport"));
        var bound = named(calls, "TM.bindTexture");
        assertEquals(64 * 6 + 7, bound.size());
        assertTrue(bound.get(5).contains("textures/gui/title/background/panorama_5.png"), bound.get(5));
        var turns = named(calls, "GSM.rotate");
        assertEquals(20.0F + 25.0F * (float) Math.sin(0.25F), Float.parseFloat(turns.get(2).substring(1, turns.get(2).indexOf(','))), 0.01F);
        assertEquals("[-10.0, 0.0, 1.0, 0.0]", turns.get(3));
        assertEquals(2 + 64 * (2 + 5), turns.size());
        assertEquals("[0.005859375, 0.005859375, 0.0]", named(calls, "GSM.translate").get(63));
        assertEquals(java.util.Collections.nCopies(7, "[3553, 0, 0, 0, 0, 0, 256, 256]"), named(calls, "GSM.glCopyTexSubImage2D"));
        var draws = calls.stream().filter(c -> c.name().equals("BB.draw")).map(c -> c.args()[0]).toList();
        assertEquals(64 * 6 + 7 + 1, draws.size());
        assertEquals(0.5F, alpha(draws.get(64 * 6), 4), 0.01F, "the blur's second picture");
        assertEquals(3 / 255.0F, alpha(draws.get(383), 0), 1e-4F);
        org.junit.jupiter.api.Assertions.assertArrayEquals(new float[] {0.1484375F, 0.96875F, 0.1484375F, 0.03125F, 0.8515625F, 0.03125F, 0.8515625F, 0.96875F},
                (float[]) part(draws.get(draws.size() - 1), "uv"), 1e-5F);
    }

    private static Object part(Object draw, String name) throws ReflectiveOperationException {
        var m = draw.getClass().getDeclaredMethod(name);
        m.setAccessible(true);
        return m.invoke(draw);
    }

    private static float alpha(Object draw, int corner) throws ReflectiveOperationException {
        return ((float[]) part(draw, "color"))[corner * 4 + 3];
    }

    @Test
    void aModsOwnPictures() throws Exception {
        assertNull(TitlePictures.panorama(), "nothing changed");
        var before = GuiMainMenu.TITLE_PANORAMA_PATHS;
        GuiMainMenu.TITLE_PANORAMA_PATHS = before.clone();
        GuiMainMenu.TITLE_PANORAMA_PATHS[0] = new ResourceLocation("lctest", "textures/sky.png");
        try {
            assertTrue(named(TracedTitle.skybox(GuiMainMenu.class, menu(), 0.0F), "TM.bindTexture").get(0).contains("lctest:textures/sky.png"));
            assertNotNull(TitlePictures.panorama());
        } finally {
            GuiMainMenu.TITLE_PANORAMA_PATHS = before;
        }
        assertNull(TitlePictures.panorama());
    }

    /** GuiWinGame.sendRespawnPacket: what was asked for, then no screen any more. */
    @Test
    void theCreditsClose() throws Exception {
        var ran = new int[1];
        var credits = new GuiWinGame(false, () -> ran[0]++);
        var close = GuiWinGame.class.getDeclaredMethod("sendRespawnPacket");
        close.setAccessible(true);
        var closed = new boolean[1];
        try (var game = new org.kylebeep.legacyconnector.RunningGame()) {
            try {
                close.invoke(credits);
            } catch (java.lang.reflect.InvocationTargetException e) {
                // the stand-in game cannot change its screen: that it was asked to is what counts
                closed[0] = java.util.Arrays.stream(e.getCause().getStackTrace()).anyMatch(s -> s.getMethodName().equals("setScreen"));
            }
        }
        assertEquals(1, ran[0]);
        assertTrue(closed[0]);
    }
}
