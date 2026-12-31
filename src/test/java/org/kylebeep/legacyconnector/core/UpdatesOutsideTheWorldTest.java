package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod that tells the clients of a block below or above the world (a structure marker that updates the place 30 blocks under it): nothing is sent. */
class UpdatesOutsideTheWorldTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void oldUpdatesOutsideTheWorldAreIgnored() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withServer();
        var changes = level.changes();
        var map = new legacyconnector.v1_12_2.net.minecraft.server.management.PlayerChunkMap(level);
        var manager = new legacyconnector.v1_7_10.net.minecraft.server.management.PlayerManager(level);
        for (int y : new int[] {level.getMinBuildHeight() - 1, -1000, level.getMaxBuildHeight(), 5000}) {
            map.markBlockForUpdate(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(3, y, 4));
            manager.markBlockForUpdate(3, y, 4);
        }
        assertEquals(List.of(), changes);
        map.markBlockForUpdate(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(3, 70, 4));
        manager.markBlockForUpdate(3, 71, 4);
        assertEquals(List.of(new BlockPos(3, 70, 4), new BlockPos(3, 71, 4)), changes);
    }

    @Test
    void aWorldsOwnUpdateOutsideTheWorldIsIgnored() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withServer();
        var changes = level.changes();
        var world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level);
        var stone = legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE.getDefaultState();
        for (int y : new int[] {level.getMinBuildHeight() - 1, level.getMaxBuildHeight()}) {
            world.notifyBlockUpdate(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(3, y, 4), stone, stone, 3);
        }
        assertEquals(List.of(), changes);
    }
}
