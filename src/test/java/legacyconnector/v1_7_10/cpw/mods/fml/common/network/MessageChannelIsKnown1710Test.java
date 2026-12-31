package legacyconnector.v1_7_10.cpw.mods.fml.common.network;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.cpw.mods.fml.relauncher.Side;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** FML builds a message channel over newChannel, so hasChannel knows it on both sides. */
class MessageChannelIsKnown1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void aMessageChannelIsKnown() {
        assertFalse(NetworkRegistry.INSTANCE.hasChannel("known1710", Side.SERVER));
        NetworkRegistry.INSTANCE.newSimpleChannel("known1710");
        assertTrue(NetworkRegistry.INSTANCE.hasChannel("known1710", Side.SERVER));
        assertTrue(NetworkRegistry.INSTANCE.hasChannel("known1710", Side.CLIENT));
    }
}
