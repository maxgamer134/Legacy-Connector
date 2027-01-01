package org.kylebeep.legacyconnector.v1_6_4;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import net.minecraft.core.RegistryAccess;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_6_4.bridge.ChunkAnchors125;

/** Forge 3.x named the active chunks so that they get block ticks without a player. A chunk that only may not unload gets none. */
class ActiveChunks125Test {
    private static final long CHUNK = ChunkPos.asLong(40, -7), KEY = ChunkAnchors125.key(40, -7);
    @TempDir
    Path dir;
    private BlocksLevel level;
    private Tickets tickets;
    private final java.util.Set<Long> active = new java.util.HashSet<>(), kept = new java.util.HashSet<>();

    /** The game's own book of tickets, with no chunks behind it. */
    private static final class Tickets extends DistanceManager {
        Tickets() {
            super(Runnable::run, Runnable::run);
        }

        @Override
        protected boolean isChunkToRemove(long pos) {
            return false;
        }

        @Override
        protected ChunkHolder getChunk(long pos) {
            return null;
        }

        @Override
        protected ChunkHolder updateChunkScheduling(long pos, int newLevel, ChunkHolder holder, int oldLevel) {
            return holder;
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void aLevelWithTickets() throws Exception {
        level = BlocksLevel.of(Map.of()).withServer();
        tickets = new Tickets();
        var chunks = Allocated.of(ServerChunkCache.class);
        Allocated.set(chunks, ServerChunkCache.class, "distanceManager", tickets);
        Allocated.set(chunks, ServerChunkCache.class, "dataStorage", new DimensionDataStorage(dir.toFile(), null, RegistryAccess.EMPTY));
        Allocated.set(level, BlocksLevel.class, "chunks", chunks);
    }

    @Test
    void anActiveChunkGetsBlockTicksWithoutAPlayer() {
        ChunkAnchors125.hold(level, active, List.of(KEY), kept, List.of());
        assertTrue(tickets.shouldForceTicks(CHUNK), "the game runs its random ticks and its weather");
        assertFalse(level.getForcedChunks().contains(CHUNK), "the list of /forceload is not ours");
        ChunkAnchors125.hold(level, active, List.of(KEY), kept, List.of());
        assertTrue(tickets.shouldForceTicks(CHUNK));
        ChunkAnchors125.hold(level, active, List.of(), kept, List.of());
        assertFalse(tickets.shouldForceTicks(CHUNK), "let go");
    }

    @Test
    void aChunkThatMayNotUnloadIsOnlyKept() {
        ChunkAnchors125.hold(level, active, List.of(), kept, List.of(KEY));
        assertFalse(tickets.shouldForceTicks(CHUNK));
        assertTrue(level.getForcedChunks().contains(CHUNK));
        ChunkAnchors125.hold(level, active, List.of(KEY), kept, List.of(KEY));
        ChunkAnchors125.hold(level, active, List.of(), kept, List.of(KEY));
        assertFalse(tickets.shouldForceTicks(CHUNK));
        assertTrue(level.getForcedChunks().contains(CHUNK), "still not to unload");
        ChunkAnchors125.hold(level, active, List.of(), kept, List.of());
        assertFalse(level.getForcedChunks().contains(CHUNK));
    }

    /** A world saved by an older layer has the anchors in the game's own list: they leave it when the anchor goes. */
    @Test
    void anOlderWorldsEntryGoesWithTheAnchor() {
        legacyconnector.v1_7_10.net.minecraftforge.common.ForgeChunkManager.mcc$setForced(level, 40, -7, true);
        ChunkAnchors125.hold(level, active, List.of(KEY), kept, List.of());
        ChunkAnchors125.hold(level, active, List.of(), kept, List.of());
        assertEquals(java.util.Set.of(), new java.util.HashSet<>(level.getForcedChunks()));
    }
}
