package legacyconnector.v1_12_2.net.minecraft;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat;

/** The private loggers 1.12.2 mods reach by reflection, to quiet or wrap them. */
class Loggers1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theClassesHaveTheirLogger() throws ReflectiveOperationException {
        for (Class<?> type : new Class<?>[] {legacyconnector.v1_12_2.net.minecraft.client.gui.GuiMainMenu.class,
                legacyconnector.v1_12_2.net.minecraft.client.gui.GuiNewChat.class, legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderGlobal.class,
                legacyconnector.v1_12_2.net.minecraft.network.NetworkManager.class, legacyconnector.v1_12_2.net.minecraft.world.storage.SaveHandler.class}) {
            var field = ReflectionCompat.getDeclaredField(type, "LOGGER");
            ReflectionCompat.setAccessible(field, true);
            assertNotNull(ReflectionCompat.get(field, null), type.getSimpleName());
        }
    }
}
