package legacyconnector.v1_12_2.net.minecraft.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.client.resources.I18n;
import legacyconnector.v1_12_2.net.minecraft.client.resources.Locale;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12.2's "Open to LAN" screen: its parent and its two setting buttons. */
class ShareToLan1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static Object read(GuiShareToLan screen, String name) throws ReflectiveOperationException {
        var field = GuiShareToLan.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(screen);
    }

    private static GuiShareToLan open(GuiScreen parent) {
        GuiShareToLan screen = new GuiShareToLan(parent);
        screen.width = 400;
        screen.height = 240;
        screen.initGui();
        return screen;
    }

    @Test
    void theScreenKeepsItsParent() throws Exception {
        GuiScreen parent = new GuiScreen() {
        };
        GuiShareToLan screen = new GuiShareToLan(parent);
        assertSame(parent, screen.mcc$parent());
        assertSame(parent, read(screen, "lastScreen"));
        assertEquals("survival", read(screen, "gameMode"));
    }

    /** 1.12: button 104, left of the middle, "Game Mode: Survival". */
    @Test
    void theGameModeButtonStartsAtSurvival() throws Exception {
        GuiButton button = (GuiButton) read(open(null), "gameModeButton");
        assertEquals(104, button.id);
        assertEquals(45, button.x);
        assertEquals(100, button.y);
        assertEquals(150, button.width);
        assertEquals(20, button.height);
        assertEquals(I18n.format("selectWorld.gameMode") + ": " + I18n.format("selectWorld.gameMode.survival"), button.displayString);
    }

    /**
     * 1.12: button 103, right of the middle, the translation and the state with a space between. 1.12's text ended in a colon
     * ("Allow Cheats:"), the current game's does not. Adding the colon where it is missing is the layer's own choice: the player then
     * sees what 1.12 showed.
     */
    @Test
    void theCheatsButtonStartsOff() throws Exception {
        assertEquals("Allow Cheats: Off now", cheatsButtonWith("Allow Cheats:"));
        assertEquals("Cheats here: Off now", cheatsButtonWith("Cheats here"));
    }

    /** The cheats button's label while the game's text for it is {@code text}. */
    @SuppressWarnings("unchecked")
    private static String cheatsButtonWith(String text) throws Exception {
        Locale locale = new Locale();
        var holder = Locale.class.getDeclaredField("mcc$fallback");
        holder.setAccessible(true);
        Object fallback = holder.get(locale);
        var properties = fallback.getClass().getDeclaredField("properties");
        properties.setAccessible(true);
        var table = (java.util.Map<String, String>) properties.get(fallback);
        table.put("selectWorld.allowCommands", text);
        table.put("options.off", "Off now");
        Locale before = I18n.i18nLocale;
        I18n.setLocale(locale);
        try {
            GuiButton button = (GuiButton) read(open(null), "allowCheatsButton");
            assertEquals(103, button.id);
            assertEquals(205, button.x);
            assertEquals(100, button.y);
            assertEquals(150, button.width);
            return button.displayString;
        } finally {
            I18n.setLocale(before);
        }
    }
}
