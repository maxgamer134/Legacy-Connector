package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.world.ChunkWatchEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** The chunks kept for a player's UnWatch events go again, with any mix of listeners (Thaumcraft 6 listens to Watch only). */
class WatchedChunks1122Test {
    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.living();
    }

    public static final class OnWatch {
        @SubscribeEvent
        public void watch(ChunkWatchEvent.Watch event) {}
    }

    public static final class OnUnWatch {
        @SubscribeEvent
        public void unwatch(ChunkWatchEvent.UnWatch event) {}
    }

    private static LevelChunk chunk(int x, int z) throws ReflectiveOperationException {
        var chunk = Allocated.of(LevelChunk.class);
        Allocated.set(chunk, ChunkAccess.class, "chunkPos", new ChunkPos(x, z));
        return chunk;
    }

    @Test
    void nothingIsKeptForAModThatOnlyAsksForWatch() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withServer();
        var player = AServerPlayer.of(level, GameType.SURVIVAL);
        var listener = new OnWatch();
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            WorldEventsW1122.remember(player, level, chunk(1, 2));
            assertEquals(0, WorldEventsW1122.remembered(player));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
    }

    @Test
    void anUnwatchedChunkGoesEvenWhenNobodyListensAnyMore() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withServer();
        var player = AServerPlayer.of(level, GameType.SURVIVAL);
        var listener = new OnUnWatch();
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            for (int x = 0; x < 5; x++) WorldEventsW1122.onWatch(new net.neoforged.neoforge.event.level.ChunkWatchEvent.Watch(player, chunk(x, 7), level));
            assertEquals(5, WorldEventsW1122.remembered(player));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
        for (int x = 0; x < 5; x++) WorldEventsW1122.onUnWatch(new net.neoforged.neoforge.event.level.ChunkWatchEvent.UnWatch(player, new ChunkPos(x, 7), level));
        assertEquals(0, WorldEventsW1122.remembered(player));
    }

    @Test
    void theChunkOfTheSameDimensionIsGivenBackOnce() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withServer();
        var nether = BlocksLevel.of(Map.of()).withServer();
        Allocated.set(nether, Level.class, "dimension", Level.NETHER);
        var player = AServerPlayer.of(level, GameType.SURVIVAL);
        var listener = new OnUnWatch();
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            var here = chunk(3, 4);
            var there = chunk(3, 4);
            WorldEventsW1122.remember(player, level, here);
            WorldEventsW1122.remember(player, nether, there);
            assertSame(here, WorldEventsW1122.forget(player, level, new ChunkPos(3, 4)));
            assertNull(WorldEventsW1122.forget(player, level, new ChunkPos(3, 4)));
            assertSame(there, WorldEventsW1122.forget(player, nether, new ChunkPos(3, 4)));
            assertEquals(0, WorldEventsW1122.remembered(player));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
    }
}
