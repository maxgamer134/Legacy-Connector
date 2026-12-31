package legacyconnector.v1_7_10.net.minecraft.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.cpw.mods.fml.client.CustomModLoadingErrorDisplayException;
import legacyconnector.v1_7_10.cpw.mods.fml.client.GuiCustomModLoadingErrorScreen;
import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.client.NoPicture;

/** 1.7.10's screens, buttons and lists asked their own overridable methods while they drew; a mod's subclass counts on it. */
class AskedWhileDrawing1710Test {
    static final List<String> CALLS = new ArrayList<>();

    /** Six pixels a letter. */
    static class Letters extends FontRenderer {
        Letters() {
            super(null, null, null, false);
        }

        @Override
        public int getStringWidth(String text) {
            return text.length() * 6;
        }

        @Override
        public int drawStringWithShadow(String text, int x, int y, int color) {
            CALLS.add("text " + text + " " + x + " " + y);
            return x;
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void forget() {
        CALLS.clear();
    }

    static class Button extends GuiButton {
        Button(int width, int height) {
            super(1, 10, 20, width, height, "ok");
        }

        @Override
        public void drawTexturedModalRect(int x, int y, int u, int v, int width, int height) {
            CALLS.add(x + " " + y + " " + u + " " + v + " " + width + " " + height);
        }

        @Override
        public void mouseDragged(Minecraft mc, int mouseX, int mouseY) {
            CALLS.add("drag");
        }

        @Override
        public void drawCenteredString(FontRenderer font, String text, int x, int y, int color) {
            CALLS.add(text + " " + x + " " + y);
        }
    }

    @Test
    void aButtonDrawsItsTwoHalvesThroughItsOwnMethod() throws Exception {
        NoPicture.during(() -> new Button(100, 20).drawButton(Minecraft.getMinecraft(), 0, 0));
        assertEquals(List.of("10 20 0 66 50 20", "60 20 150 66 50 20", "drag", "ok 60 26"), CALLS);
        CALLS.clear();
        NoPicture.during(() -> new Button(300, 14).drawButton(Minecraft.getMinecraft(), 11, 21));
        assertEquals(List.of("10 20 0 86 150 14", "160 20 50 86 150 14", "drag", "ok 160 23"), CALLS, "of any size, under the mouse");
    }

    @Test
    void theLanguageButtonShowsTheGlobe() throws Exception {
        class Globe extends GuiButtonLanguage {
            Globe() {
                super(5, 10, 20);
            }

            @Override
            public void drawTexturedModalRect(int x, int y, int u, int v, int width, int height) {
                CALLS.add(x + " " + y + " " + u + " " + v + " " + width + " " + height);
            }
        }
        NoPicture.during(() -> {
            new Globe().drawButton(Minecraft.getMinecraft(), 0, 0);
            new Globe().drawButton(Minecraft.getMinecraft(), 12, 25);
        });
        assertEquals(List.of("10 20 0 106 20 20", "10 20 0 126 20 20"), CALLS);
    }

    static class Restyled extends GuiScreen {
        @Override
        public void drawGradientRect(int left, int top, int right, int bottom, int from, int to) {
            CALLS.add(left + " " + top + " " + right + " " + bottom);
        }
    }

    @Test
    void aTooltipIsNineGradientsOfTheScreensOwn() throws Exception {
        var screen = new Restyled();
        screen.width = 400;
        screen.height = 300;
        var font = Allocated.of(Letters.class);
        NoPicture.during(() -> screen.drawHoveringText(List.of("ab", "abcd"), 100, 100, font));
        assertEquals(11, CALLS.size(), CALLS.toString());
        assertEquals(List.of("109 84 139 85", "109 111 139 112", "109 85 139 111", "108 85 109 111", "139 85 140 111", "109 86 110 110", "138 86 139 110",
                "109 85 139 86", "109 110 139 111"), CALLS.subList(0, 9));
        assertEquals(List.of("text ab 112 88", "text abcd 112 100"), CALLS.subList(9, 11));
    }

    @Test
    void theShadeBehindAScreenIsTheScreensOwnGradient() throws Exception {
        try (var game = new org.kylebeep.legacyconnector.RunningGame()) {
            Allocated.set(game.minecraft, net.minecraft.client.Minecraft.class, "level", Allocated.of(net.minecraft.client.multiplayer.ClientLevel.class));
            var screen = new Restyled();
            screen.width = 400;
            screen.height = 300;
            screen.drawWorldBackground(0);
            assertEquals(List.of("0 0 400 300"), CALLS);
        }
    }

    @Test
    void aTextFieldAsksItsGetters() {
        class Field extends GuiTextField {
            Field() {
                super(null, 0, 0, 100, 20);
            }

            @Override
            public boolean getEnableBackgroundDrawing() {
                return false;
            }

            @Override
            public int getCursorPosition() {
                return 3;
            }
        }
        var field = new Field();
        assertEquals(100, field.getWidth());
        assertEquals(92, new GuiTextField(null, 0, 0, 100, 20).getWidth());
        field.setText("ab cd ef");
        assertEquals(6, field.getNthWordFromCursor(1));
        assertEquals(6, field.getNthWordFromPos(1, 0), "1.7.10 counts from the cursor whatever it is given");
    }

    static class Rows extends GuiSlot {
        Rows() {
            super(null, 200, 100, 0, 100, 20);
        }

        @Override
        public int getSize() {
            CALLS.add("size");
            return 2;
        }

        @Override
        public void elementClicked(int index, boolean doubleClick, int mouseX, int mouseY) {}

        @Override
        public boolean isSelected(int index) {
            return false;
        }

        @Override
        public void drawBackground() {
            CALLS.add("background");
        }

        @Override
        public void drawSlot(int index, int x, int y, int slotHeight, Tessellator tessellator, int mouseX, int mouseY) {
            CALLS.add("row " + index);
        }
    }

    @Test
    void aListAsksItsSizeAfterTheBackgroundAndItsRowsOutsideAFrameToo() {
        new Rows().drawScreen(0, 0, 0.0F);
        assertEquals(List.of("background", "size"), CALLS.subList(0, 2));
        assertTrue(CALLS.contains("row 0") && CALLS.contains("row 1"), CALLS.toString());
    }

    @Test
    void theTerrainScreenDrawsItsBackgroundAndDoesNotPause() {
        class Terrain extends GuiDownloadTerrain {
            Terrain() {
                super(null);
            }

            @Override
            public void drawBackground(int tint) {
                CALLS.add("background " + tint);
            }

            @Override
            public void drawCenteredString(FontRenderer font, String text, int x, int y, int color) {
                CALLS.add("text " + x + " " + y);
            }
        }
        var screen = new Terrain();
        screen.width = 200;
        screen.height = 200;
        screen.drawScreen(0, 0, 0.0F);
        assertEquals(List.of("background 0", "text 100 50"), CALLS);
        assertFalse(screen.doesGuiPauseGame());
    }

    static class Title extends GuiMainMenu {
        @Override
        public void drawGradientRect(int left, int top, int right, int bottom, int from, int to) {
            CALLS.add("gradient");
        }

        @Override
        public void drawTexturedModalRect(int x, int y, int u, int v, int width, int height) {
            CALLS.add("logo " + v);
        }

        @Override
        public void drawCenteredString(FontRenderer font, String text, int x, int y, int color) {
            CALLS.add("splash " + color);
        }

        @Override
        public void drawString(FontRenderer font, String text, int x, int y, int color) {
            CALLS.add(text);
        }
    }

    @Test
    void aModsMainMenuHasTheWholeTitle() throws Exception {
        var menu = new Title();
        assertFalse(menu.doesGuiPauseGame(), "a menu shown in a world left the server running");
        menu.width = 400;
        menu.height = 300;
        menu.mc = Minecraft.getMinecraft();
        menu.fontRendererObj = Allocated.of(Letters.class);
        menu.initGui();
        List<String> places = new ArrayList<>();
        for (Object o : menu.buttonList) places.add(((GuiButton) o).id + " " + ((GuiButton) o).xPosition);
        assertEquals(List.of("1 100", "2 100", "14 100", "6 202", "0 100", "4 202", "5 76"), places);
        assertSame(GuiButtonLanguage.class, menu.buttonList.get(6).getClass());
        menu.drawScreen(0, 0, 0.0F);
        assertEquals(List.of("gradient", "gradient"), CALLS.subList(0, 2));
        assertTrue(CALLS.contains("logo 0") && CALLS.contains("logo 45") && CALLS.contains("splash -256"), CALLS.toString());
        assertEquals("Copyright Mojang AB. Do not distribute!", CALLS.get(CALLS.size() - 1));
    }

    @Test
    void theStatisticsPageWaitsForItsNumbers() throws Exception {
        var page = new legacyconnector.v1_7_10.net.minecraft.client.gui.achievement.GuiAchievements(null, null);
        var waiting = legacyconnector.v1_7_10.net.minecraft.client.gui.achievement.GuiAchievements.class.getDeclaredField("loadingAchievements");
        waiting.setAccessible(true);
        assertTrue(waiting.getBoolean(page));
        page.doneLoading();
        assertFalse(waiting.getBoolean(page));
    }

    public static class Mine extends CustomModLoadingErrorDisplayException {
        @Override
        public void initGui(GuiErrorScreen screen, FontRenderer font) {
            CALLS.add("init");
        }

        @Override
        public void drawScreen(GuiErrorScreen screen, FontRenderer font, int mouseX, int mouseY, float partialTicks) {
            CALLS.add("draw " + mouseX);
        }
    }

    @Test
    void aModDrawsItsOwnLoadingError() {
        var screen = new GuiCustomModLoadingErrorScreen(new Mine()) {
            @Override
            public void drawDefaultBackground() {
                CALLS.add("background");
            }
        };
        screen.initGui();
        screen.drawScreen(7, 8, 0.0F);
        assertEquals(List.of("init", "background", "draw 7"), CALLS);
        assertEquals(0, screen.buttonList.size());
    }
}
