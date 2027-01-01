package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedPlayerList;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** {@code DimensionManager.setWorld(id, null)}: the dimension's world is closed at once, or as soon as it may be. */
class DroppedLevelsTest {
    /** A level with nothing in it: only what closing one asks. */
    static final class Empty extends ServerLevel {
        List<String> done;
        List<ServerPlayer> inside;

        private Empty() {
            super(null, null, null, null, null, null, null, false, 0L, List.of(), false, null);
        }

        @Override
        public void save(net.minecraft.util.ProgressListener progress, boolean flush, boolean skip) {
            done.add("saved");
        }

        @Override
        public void close() {
            done.add("closed");
        }

        @Override
        public List<ServerPlayer> players() {
            return inside;
        }
    }

    static final class Idle extends ChunkMap {
        private Idle() {
            super(null, null, null, null, null, null, null, null, null, null, null, 0, false);
        }

        @Override
        public boolean hasWork() {
            return false;
        }
    }

    private MinecraftServer server;
    private MinecraftServer before;
    private Empty nether;

    private static void current(MinecraftServer server) throws ReflectiveOperationException {
        var field = net.neoforged.neoforge.server.ServerLifecycleHooks.class.getDeclaredField("currentServer");
        field.setAccessible(true);
        field.set(null, server);
    }

    @BeforeEach
    void start() throws ReflectiveOperationException {
        GameForTests.boot();
        LevelUnloads.clear();
        before = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        server = Allocated.of(DedicatedServer.class);
        Allocated.set(server, MinecraftServer.class, "serverThread", Thread.currentThread());
        Allocated.set(server, MinecraftServer.class, "proxy", new java.net.Proxy(java.net.Proxy.Type.SOCKS, new java.net.InetSocketAddress("localhost", 1)));
        var list = Allocated.of(DedicatedPlayerList.class);
        Allocated.set(list, PlayerList.class, "playersView", List.of());
        Allocated.set(server, MinecraftServer.class, "playerList", list);
        var levels = new LinkedHashMap<ResourceKey<Level>, ServerLevel>();
        Allocated.set(server, MinecraftServer.class, "levels", levels);
        levels.put(Level.OVERWORLD, level(Level.OVERWORLD));
        levels.put(Level.NETHER, nether = level(Level.NETHER));
        LevelUnloads.runtime(nether, s -> null);
        current(server);
    }

    private Empty level(ResourceKey<Level> key) throws ReflectiveOperationException {
        var level = Allocated.of(Empty.class);
        level.done = new ArrayList<>();
        level.inside = new ArrayList<>();
        Allocated.set(level, Level.class, "dimension", key);
        Allocated.set(level, ServerLevel.class, "server", server);
        Allocated.set(level, Level.class, "worldBorder", new net.minecraft.world.level.border.WorldBorder());
        var chunks = Allocated.of(ServerChunkCache.class);
        var map = Allocated.of(Idle.class);
        Allocated.set(map, ChunkMap.class, "worldGenContext",
                new net.minecraft.world.level.chunk.status.WorldGenContext(level, Allocated.of(FlatLevelSource.class), null, null, null));
        Allocated.set(chunks, ServerChunkCache.class, "chunkMap", map);
        Allocated.set(level, ServerLevel.class, "chunkSource", chunks);
        return level;
    }

    @AfterEach
    void stop() throws ReflectiveOperationException {
        LevelUnloads.clear();
        current(before);
    }

    private boolean loaded() {
        return server.forgeGetWorldMap().containsKey(Level.NETHER);
    }

    private static void ticking(boolean now) throws ReflectiveOperationException {
        var field = LevelUnloads.class.getDeclaredField("ticking");
        field.setAccessible(true);
        field.set(null, now);
    }

    @Test
    void noWorldFor1710ClosesTheLevelAtOnce() {
        legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.setWorld(-1, null);
        assertFalse(loaded());
        assertEquals(List.of("saved", "saved", "closed"), nether.done);
    }

    @Test
    void noWorldFor1122ClosesTheLevelAtOnce() {
        legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.setWorld(-1, null, null);
        assertFalse(loaded());
        assertEquals(List.of("saved", "saved", "closed"), nether.done);
    }

    @Test
    void withinATickItWaitsForTheEnd() throws ReflectiveOperationException {
        ticking(true);
        legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.setWorld(-1, null);
        assertTrue(loaded());
        ticking(false);
        LevelUnloads.dropWaiting(server);
        assertFalse(loaded());
    }

    @Test
    void itWaitsForWhoIsInsideAndIsForgottenWhenSomebodyComes() throws ReflectiveOperationException {
        nether.inside.add(player());
        legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.setWorld(-1, null);
        LevelUnloads.dropWaiting(server);
        assertTrue(loaded());
        nether.inside.add(player());
        LevelUnloads.dropWaiting(server);
        nether.inside.clear();
        LevelUnloads.dropWaiting(server);
        assertTrue(loaded(), "somebody came in after the request");
        nether.inside.add(player());
        legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.setWorld(-1, null);
        nether.inside.clear();
        LevelUnloads.dropWaiting(server);
        assertFalse(loaded());
    }

    @Test
    void theOverworldStays() {
        legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.setWorld(0, null);
        legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.setWorld(0, null, null);
        assertTrue(server.forgeGetWorldMap().containsKey(Level.OVERWORLD));
    }

    @Test
    void theServersProxyIsTheRealOne() throws ReflectiveOperationException {
        var legacy = Allocated.of(legacyconnector.v1_7_10.net.minecraft.server.MinecraftServer.class);
        assertSame(server.getProxy(), legacy.getServerProxy());
    }

    private static ServerPlayer player() throws ReflectiveOperationException {
        var player = Allocated.of(ServerPlayer.class);
        Allocated.set(player, net.minecraft.world.entity.Entity.class, "uuid", java.util.UUID.randomUUID());
        return player;
    }
}
