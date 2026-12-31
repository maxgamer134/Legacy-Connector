package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Map;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** A server world a mod keeps after the player left it still names a server, as {@code WorldServer.getMinecraftServer} (a plain field) did. */
class LeftWorldServerTest {
    private MinecraftServer before;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
    }

    private static MinecraftServer running(MinecraftServer server) throws Exception {
        var f = ServerLifecycleHooks.class.getDeclaredField("currentServer");
        f.setAccessible(true);
        var was = (MinecraftServer) f.get(null);
        f.set(null, server);
        return was;
    }

    @BeforeEach
    void aServerRuns() throws Exception {
        before = running(BlocksLevel.of(Map.of()).withWorldData().withServer().getServer());
    }

    @AfterEach
    void putBack() throws Exception {
        running(before);
    }

    @Test
    void oneTwelveTwo() throws Exception {
        // a view that let its level go has none, as one made without a level
        var left = Allocated.of(legacyconnector.v1_12_2.net.minecraft.world.WorldServer.class);
        assertNull(left.mcc$standsOn());
        assertNotNull(left.getMinecraftServer());
        assertNotNull(left.getMinecraftServer().getPlayerList());
        assertSame(left.getMinecraftServer(), legacyconnector.v1_12_2.net.minecraft.world.WorldServer.mcc$get$server(left));
    }

    @Test
    void oneSevenTen() throws Exception {
        var left = Allocated.of(legacyconnector.v1_7_10.net.minecraft.world.WorldServer.class);
        assertNull(left.mcc$standsOn());
        assertNotNull(left.func_73046_m());
        assertSame(legacyconnector.v1_7_10.net.minecraft.server.MinecraftServer.getServer(), left.func_73046_m());
        assertSame(left.func_73046_m(), legacyconnector.v1_7_10.net.minecraft.world.WorldServer.mcc$get$mcServer(left));
    }
}
