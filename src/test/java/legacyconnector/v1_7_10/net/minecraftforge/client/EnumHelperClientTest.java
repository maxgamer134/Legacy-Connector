package legacyconnector.v1_7_10.net.minecraftforge.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings;
import legacyconnector.v1_7_10.net.minecraft.util.Util;
import legacyconnector.v1_7_10.net.minecraft.world.WorldSettings;
import org.junit.jupiter.api.Test;

/** Forge 1.7.10's EnumHelperClient on the shim's client enums. */
class EnumHelperClientTest {
    enum Other { A }

    @Test
    void addsAGameType() {
        WorldSettings.GameType type = EnumHelperClient.addGameType("ECT_GAME_TYPE", 77, "ecttype");
        assertNotNull(type);
        assertEquals(77, type.getID());
        assertEquals("ecttype", type.getName());
        assertSame(type, WorldSettings.GameType.getByID(77));
        assertSame(type, EnumHelperClient.addGameType("ECT_GAME_TYPE", 77, "ecttype"));
    }

    @Test
    void addsAnOption() {
        GameSettings.Options option = EnumHelperClient.addOptions("ECT_OPTION", "options.ecttest", true, false);
        assertNotNull(option);
        assertEquals("options.ecttest", option.getEnumString());
        assertTrue(option.getEnumFloat());
        assertFalse(option.getEnumBoolean());
        assertSame(option, GameSettings.Options.getEnumOptions(option.returnEnumOrdinal()));
    }

    @Test
    void addsAnOperatingSystem() {
        Util.EnumOS os = EnumHelperClient.addOS2("ECT_OS");
        assertNotNull(os);
        assertTrue(Arrays.asList(Util.EnumOS.values()).contains(os));
        assertSame(os, Util.EnumOS.valueOf("ECT_OS"));
    }

    @Test
    void otherEnumsAndTheOlderClassStillWork() {
        Other b = EnumHelperClient.addEnum(Other.class, "B");
        assertNotNull(b);
        assertEquals(1, b.ordinal());
        Util.EnumOS os = legacyconnector.v1_6_4.net.minecraftforge.client.EnumHelperClient.addOS2("ECT_OS_164");
        assertNotNull(os);
        assertEquals("ECT_OS_164", os.name());
    }
}
