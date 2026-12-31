package legacyconnector.v1_12_2.net.minecraft.server.integrated;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.server.FakeRunningServer1122;
import legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.EnumDifficulty;
import legacyconnector.v1_12_2.net.minecraft.world.GameType;
import legacyconnector.v1_12_2.net.minecraft.world.WorldServer;
import legacyconnector.v1_12_2.net.minecraft.world.WorldSettings;
import legacyconnector.v1_12_2.net.minecraft.world.WorldType;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_12_2.net.minecraft.world.gen.ChunkProviderServer;
import legacyconnector.v1_12_2.net.minecraft.world.storage.ISaveFormat;
import net.minecraft.world.Difficulty;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.ServerSpawnSwitches;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/** 1.12.2's single player server, as mods ask it. */
class SinglePlayerServer1122Test {
    @TempDir
    Path dir;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** 1.12: {@code getGameType} is the game type of the settings the world was opened with, not the server's default mode. */
    @Test
    void theGameTypeIsTheWorldSettings() throws Exception {
        try (var running = new FakeRunningServer1122()) {
            running.gameType = net.minecraft.world.level.GameType.CREATIVE;
            var server = new IntegratedServer();
            server.worldSettings = new WorldSettings(0L, GameType.SURVIVAL, true, false, WorldType.DEFAULT);
            assertEquals(GameType.SURVIVAL, server.getGameType());
        }
    }

    @Test
    void difficultySwitchesMotdDemoAndOnlineMode() throws Exception {
        try (var running = new FakeRunningServer1122()) {
            var server = new IntegratedServer();
            running.difficulty = Difficulty.EASY;
            assertEquals(EnumDifficulty.EASY, server.getDifficulty());

            assertFalse(server.isDemo());
            running.server.setDemo(true);
            assertTrue(server.isDemo());

            server.setCanSpawnAnimals(false);
            assertFalse(ServerSpawnSwitches.animals(running.server, true));
            server.setCanSpawnNPCs(false);
            assertFalse(ServerSpawnSwitches.npcs(running.server, true));
            server.setOnlineMode(true);
            assertTrue(running.server.usesAuthentication());
            server.setOnlineMode(false);
            assertFalse(running.server.usesAuthentication());

            var network = server.getNetworkSystem();
            assertNotNull(network);
            assertSame(network, server.getNetworkSystem());
            assertSame(running.server, network.mcc$server());
        }
    }

    @Test
    void anOldWorldIsConverted() {
        var calls = new ArrayList<String>();
        ISaveFormat format = (ISaveFormat) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {ISaveFormat.class}, (p, m, a) -> switch (m.getName()) {
            case "isOldMapFormat" -> true;
            case "convertMapFormat" -> calls.add((String) a[0]);
            default -> throw new UnsupportedOperationException(m.getName());
        });
        var server = new IntegratedServer() {
            @Override
            public ISaveFormat getActiveAnvilConverter() {
                return format;
            }
        };
        server.convertMapIfNeeded("world");
        assertEquals(List.of("world"), calls);
        assertEquals("menu.convertingLevel", server.getUserMessage());
    }

    @Test
    void theIconIsIconPngOfTheWorld() throws Exception {
        try (var running = new FakeRunningServer1122()) {
            running.worldFolder(dir);
            var icon = new IntegratedServer().getWorldIconFile();
            assertEquals(dir.resolve("icon.png").toFile(), icon);
        }
    }

    /** 1.12 remembers that there was an icon: once true it stays true. */
    @Test
    void aWorldThatHadAnIconKeepsSayingSo() throws Exception {
        try (var running = new FakeRunningServer1122()) {
            running.worldFolder(dir);
            var server = new IntegratedServer();
            assertFalse(server.isWorldIconSet());
            var icon = Files.write(dir.resolve("icon.png"), new byte[] {1});
            assertTrue(server.isWorldIconSet());
            Files.delete(icon);
            assertTrue(server.isWorldIconSet());
        }
    }

    private static final class Provider extends ChunkProviderServer {
        List<String> asked;

        private Provider() {
            super((legacyconnector.v1_12_2.net.minecraft.world.World) null);
        }

        @Override
        public Chunk provideChunk(int x, int z) {
            asked.add(x + "," + z);
            return null;
        }
    }

    private static final class SpawnWorld extends WorldServer {
        Provider provider;

        private SpawnWorld() {
            super((net.minecraft.world.level.LevelAccessor) null);
        }

        @Override
        public BlockPos getSpawnPoint() {
            return new BlockPos(100, 64, -37);
        }

        @Override
        public ChunkProviderServer getChunkProvider() {
            return provider;
        }
    }

    /** 25 by 25 chunks around the spawn point, x outside z, under the "generating terrain" message; none once the server stops. */
    @Test
    @SuppressWarnings("unchecked")
    void theSpawnAreaIsLoaded() throws Exception {
        var level = BlocksLevel.of(Map.of());
        var world = Allocated.of(SpawnWorld.class);
        world.provider = Allocated.of(Provider.class);
        world.provider.asked = new ArrayList<>();
        var views = WorldBridge1122.class.getDeclaredField("WORLDS");
        views.setAccessible(true);
        var worlds = (Map<Object, Object>) views.get(null);
        worlds.put(level, world);
        var runs = new boolean[] {true};
        try (var running = new FakeRunningServer1122()) {
            var levels = new java.util.LinkedHashMap<>();
            levels.put(net.minecraft.world.level.Level.OVERWORLD, level);
            running.set("levels", levels);
            var server = new IntegratedServer() {
                @Override
                public boolean isServerRunning() {
                    return runs[0];
                }
            };
            server.initialWorldChunkLoad();
            assertEquals(625, world.provider.asked.size());
            assertEquals("-6,-15", world.provider.asked.get(0));
            assertEquals("-6,-14", world.provider.asked.get(1));
            assertEquals("18,9", world.provider.asked.get(624));
            assertEquals("menu.generatingTerrain", server.getUserMessage());
            assertEquals(0, MinecraftServer.mcc$get$percentDone(server));

            runs[0] = false;
            world.provider.asked.clear();
            server.initialWorldChunkLoad();
            assertEquals(List.of(), world.provider.asked);
        } finally {
            worlds.remove(level);
        }
    }

    /** The next world has a server of its own, and no icon yet. */
    @Test
    void theNextWorldIsAskedAnew(@TempDir Path other) throws Exception {
        var server = new IntegratedServer();
        try (var running = new FakeRunningServer1122()) {
            running.worldFolder(other);
            Files.write(other.resolve("icon.png"), new byte[] {1});
            assertTrue(server.isWorldIconSet());
        }
        try (var running = new FakeRunningServer1122()) {
            running.worldFolder(other.resolve("next"));
            assertFalse(server.isWorldIconSet());
        }
    }
}
