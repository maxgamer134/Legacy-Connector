package legacyconnector.v1_7_10.net.minecraft.server;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.net.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import legacyconnector.v1_7_10.net.minecraft.command.ICommandManager;
import legacyconnector.v1_7_10.net.minecraft.command.ICommandSender;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.world.level.GameType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** What the server answers a mod: its clock, its settings and the console's queue, as 1.7.10's MinecraftServer and DedicatedServer. */
class ServerConsole1710Test {
    @BeforeAll static void boot() {
        GameForTests.living();
    }

    /** A console that runs nothing and notes what it was asked; the first line queues another one. */
    private static final class Console extends DedicatedServer {
        final List<String> ran = new ArrayList<>();

        Console() {
            super(null);
        }

        @Override
        public ICommandManager getCommandManager() {
            return new ICommandManager() {
                @Override public int executeCommand(ICommandSender sender, String command) {
                    ran.add(command);
                    if (command.equals("first")) addPendingCommand("second", sender);
                    return 1;
                }

                @Override public List getPossibleCommands(ICommandSender sender, String prefix) {
                    return List.of();
                }

                @Override public List getPossibleCommands(ICommandSender sender) {
                    return List.of();
                }

                @Override public Map getCommands() {
                    return Map.of();
                }
            };
        }
    }

    /** The queue was emptied line by line, so a line queued by a running one ran in the same pass. */
    @Test void aLineQueuedWhileTheQueueRunsRunsToo() {
        var console = new Console();
        console.addPendingCommand("first", console);
        console.executePendingCommands();
        assertEquals(List.of("first", "second"), console.ran);
    }

    /** The clock was the wall clock; mods keep these numbers and compare them with it. */
    @Test void theServerClockIsTheWallClock() {
        long before = System.currentTimeMillis();
        long said = MinecraftServer.getSystemTimeMillis();
        assertTrue(Math.abs(said - before) < 60_000L, "server time " + said + " against " + before);
    }

    @Test void aPlayersLastActionIsOnTheSameClockAndTheTickRuns() throws Exception {
        var modern = AServerPlayer.of(BlocksLevel.of(Map.of()).withWorldData().withServer(), GameType.SURVIVAL);
        var player = new EntityPlayerMP(modern);
        player.markPlayerActive();
        long now = System.currentTimeMillis();
        assertTrue(Math.abs(player.getLastActiveTime() - now) < 60_000L, "last action " + player.getLastActiveTime() + " against " + now);
        player.onUpdateEntity();
        assertEquals(1, modern.ticked);
    }

    @Test void aServerWithNothingBehindItKeepsWhatItIsTold() {
        var server = new DedicatedServer(null);
        assertEquals(4, server.getOpPermissionLevel());
        assertSame(server.getServerStatusResponse(), server.getServerStatusResponse());
        assertEquals(256, server.getBuildLimit());
        server.setBuildLimit(128);
        assertEquals(128, server.getBuildLimit());
        assertTrue(server.getCanSpawnAnimals());
        server.setCanSpawnAnimals(false);
        assertFalse(server.getCanSpawnAnimals());
        server.setCanSpawnNPCs(false);
        assertFalse(server.getCanSpawnNPCs());
        assertEquals(-1, server.getServerPort());
        assertFalse(server.serverIsInRunLoop());
        assertTrue(server.allowSpawnMonsters());
    }

    /** The setters reach the running server's own settings. */
    @Test void theSettingsReachTheRunningServer() throws Exception {
        var running = Allocated.of(net.minecraft.server.dedicated.DedicatedServer.class);
        var server = new DedicatedServer(running);
        server.setMOTD("A mod's greeting");
        assertEquals("A mod's greeting", server.getMOTD());
        server.setAllowFlight(true);
        assertTrue(server.isFlightAllowed());
        server.setOnlineMode(true);
        assertTrue(server.isServerInOnlineMode());
        server.setOnlineMode(false);
        assertFalse(server.isServerInOnlineMode());
    }

    /** A server a mod made itself runs its own run() on a thread of its own. */
    @Test void aModsOwnServerIsStartedOnAThread() throws Exception {
        var ran = new CountDownLatch(1);
        var server = new MinecraftServer(new File("unused"), Proxy.NO_PROXY) {
            @Override public void run() {
                ran.countDown();
            }
        };
        server.startServerThread();
        assertTrue(ran.await(10, TimeUnit.SECONDS));
    }
}
