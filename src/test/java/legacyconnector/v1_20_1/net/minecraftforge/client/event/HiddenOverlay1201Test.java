package legacyconnector.v1_20_1.net.minecraftforge.client.event;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;

/** An overlay a mod registered is not drawn while the HUD is hidden with F1. */
class HiddenOverlay1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** Whether drawing was tried: there is no window here, so a try ends in the list of overlays that failed. */
    private static boolean tried(String name) throws Exception {
        var id = Identifier.fromNamespaceAndPath("lctest", name);
        RegisterGuiOverlaysEvent.layer(id, (gui, graphics, partial, width, height) -> {}).render(null, null);
        var failed = RegisterGuiOverlaysEvent.class.getDeclaredField("FAILED");
        failed.setAccessible(true);
        return ((java.util.Set<?>) failed.get(null)).contains(id);
    }

    @Test
    void aHiddenHudDrawsNoOverlay() throws Exception {
        var instance = legacyconnector.v1_20_1.net.minecraftforge.client.gui.overlay.ForgeGui.class.getDeclaredField("instance");
        instance.setAccessible(true);
        Object before = instance.get(null);
        try (var game = new RunningGame()) {
            assertTrue(tried("shown"));
            game.hud(false);
            assertFalse(tried("hidden"));
        } finally {
            instance.set(null, before);
        }
    }
}
