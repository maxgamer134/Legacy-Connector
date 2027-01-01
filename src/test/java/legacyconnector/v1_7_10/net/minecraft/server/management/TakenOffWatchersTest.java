package legacyconnector.v1_7_10.net.minecraft.server.management;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod that clears a chunk takes off its first watcher until nobody is left (1.7.10's and 1.12.2's watchers dropped him from their list); the chunks of a player's own view are such chunks too. */
class TakenOffWatchersTest {
    @BeforeAll
    static void boot() {
        GameForTests.living();
    }

    /** The game's chunk map with the same players in view of every chunk. */
    private static final class Seen extends ChunkMap {
        private List<ServerPlayer> players;

        private Seen() {
            super(null, null, null, null, null, null, null, null, null, null, null, 0, false);
        }

        @Override
        public List<ServerPlayer> getPlayers(ChunkPos pos, boolean border) {
            return players;
        }

        @Override
        public net.minecraft.server.level.ChunkHolder getVisibleChunkIfPresent(long pos) {
            try {
                return Allocated.of(net.minecraft.server.level.ChunkHolder.class);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
    }

    private static BlocksLevel seenBy(int count) throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withServer();
        var map = Allocated.of(Seen.class);
        map.players = count == 1 ? List.of(AServerPlayer.of(level, GameType.SURVIVAL)) : List.of(AServerPlayer.of(level, GameType.SURVIVAL), AServerPlayer.of(level, GameType.SURVIVAL));
        Allocated.set(level.getChunkSource(), ServerChunkCache.class, "chunkMap", map);
        level.holder = Allocated.of(net.minecraft.server.level.ChunkHolder.class); // every chunk is loaded
        return level;
    }

    @Test
    void aWatcherOf1710IsClearedByTakingOffTheFirst() throws ReflectiveOperationException {
        var manager = new PlayerManager(seenBy(2));
        var watcher = manager.getOrCreateChunkWatcher(5, -7, true);
        int steps = 0;
        while (PlayerManager.PlayerInstance.mcc$get$playersWatchingChunk(watcher).size() > 0) {
            assertTrue(++steps <= 2, "still watched after " + (steps - 1) + " players were taken off");
            watcher.removePlayer((legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP) PlayerManager.PlayerInstance.mcc$get$playersWatchingChunk(watcher).get(0));
        }
        assertEquals(2, steps);
        // who asks anew finds nobody either; the players' own view stays the game's, and packets for the chunk still go to them
        assertEquals(0, PlayerManager.PlayerInstance.mcc$get$playersWatchingChunk(manager.getOrCreateChunkWatcher(5, -7, true)).size());
    }

    /** The originals kept one object per chunk: a mod that looks it up again in its loop comes to an end too. */
    @Test
    void aWatcherLookedUpAgainKnowsWhoWasTakenOff() throws ReflectiveOperationException {
        var level = seenBy(2);
        var manager = new PlayerManager(level);
        var held = PlayerManager.PlayerInstance.mcc$get$playersWatchingChunk(manager.getOrCreateChunkWatcher(5, -7, true));
        var all = List.copyOf(held);
        int steps = 0;
        for (PlayerManager.PlayerInstance now; (now = manager.getOrCreateChunkWatcher(5, -7, false)) != null; ) {
            assertTrue(++steps <= 2, "still watched after " + (steps - 1) + " players were taken off");
            var first = (legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP) held.get(0);
            assertTrue(manager.isPlayerWatchingChunk(first, 5, -7));
            now.removePlayer(first);
            assertFalse(manager.isPlayerWatchingChunk(first, 5, -7));
        }
        assertEquals(2, steps);
        var back = (legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP) all.get(1);
        manager.getOrCreateChunkWatcher(5, -7, true).addPlayer(back);
        assertEquals(List.of(back), PlayerManager.PlayerInstance.mcc$get$playersWatchingChunk(manager.getOrCreateChunkWatcher(5, -7, false)));
        assertTrue(manager.isPlayerWatchingChunk(back, 5, -7));
        assertTrue(manager.isPlayerWatchingChunk(back, 6, -7), "another chunk is another watcher");
    }

