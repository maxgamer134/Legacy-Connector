package legacyconnector.v1_12_2.net.minecraft.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;

/** 1.12.2's GuiIngame keeps the title texts as the plain strings it was given. */
class HudFields1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft(); // the shim client is made before any stand-in game
    }

    private static void withHud(RunningGame game) throws ReflectiveOperationException {
        var gui = Allocated.of(net.minecraft.client.gui.Gui.class);
        Allocated.set(game.minecraft, net.minecraft.client.Minecraft.class, "gui", gui);
    }

    @Test
    void theTitleReadsBackAsItWasWritten() throws Exception {
        try (RunningGame game = new RunningGame()) {
            withHud(game);
            assertEquals("", GuiIngame.mcc$get$displayedTitle(null));
            GuiIngame.mcc$set$displayedTitle(null, "Hello");
            assertEquals("Hello", GuiIngame.mcc$get$displayedTitle(null));
        }
    }

    @Test
    void theSubtitleReadsBackAsItWasWritten() throws Exception {
        try (RunningGame game = new RunningGame()) {
            withHud(game);
            assertEquals("", GuiIngame.mcc$get$displayedSubTitle(null));
            GuiIngame.mcc$set$displayedSubTitle(null, "§6World");
            assertEquals("§6World", GuiIngame.mcc$get$displayedSubTitle(null));
        }
    }

    /** 1.12: the constructor makes the subtitle overlay, one for the HUD's life. */
    @Test
    void theHudHasASubtitleOverlay() {
        assertNotNull(GuiIngame.mcc$INSTANCE.overlaySubtitle);
    }

    /** 1.12.2 takes one thing a call: the title, else the subtitle, else the times. */
    @Test
    void aCallSetsTheTitleOrTheSubtitleOrTheTimes() throws Exception {
        try (RunningGame game = new RunningGame()) {
            withHud(game);
            GuiIngame.mcc$INSTANCE.displayTitle("Hello", "World", 1, 2, 3);
            assertEquals("Hello", GuiIngame.mcc$get$displayedTitle(null));
            assertEquals("", GuiIngame.mcc$get$displayedSubTitle(null));
            assertEquals(0, time(game));
            GuiIngame.mcc$INSTANCE.displayTitle(null, "World", 1, 2, 3);
            assertEquals("World", GuiIngame.mcc$get$displayedSubTitle(null));
            assertEquals(0, time(game));
            GuiIngame.mcc$INSTANCE.displayTitle(null, null, 1, 2, 3);
            assertEquals(2, time(game));
        }
    }

    private static int time(RunningGame game) throws ReflectiveOperationException {
        var stay = net.minecraft.client.gui.Gui.class.getDeclaredField("titleStayTime");
        stay.setAccessible(true);
        return stay.getInt(game.minecraft.gui);
    }
}
