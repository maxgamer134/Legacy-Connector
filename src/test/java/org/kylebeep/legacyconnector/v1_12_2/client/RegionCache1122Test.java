package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.ChunkCache;
import legacyconnector.v1_12_2.net.minecraftforge.client.MinecraftForgeClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Forge 1.12.2 kept the blocks around a cube of 16 in one cache for all tile entity renderers in it. */
class RegionCache1122Test {
    @AfterEach
    void forget() {
        MinecraftForgeClient.clearRenderCache();
    }

    @Test
    void oneForTheWholeCube() {
        var first = MinecraftForgeClient.getRegionRenderCache(null, new BlockPos(-1, 64, 17));
        assertSame(first, MinecraftForgeClient.getRegionRenderCache(null, new BlockPos(-16, 79, 31)));
        assertNotSame(first, MinecraftForgeClient.getRegionRenderCache(null, new BlockPos(0, 64, 17)));
        assertNotSame(first, MinecraftForgeClient.getRegionRenderCache(null, new BlockPos(-1, 80, 17)));
    }

    @Test
    void aRebuiltCubeHasANewOne() {
        var first = MinecraftForgeClient.getRegionRenderCache(null, new BlockPos(5, 5, 5));
        var built = new ChunkCache(null, new BlockPos(0, 0, 0), new BlockPos(16, 16, 16), 1);
        MinecraftForgeClient.onRebuildChunk(null, new BlockPos(0, 0, 0), built);
        assertSame(built, MinecraftForgeClient.getRegionRenderCache(null, new BlockPos(5, 5, 5)));
        MinecraftForgeClient.clearRenderCache();
        var after = MinecraftForgeClient.getRegionRenderCache(null, new BlockPos(5, 5, 5));
        assertNotSame(built, after);
        assertNotSame(first, after);
    }
}
