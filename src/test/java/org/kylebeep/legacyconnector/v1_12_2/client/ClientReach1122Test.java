package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_12_2.net.minecraft.client.multiplayer.PlayerControllerMP;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The reach a mod's {@code PlayerControllerMP} answers. */
class ClientReach1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void aModsControllerAnswersTheReachAndThePlainOneLeavesIt() {
        assertEquals(4.5, ClientReach1122.reach(PlayerControllerMP.mcc$INSTANCE, 4.5));
        var longer = new PlayerControllerMP() {
            @Override
            public float getBlockReachDistance() {
                return (float) ClientReach1122.reach(this, 4.5) + 8.0F; // its super call asks the game again
            }
        };
        assertEquals(12.5, ClientReach1122.reach(longer, 4.5));
    }
}
