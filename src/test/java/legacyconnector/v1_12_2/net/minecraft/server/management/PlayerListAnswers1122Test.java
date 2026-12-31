package legacyconnector.v1_12_2.net.minecraft.server.management;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.authlib.GameProfile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.server.FakeRunningServer1122;
import legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedPlayerList;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.UserWhiteList;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12.2's player list: the white list, the saved players, commands for all and the forced game type. */
class PlayerListAnswers1122Test {
    @TempDir
    Path dir;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
    }

    /** The server's own list, which writes no settings file here. */
    private static final class Counting extends DedicatedPlayerList {
        int reloads;

        private Counting() {
            super(null, null, null);
        }

        @Override
        public DedicatedServer getServer() {
            try {
                return Allocated.of(Quiet.class);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }

        @Override
        public void reloadWhiteList() {
            reloads++;
        }
    }

    private static final class Quiet extends DedicatedServer {
        private Quiet() {
            super(null, null, null, null, null, null, null, null);
        }

        @Override
        public void storeUsingWhiteList(boolean on) {
        }
    }

    private net.minecraft.server.players.PlayerList give(FakeRunningServer1122 running) throws Exception {
        var modern = Allocated.of(Counting.class);
        Allocated.set(modern, net.minecraft.server.players.PlayerList.class, "whitelist",
                new UserWhiteList(dir.resolve("whitelist.json").toFile()));
        running.set("playerList", modern);
        return modern;
    }

    @Test
    void theWhiteList() throws Exception {
        try (var running = new FakeRunningServer1122()) {
            var modern = give(running);
            var list = new PlayerList(new MinecraftServer());
            var profile = new GameProfile(new UUID(1, 2), "Listed");
            list.addWhitelistedPlayer(profile);
            assertTrue(modern.getWhiteList().isWhiteListed(profile));
            assertArrayEquals(new String[] {"Listed"}, list.getWhitelistedPlayerNames());
            list.removePlayerFromWhitelist(profile);
            assertArrayEquals(new String[0], list.getWhitelistedPlayerNames());

            list.setWhiteListEnabled(true);
            assertTrue(modern.isUsingWhitelist());
            list.setWhiteListEnabled(false);
            assertFalse(modern.isUsingWhitelist());
        }
    }

    @Test
    void reloadingTheWhiteListAsksTheServer() throws Exception {
        try (var running = new FakeRunningServer1122()) {
            var modern = Allocated.of(Counting.class);
            running.set("playerList", modern);
            new PlayerList(new MinecraftServer()).reloadWhitelist();
            assertEquals(1, modern.reloads);
        }
    }

    /** 1.12 reads back the flag it was given. */
    @Test
    void commandsForAllReadBack() throws Exception {
        try (var running = new FakeRunningServer1122()) {
            var modern = give(running);
            var list = new PlayerList(new MinecraftServer());
            assertFalse(PlayerList.mcc$get$commandsAllowedForAll(list));
            list.setCommandsAllowedForAll(true);
            assertTrue(PlayerList.mcc$get$commandsAllowedForAll(list));
            assertTrue(modern.isAllowCommandsForAllPlayers());
            list.setCommandsAllowedForAll(false);
            assertFalse(PlayerList.mcc$get$commandsAllowedForAll(list));
        }
    }

    /** The names are the files of {@code playerdata} that end in ".dat", without the ending. */
    @Test
    void theSavedPlayers() throws Exception {
        try (var running = new FakeRunningServer1122()) {
            running.worldFolder(dir);
            var list = new PlayerList(new MinecraftServer());
            assertArrayEquals(new String[0], list.getAvailablePlayerDat());
            var data = Files.createDirectories(dir.resolve("playerdata"));
            Files.createFile(data.resolve("abc.dat"));
            Files.createFile(data.resolve("abc.dat_old"));
            Files.createFile(data.resolve("notes.txt"));
            assertArrayEquals(new String[] {"abc"}, list.getAvailablePlayerDat());
        }
    }

    /** A set game type is what every player who joins gets; null leaves players theirs. */
    @Test
    void theForcedGameTypeIsGivenOnJoin() throws Exception {
        try (var running = new FakeRunningServer1122()) {
            var list = new PlayerList(new MinecraftServer());
            var player = AServerPlayer.of(BlocksLevel.of(Map.of()), GameType.SURVIVAL);
            Allocated.set(player, ServerPlayer.class, "server", running.server);
            var joined = PlayerList.class.getDeclaredMethod("mcc$joined", PlayerEvent.PlayerLoggedInEvent.class);
            joined.setAccessible(true);
            try {
                list.setGameType(legacyconnector.v1_12_2.net.minecraft.world.GameType.ADVENTURE);
                joined.invoke(null, new PlayerEvent.PlayerLoggedInEvent(player));
                assertEquals(GameType.ADVENTURE, player.gameMode.getGameModeForPlayer());
            } finally {
                list.setGameType(null);
            }
            player.setGameMode(GameType.SURVIVAL);
            joined.invoke(null, new PlayerEvent.PlayerLoggedInEvent(player));
            assertEquals(GameType.SURVIVAL, player.gameMode.getGameModeForPlayer());
        }
    }
}
