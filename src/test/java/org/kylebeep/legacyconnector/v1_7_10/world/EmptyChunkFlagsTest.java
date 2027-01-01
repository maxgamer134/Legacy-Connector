package org.kylebeep.legacyconnector.v1_7_10.world;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** The constructors of the old EmptyChunk set neither flag: such a chunk has no terrain and no light. */
class EmptyChunkFlagsTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void nothingIsPopulatedIn1710() throws ReflectiveOperationException {
        var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(BlocksLevel.of(Map.of()).withServer());
        var chunk = new legacyconnector.v1_7_10.net.minecraft.world.chunk.EmptyChunk(world, 2, 3);
        assertTrue(chunk.isEmpty());
        assertFalse(legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk.mcc$get$isTerrainPopulated(chunk));
        assertFalse(chunk.isLightPopulated);
    }

    @Test
    void nothingIsPopulatedIn1122() throws ReflectiveOperationException {
        var world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap((net.minecraft.world.level.Level) BlocksLevel.of(Map.of()).withWorldData().withServer());
        var chunk = new legacyconnector.v1_12_2.net.minecraft.world.chunk.EmptyChunk(world, 2, 3);
        assertTrue(chunk.isEmpty());
        assertFalse(chunk.isTerrainPopulated());
        assertFalse(chunk.isLightPopulated());
        assertFalse(chunk.isPopulated());
    }
}