    @Test
    void anEntryLookedUpAgainKnowsWhoWasTakenOff() throws ReflectiveOperationException {
        var map = new legacyconnector.v1_12_2.net.minecraft.server.management.PlayerChunkMap(seenBy(2));
        var held = map.getOrCreateEntry(5, -7).getWatchingPlayers();
        int steps = 0;
        for (legacyconnector.v1_12_2.net.minecraft.server.management.PlayerChunkMapEntry now; (now = map.getEntry(5, -7)) != null; ) {
            assertTrue(++steps <= 2, "still watched after " + (steps - 1) + " players were taken off");
            var first = held.get(0);
            assertTrue(map.isPlayerWatchingChunk(first, 5, -7));
            now.removePlayer(first);
            assertFalse(map.isPlayerWatchingChunk(first, 5, -7));
        }
        assertEquals(2, steps);
        assertEquals(0, map.getOrCreateEntry(5, -7).getWatchingPlayers().size());
        assertSame(map.getOrCreateEntry(6, -7), map.getEntry(6, -7));
    }

    /** The table does not grow with every chunk ever asked for: who is watched no more is dropped, as in the originals. */
    @Test
    void chunksNobodyWatchesAreForgotten() throws ReflectiveOperationException {
        var level = seenBy(1);
        var map = (Seen) level.getChunkSource().chunkMap;
        var table = new org.kylebeep.legacyconnector.core.ChunkWatcherTable<Object>();
        for (int x = 0; x < 256; x++) table.get(level, x, 0, true, Object::new, o -> false);
        assertTrue(table.known(0, 0) != null);
        map.players = List.of();
        table.get(level, 1000, 0, true, Object::new, o -> false);
        assertTrue(table.known(0, 0) == null);
        assertTrue(table.known(1000, 0) != null);
    }

    @Test
    void theListGivenBeforeLosesThePlayerAndHeComesBack() throws ReflectiveOperationException {
        var watcher = new PlayerManager(seenBy(1)).getOrCreateChunkWatcher(5, -7, true);
        var list = PlayerManager.PlayerInstance.mcc$get$playersWatchingChunk(watcher);
        var player = (legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP) list.get(0);
        watcher.removePlayer(player);
        assertEquals(List.of(), list);
        watcher.removePlayer(player);
        watcher.removePlayer(null);
        watcher.addPlayer(player);
        var again = PlayerManager.PlayerInstance.mcc$get$playersWatchingChunk(watcher);
        assertEquals(1, again.size());
        assertSame(player, again.get(0));
    }

    @Test
    void anEntryOf1122IsClearedByTakingOffTheFirst() throws ReflectiveOperationException {
        var level = seenBy(2);
        var map = new legacyconnector.v1_12_2.net.minecraft.server.management.PlayerChunkMap(level);
        var entry = map.getOrCreateEntry(5, -7);
        var first = entry.getWatchingPlayers().get(0);
        assertTrue(entry.containsPlayer(first));
        int steps = 0;
        while (!entry.getWatchingPlayers().isEmpty()) {
            assertTrue(++steps <= 2, "still watched after " + (steps - 1) + " players were taken off");
            entry.removePlayer(entry.getWatchingPlayers().get(0));
        }
        assertEquals(2, steps);
        assertFalse(entry.containsPlayer(first));
        entry.addPlayer(first);
        assertEquals(List.of(first), entry.getWatchingPlayers());
        assertTrue(entry.containsPlayer(first));
    }

    /** In the originals it is one list: who was given it sees the next changes too, and a player who left the chunk and comes back watches it again. */
    @Test
    void whoComesBackWatchesAgain() throws ReflectiveOperationException {
        var level = seenBy(1);
        var map = (Seen) level.getChunkSource().chunkMap;
        var players = map.players;
        var watcher = new PlayerManager(level).getOrCreateChunkWatcher(5, -7, true);
        var list = PlayerManager.PlayerInstance.mcc$get$playersWatchingChunk(watcher);
        assertSame(list, PlayerManager.PlayerInstance.mcc$get$playersWatchingChunk(watcher));
        var entry = new legacyconnector.v1_12_2.net.minecraft.server.management.PlayerChunkMap(level).getOrCreateEntry(5, -7);
        assertSame(entry.getWatchingPlayers(), entry.getWatchingPlayers());
        watcher.removePlayer((legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP) list.get(0));
        entry.removePlayer(entry.getWatchingPlayers().get(0));
        assertEquals(List.of(), list);
        map.players = List.of();
        assertEquals(0, PlayerManager.PlayerInstance.mcc$get$playersWatchingChunk(watcher).size());
        assertEquals(0, entry.getWatchingPlayers().size());
        map.players = players;
        assertEquals(1, PlayerManager.PlayerInstance.mcc$get$playersWatchingChunk(watcher).size());
        assertEquals(1, list.size());
        assertEquals(1, entry.getWatchingPlayers().size());
    }

