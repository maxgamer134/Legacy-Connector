package legacyconnector.v1_12_2.net.minecraft.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.server.management.PlayerProfileCache;
import legacyconnector.v1_12_2.net.minecraft.util.IProgressUpdate;
import legacyconnector.v1_12_2.net.minecraft.world.EnumDifficulty;
import legacyconnector.v1_12_2.net.minecraft.world.storage.ISaveFormat;
import legacyconnector.v1_12_2.net.minecraft.world.storage.SaveFormatOld;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.levelgen.WorldOptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.ServerSpawnSwitches;

/** The settings and questions of 1.12.2's {@code MinecraftServer} that mods use. */
class ServerSettings1122Test {
    @TempDir
    Path dir;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** 1.12's constructor keeps what it is handed; the profile cache is the one a mod can read back. */
    @Test
    void theConstructorKeepsTheProfileCache() {
        var cache = new PlayerProfileCache();
        var server = new MinecraftServer(dir.toFile(), java.net.Proxy.NO_PROXY, null, null, null, null, cache);
        assertSame(cache, server.getPlayerProfileCache());
    }

    /** {@code anvilConverterForAnvilFile} is the save format over the folder the worlds are in. */
    @Test
    void theAnvilConverterReadsTheSavesFolder() throws Exception {
        var world = Files.createDirectories(dir.resolve("world"));
        try (var running = new FakeRunningServer1122()) {
            running.worldFolder(world);
            var format = MinecraftServer.mcc$get$anvilConverterForAnvilFile(new MinecraftServer());
            assertNotNull(format);
            assertEquals(dir.toAbsolutePath().normalize().toFile(), ((SaveFormatOld) format).savesDirectory);
        }
    }

    @Test
    void structuresBonusChestDifficultyAndDemoAreTheWorlds() throws Exception {
        try (var running = new FakeRunningServer1122()) {
            var server = new MinecraftServer();
            assertTrue(server.canStructuresSpawn());
            assertFalse(MinecraftServer.mcc$get$enableBonusChest(server));
            running.options = new WorldOptions(1L, false, true);
            assertFalse(server.canStructuresSpawn());
            assertTrue(MinecraftServer.mcc$get$enableBonusChest(server));

            running.difficulty = Difficulty.HARD;
            assertEquals(EnumDifficulty.HARD, server.getDifficulty());
            running.difficulty = Difficulty.PEACEFUL;
            assertEquals(EnumDifficulty.PEACEFUL, server.getDifficulty());
        }
    }

    @Test
    void theSpawnSwitchesMotdAndOnlineModeAreSet() throws Exception {
        try (var running = new FakeRunningServer1122()) {
            var server = new MinecraftServer();
            server.setCanSpawnAnimals(false);
            assertFalse(ServerSpawnSwitches.animals(running.server, true));
            assertTrue(ServerSpawnSwitches.npcs(running.server, true), "animals only");
            server.setCanSpawnNPCs(false);
            assertFalse(ServerSpawnSwitches.npcs(running.server, true));
            server.setCanSpawnAnimals(true);
            assertTrue(ServerSpawnSwitches.animals(running.server, false));
            server.setCanSpawnNPCs(true);
            assertTrue(ServerSpawnSwitches.npcs(running.server, false));

            server.setMOTD("Welcome");
            assertEquals("Welcome", running.server.getMotd());
            assertEquals("Welcome", server.getMOTD());

            server.setOnlineMode(true);
            assertTrue(running.server.usesAuthentication());
            server.setOnlineMode(false);
            assertFalse(running.server.usesAuthentication());
        }
    }

    /** Only a world in the old format is converted, after the "converting" message is set. */
    @Test
    void anOldWorldIsConverted() {
        var calls = new ArrayList<String>();
        var old = new boolean[1];
        var messages = new ArrayList<String>();
        var server = new MinecraftServer[1];
        ISaveFormat format = (ISaveFormat) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {ISaveFormat.class}, (p, m, a) -> switch (m.getName()) {
            case "isOldMapFormat" -> old[0];
            case "convertMapFormat" -> {
                assertNotNull((IProgressUpdate) a[1]);
                calls.add((String) a[0]);
                messages.add(server[0].getUserMessage());
                yield true;
            }
            default -> throw new UnsupportedOperationException(m.getName());
        });
        server[0] = new MinecraftServer() {
            @Override
            public ISaveFormat getActiveAnvilConverter() {
                return format;
            }
        };
        server[0].convertMapIfNeeded("world");
        assertEquals(List.of(), calls);
        assertNull(server[0].getUserMessage());
        old[0] = true;
        server[0].convertMapIfNeeded("world");
        assertEquals(List.of("world"), calls);
        assertEquals(List.of("menu.convertingLevel"), messages);
    }
}
