package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;

/** Generators turn Forge's snapshot recording off before they place; on a generation thread that must not end what the server records for an item use. */
class SnapshotsInGeneration1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void aGeneratorDoesNotEndTheServersRecording() throws Exception {
        var region = GenRegionForTests.empty();
        var level = BlocksLevel.of(Map.of()).withWorldData().withServer();
        Allocated.set(level.getServer(), net.minecraft.server.MinecraftServer.class, "serverThread", null); // this thread generates
        Allocated.set(region, GenRegionForTests.class, "level", level);
        level.captureBlockSnapshots = true;
        World world = World.mcc$wrap(region);
        assertFalse(World.mcc$get$captureBlockSnapshots(world));
        World.mcc$set$captureBlockSnapshots(world, false);
        assertTrue(level.captureBlockSnapshots);
        World live = World.mcc$wrap(level);
        assertTrue(World.mcc$get$captureBlockSnapshots(live));
        World.mcc$set$captureBlockSnapshots(live, false);
        assertFalse(level.captureBlockSnapshots, "in the running world it is turned off");
    }
}