    /** The objects are kept for long: who walks away and back while no mod asks watches again all the same. */
    @Test
    void whoWalksAwayAndBackUnaskedWatchesAgain() throws ReflectiveOperationException {
        var level = seenBy(2);
        var players = ((Seen) level.getChunkSource().chunkMap).players;
        for (var p : players) p.setChunkTrackingView(net.minecraft.server.level.ChunkTrackingView.of(new ChunkPos(5, 0), 10));
        var manager = new PlayerManager(level);
        var map = new legacyconnector.v1_12_2.net.minecraft.server.management.PlayerChunkMap(level);
        var player = (legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP) PlayerManager.PlayerInstance.mcc$get$playersWatchingChunk(manager.getOrCreateChunkWatcher(5, -7, true)).get(0);
        var other = map.getOrCreateEntry(5, -7).getWatchingPlayers().get(0);
        manager.getOrCreateChunkWatcher(5, -7, true).removePlayer(player);
        map.getOrCreateEntry(5, -7).removePlayer(other);
        org.kylebeep.legacyconnector.core.TakenOffWatchers.lookAround();
        assertFalse(manager.isPlayerWatchingChunk(player, 5, -7), "he stays");
        assertFalse(map.isPlayerWatchingChunk(other, 5, -7), "he stays");
        players.get(0).setChunkTrackingView(net.minecraft.server.level.ChunkTrackingView.of(new ChunkPos(60, 0), 10));
        org.kylebeep.legacyconnector.core.TakenOffWatchers.lookAround();
        players.get(0).setChunkTrackingView(net.minecraft.server.level.ChunkTrackingView.of(new ChunkPos(5, 0), 10));
        org.kylebeep.legacyconnector.core.TakenOffWatchers.lookAround();
        assertTrue(manager.isPlayerWatchingChunk(player, 5, -7));
        assertTrue(map.isPlayerWatchingChunk(other, 5, -7));
    }

    /** {@code PlayerChunkMap.removeEntry} walks the entry's list while it takes the players off it. */
    @Test
    void anEntryIsForgottenWithAllItsWatchers() throws ReflectiveOperationException {
        var map = new legacyconnector.v1_12_2.net.minecraft.server.management.PlayerChunkMap(seenBy(2));
        var entry = new legacyconnector.v1_12_2.net.minecraft.server.management.PlayerChunkMapEntry(map, 5, -7) {
            @Override
            public legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk getChunk() {
                return null;
            }
        };
        assertEquals(2, entry.getWatchingPlayers().size());
        map.removeEntry(entry);
        assertEquals(0, entry.getWatchingPlayers().size());
    }

    /** In the originals a player came onto the list with the chunk's entry into the square of the view distance, whoever had taken him off at its border. */
    @Test
    void oneChunkNearerAndHeWatchesAgain() throws ReflectiveOperationException {
        var level = seenBy(2);
        var players = ((Seen) level.getChunkSource().chunkMap).players;
        for (var p : players) p.setChunkTrackingView(net.minecraft.server.level.ChunkTrackingView.of(new ChunkPos(5, 4), 10)); // the chunk lies 11 away: the border
        var watcher = new PlayerManager(level).getOrCreateChunkWatcher(5, -7, true);
        var entry = new legacyconnector.v1_12_2.net.minecraft.server.management.PlayerChunkMap(level).getOrCreateEntry(5, -7);
        var list = PlayerManager.PlayerInstance.mcc$get$playersWatchingChunk(watcher);
        var other = list.get(1);
        var first = entry.getWatchingPlayers().get(0);
        watcher.removePlayer((legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP) list.get(0));
        entry.removePlayer(first);
        assertEquals(List.of(other), PlayerManager.PlayerInstance.mcc$get$playersWatchingChunk(watcher)); // nobody else is touched
        assertEquals(1, entry.getWatchingPlayers().size());
        assertFalse(entry.containsPlayer(first));
        players.get(0).setChunkTrackingView(net.minecraft.server.level.ChunkTrackingView.of(new ChunkPos(5, 3), 10));
        assertEquals(2, PlayerManager.PlayerInstance.mcc$get$playersWatchingChunk(watcher).size());
        assertEquals(2, entry.getWatchingPlayers().size());
        assertTrue(entry.containsPlayer(first));
        // taken off inside the square he stays off there, until he has been outside it
        entry.removePlayer(first);
        assertEquals(1, entry.getWatchingPlayers().size());
        assertEquals(1, entry.getWatchingPlayers().size());
        players.get(0).setChunkTrackingView(net.minecraft.server.level.ChunkTrackingView.of(new ChunkPos(5, 4), 10));
        assertEquals(1, entry.getWatchingPlayers().size());
        players.get(0).setChunkTrackingView(net.minecraft.server.level.ChunkTrackingView.of(new ChunkPos(5, 3), 10));
        assertEquals(2, entry.getWatchingPlayers().size());
    }
}
