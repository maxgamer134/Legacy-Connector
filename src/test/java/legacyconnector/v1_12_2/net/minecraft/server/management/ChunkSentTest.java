package legacyconnector.v1_12_2.net.minecraft.server.management;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.level.ServerPlayer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12.2 answered whether a chunk was sent from a field; spawners ask for every chunk around every player, every tick. */
class ChunkSentTest {
    private final int[] lists = new int[1];

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private boolean loaded = true;

    private PlayerChunkMap map(List<ServerPlayer> watchers, boolean there) {
        return new PlayerChunkMap((net.minecraft.server.level.ServerLevel) null) {
            @Override
            public boolean contains(int x, int z) {
                return there;
            }

            @Override
            public boolean mcc$loaded(int x, int z) {
                return loaded;
            }

            @Override
            public List<ServerPlayer> mcc$watchers(int x, int z) {
                return watchers;
            }

            @Override
            public List<EntityPlayerMP> mcc$players(int x, int z) {
                lists[0]++;
                return new ArrayList<>(Collections.nCopies(watchers.size(), null));
            }
        };
    }

    @Test
    void askingBuildsNoListOfPlayers() {
        var watched = Collections.<ServerPlayer>singletonList(null);
        assertTrue(new PlayerChunkMapEntry(map(watched, true), 0, 0).isSentToPlayers());
        assertFalse(new PlayerChunkMapEntry(map(List.of(), true), 0, 0).isSentToPlayers());
        assertFalse(new PlayerChunkMapEntry(map(watched, false), 0, 0).isSentToPlayers());
        assertEquals(0, lists[0]);
    }

    /** A chunk in a player's view that is still being made: 1.12.2 had not sent it, so a spawner does not read it (#749). */
    @Test
    void aChunkStillBeingMadeWasNotSent() {
        loaded = false;
        assertFalse(new PlayerChunkMapEntry(map(Collections.<ServerPlayer>singletonList(null), true), 0, 0).isSentToPlayers());
    }

    @Test
    void aModsAnswerCounts() {
        var watched = Collections.<ServerPlayer>singletonList(null);
        var own = new PlayerChunkMapEntry(map(watched, true), 0, 0) {
            @Override
            public List<EntityPlayerMP> getWatchingPlayers() {
                return List.of();
            }
        };
        assertFalse(own.isSentToPlayers());
        var written = new PlayerChunkMapEntry(map(watched, true), 0, 0);
        PlayerChunkMapEntry.mcc$set$sentToPlayers(written, false);
        assertFalse(written.isSentToPlayers());
    }
}
