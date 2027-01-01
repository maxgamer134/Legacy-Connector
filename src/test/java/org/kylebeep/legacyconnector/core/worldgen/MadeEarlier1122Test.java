package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;
import org.kylebeep.legacyconnector.core.SavedChunks;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/** What a 1.12.2 generator hears in the overworld when it asks {@code isChunkGeneratedAt}: chunk 0,0 is populated, as the game's own features step does it. */
class MadeEarlier1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @TempDir
    Path folder;
    private BlocksLevel level;
    private GenRegionForTests region;
    private SavedChunks saved;

    private static final class Held extends GenerationChunkHolder {
        private final ChunkAccess chunk;
        private final boolean done;

        Held(int x, int z, ChunkAccess chunk, boolean done) {
            super(new ChunkPos(x, z));
            this.chunk = chunk;
            this.done = done;
        }

        @Override public ChunkAccess getChunkIfPresentUnchecked(ChunkStatus status) { return status == ChunkStatus.FULL && !done ? null : chunk; }
        @Override public int getTicketLevel() { return 0; }
        @Override public int getQueueLevel() { return 0; }
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void aRegion() throws Exception {
        level = BlocksLevel.of(new HashMap<>()).withServer();
        var access = Allocated.of(LevelStorageSource.LevelStorageAccess.class);
        Allocated.set(access, LevelStorageSource.LevelStorageAccess.class, "levelDirectory", new LevelStorageSource.LevelDirectory(folder));
        Allocated.set(access, LevelStorageSource.LevelStorageAccess.class, "resources", new HashMap<>());
        Allocated.set(level.getServer(), net.minecraft.server.MinecraftServer.class, "storageSource", access);
        region = GenRegionForTests.readable().in(level);
        held(Set.of(), true);
        var made = SavedChunks.class.getDeclaredConstructor(File.class);
        made.setAccessible(true);
        saved = made.newInstance(folder.toFile());
        var levels = SavedChunks.class.getDeclaredField("LEVELS");
        levels.setAccessible(true);
        ((Map<ServerLevel, SavedChunks>) levels.get(null)).put(level, saved);
    }

    /** The chunks up to eight away; {@code done} are finished, {@code real} is false for the copies of a preview. */
    private void held(Set<ChunkPos> done, boolean real) throws Exception {
        var chunk = region.getChunk(0, 0);
        Allocated.set(region, WorldGenRegion.class, "cache", StaticCache2D.create(0, 0, 8, (x, z) -> new Held(x, z, real ? chunk : null, done.contains(new ChunkPos(x, z)))));
    }

    private void aPlayerAt(double x, double z) throws Exception {
        var player = Allocated.of(ServerPlayer.class);
        Allocated.set(player, net.minecraft.world.entity.Entity.class, "position", new Vec3(x, 80, z));
        level.here = List.of(player);
        var players = Allocated.of(net.minecraft.server.dedicated.DedicatedPlayerList.class);
        Allocated.set(players, net.minecraft.server.players.PlayerList.class, "viewDistance", 10);
        Allocated.set(level.getServer(), net.minecraft.server.MinecraftServer.class, "playerList", players);
    }

    private String made(int from, int to) {
        World world = WorldBridge1122.wrap(region);
        var out = new StringBuilder();
        for (int x = from; x <= to; x++) for (int z = from; z <= to; z++) if (world.isChunkGeneratedAt(x, z)) out.append(x).append(',').append(z).append(' ');
        return out.toString().trim();
    }

    /** The region itself has every chunk up to eight away, most of them without any ground. */
    @Test
    void onlyTheFourOfThePopulationStand() {
        assertEquals("0,0 0,1 1,0 1,1", made(-9, 9));
    }

    @Test
    void finishedAndSavedChunksStand() throws Exception {
        held(Set.of(new ChunkPos(3, 0)), true);
        var finished = SavedChunks.class.getDeclaredMethod("finished", int.class, int.class);
        finished.setAccessible(true);
        finished.invoke(saved, -3, 2);
        assertEquals("-3,2 0,0 0,1 1,0 1,1 3,0", made(-9, 9));
    }

    /** The player comes from the west: 1.12 would have made what is nearer to them already. Here nobody has, so there is nothing to take over. */
    @Test
    void aNearerChunkNobodyMadeYetDoesNotStand() throws Exception {
        aPlayerAt(-72, 8);
        assertEquals("0,0 0,1 1,0 1,1", made(-9, 9));
    }

    /** As GregTech looks for the height of a grid of 3x3 chunks: the note of the first made chunk, or a new measure. */
    @Test
    void aGridWithoutMadeChunksIsMeasured() throws Exception {
        aPlayerAt(-72, 8);
        World world = WorldBridge1122.wrap(region);
        var taken = new java.util.TreeSet<String>();
        for (int gx = -1; gx <= 1; gx++) for (int gz = -1; gz <= 1; gz++) {
            for (int i = 0; i < 9; i++) if (world.isChunkGeneratedAt(gx * 3 + i / 3, gz * 3 + i % 3)) taken.add(gx + "," + gz);
        }
        assertEquals(Set.of("0,0"), taken);
    }

    /** The neighbours of land drawn for a preview are copies, also those of saved chunks. */
    @Test
    void aPreviewTakesNothingOver() throws Exception {
        held(Set.of(), false);
        var finished = SavedChunks.class.getDeclaredMethod("finished", int.class, int.class);
        finished.setAccessible(true);
        finished.invoke(saved, -3, 2);
        assertEquals("0,0 0,1 1,0 1,1", made(-9, 9));
    }

    /** Whether a chunk is loaded is another question, and keeps its answer. */
    @Test
    void theRegionsChunksStayLoaded() {
        var provider = WorldBridge1122.wrap(region).mcc$serverChunkProvider();
        assertTrue(provider.chunkExists(3, 0));
        assertTrue(provider.chunkExists(-8, 8));
    }
}
