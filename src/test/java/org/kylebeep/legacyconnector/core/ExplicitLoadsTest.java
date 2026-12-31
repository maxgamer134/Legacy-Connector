package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkGenerationTask;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.worldgen.LegacySearches;

/** A mod calls {@code ChunkProviderServer.loadChunk} from a tick: a saved chunk is there at once, one that has to be made a little later. */
class ExplicitLoadsTest {
    @TempDir
    Path saves;
    private LevelStorageSource.LevelStorageAccess access;
    private BlocksLevel level;
    private Chunks chunks;
    private int sector = 2;

    /** The game's chunk store: what is loaded, what it was made to load, and the tickets it was given. */
    private static final class Chunks extends ServerChunkCache {
        Map<Long, ChunkHolder> holders;
        LevelChunk chunk;
        boolean there;
        List<String> loads, tickets;
        Runnable meanwhile;

        private Chunks() {
            super(null, null, null, null, null, null, 0, 0, false, null, null, null);
        }

        /** A loaded chunk always has one. */
        ChunkHolder ready;

        @Override public ChunkHolder getVisibleChunkIfPresent(long pos) { return there && pos == 0 ? ready : holders.get(pos); }
        @Override public LevelChunk getChunkNow(int x, int z) { return there && x == 0 && z == 0 ? chunk : null; }

        @Override
        public ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean required) {
            if (required && getChunkNow(x, z) == null) {
                loads.add(x + "," + z);
                if (meanwhile != null) meanwhile.run();
                there |= x == 0 && z == 0;
            }
            return getChunkNow(x, z);
        }

        @Override
        public <T> void addRegionTicket(TicketType<T> type, ChunkPos pos, int distance, T value) {
            assertEquals(ExplicitLoads.KEPT, type.timeout(), "it runs out by itself");
            tickets.add(pos.x + "," + pos.z);
        }
    }

    private static final class Holder extends ChunkHolder {
        ChunkAccess latest;
        boolean ready;

        private Holder() {
            super(null, 0, null, null, null, null);
        }

        @Override public ChunkAccess getChunkIfPresent(ChunkStatus status) { return ready ? latest : null; }
        @Override public ChunkAccess getLatestChunk() { return latest; }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void aWorld() throws Exception {
        access = LevelStorageSource.createDefault(saves).createAccess("a");
        level = BlocksLevel.of(Map.of()).withWorldData().withServer();
        Allocated.set(level.getServer(), MinecraftServer.class, "storageSource", access);
        Allocated.set(level.getServer(), MinecraftServer.class, "running", true);
        Allocated.set(level, Level.class, "dimension", Level.OVERWORLD);
        chunks = Allocated.of(Chunks.class);
        Allocated.set(chunks, ServerChunkCache.class, "level", level);
        chunks.chunk = level.getChunkSource().getChunkNow(0, 0);
        Allocated.set(chunks.chunk, ChunkAccess.class, "chunkPos", new ChunkPos(0, 0));
        var ready = Allocated.of(Holder.class);
        ready.latest = chunks.chunk;
        ready.ready = true;
        chunks.ready = ready;
        chunks.holders = new HashMap<>();
        chunks.loads = new ArrayList<>();
        chunks.tickets = new ArrayList<>();
        Allocated.set(level, BlocksLevel.class, "chunks", chunks);
    }

    @AfterEach
    void close() throws Exception {
        access.close();
    }

    private void save(int x, int z, String status) throws Exception {
        File file = DimensionType.getStorageFolder(level.dimension(), level.getServer().getWorldPath(LevelResource.ROOT)).resolve("region")
                .resolve("r." + (x >> 5) + "." + (z >> 5) + ".mca").toFile();
        if (!file.isFile()) {
            Files.createDirectories(file.toPath().getParent());
            Files.write(file.toPath(), new byte[8192]);
        }
        SavedChunksTest.save(file, null, x, z, sector++, 100, status, x);
    }

    /** The chunk 0,0 is finished, those around it as far as the game leaves them at the edge of what was explored. */
    private void explored() throws Exception {
        for (int x = -1; x < 2; x++) for (int z = -1; z < 2; z++) save(x, z, x == 0 && z == 0 ? "minecraft:full" : "minecraft:initialize_light");
    }

    private Holder holder(int x, int z, boolean working) throws ReflectiveOperationException {
        var holder = Allocated.of(Holder.class);
        Allocated.set(holder, GenerationChunkHolder.class, "task", new AtomicReference<>(working ? Allocated.of(ChunkGenerationTask.class) : null));
        chunks.holders.put(ChunkPos.asLong(x, z), holder);
        return holder;
    }

    private boolean of1710(int x, int z) {
        var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
        var chunk = new legacyconnector.v1_7_10.net.minecraft.world.gen.ChunkProviderServer(world).loadChunk(x, z);
        assertNotNull(chunk);
        return !(chunk instanceof legacyconnector.v1_7_10.net.minecraft.world.chunk.EmptyChunk);
    }

    private boolean of1122(int x, int z) {
        var world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level);
        return new legacyconnector.v1_12_2.net.minecraft.world.gen.ChunkProviderServer(world).loadChunk(x, z) != null;
    }

    private void nothingLoads() {
        for (boolean old : new boolean[] {true, false}) {
            chunks.tickets.clear();
            assertFalse(old ? of1710(0, 0) : of1122(0, 0));
            assertEquals(List.of(), chunks.loads);
        }
    }

    @Test
    void aSavedChunkIsLoadedOnTheSpot() throws Exception {
        explored();
        assertTrue(of1710(0, 0));
        assertEquals(List.of("0,0"), chunks.loads);
        assertTrue(of1710(0, 0));
        assertEquals(List.of("0,0"), chunks.loads, "it is there");
        chunks.there = false;
        assertTrue(of1122(0, 0));
        assertEquals(List.of("0,0", "0,0"), chunks.loads);
    }

    private void tick(int tick) throws ReflectiveOperationException {
        Allocated.set(level.getServer(), MinecraftServer.class, "tickCount", tick);
        chunks.tickets.clear();
    }

    /** The game itself keeps a chunk loaded this way for one tick: a mod that calls every tick had it read and unloaded over and over. */
    private void keptFromTheLastCall(java.util.function.BooleanSupplier call) throws Exception {
        explored();
        tick(0);
        assertTrue(call.getAsBoolean());
        assertEquals(List.of("0,0"), chunks.tickets, "loaded on the spot");
        for (int now : new int[] {1, ExplicitLoads.KEPT, 2 * ExplicitLoads.KEPT - 1}) {
            tick(now);
            assertTrue(call.getAsBoolean());
            assertEquals(List.of("0,0"), chunks.tickets, "its time starts anew at " + now);
        }
        assertEquals(List.of("0,0"), chunks.loads);
        tick(3 * ExplicitLoads.KEPT - 1);
        assertTrue(call.getAsBoolean());
        assertEquals(List.of(), chunks.tickets, "the time is over, and it is there because somebody else keeps it");
    }

    @Test
    void aLoadedChunkIsKeptFromTheLastCallIn1710() throws Exception {
        keptFromTheLastCall(() -> of1710(0, 0));
    }

    @Test
    void aLoadedChunkIsKeptFromTheLastCallIn1122() throws Exception {
        keptFromTheLastCall(() -> of1122(0, 0));
    }

    @Test
    void anAskedChunkThatHasComeIsKeptFromTheLastCall() throws Exception {
        tick(0);
        assertFalse(of1710(0, 0));
        assertEquals(List.of("0,0"), chunks.tickets);
        chunks.there = true; // the game has made it
        tick(ExplicitLoads.KEPT - 1);
        assertTrue(of1710(0, 0));
        assertEquals(List.of("0,0"), chunks.tickets);
        assertEquals(List.of(), chunks.loads);
    }

    @Test
    void aChunkThatIsThereAnywayGetsNoTicket() {
        chunks.there = true;
        assertTrue(of1710(0, 0));
        assertTrue(of1122(0, 0));
        assertEquals(List.of(), chunks.tickets);
    }

    @Test
    void aChunkThatWasNeverMadeIsAskedForIn1710AndNotThereIn1122() {
        assertFalse(of1710(3, 4));
        assertEquals(List.of("3,4"), chunks.tickets);
        assertFalse(of1122(5, 4));
        assertEquals(List.of("3,4"), chunks.tickets, "1.12.2's loadChunk made none");
        assertEquals(List.of(), chunks.loads);
    }

    @Test
    void aNeighbourThatWouldHaveToBeMadeComesLater() throws Exception {
        explored();
        save(1, 1, "minecraft:features");
        nothingLoads();
        assertEquals(List.of("0,0"), chunks.tickets, "1.12.2 asks for it as well: it is saved");
        var made = holder(1, 1, false); // the game has it further on than the save
        made.latest = chunks.chunk;
        assertEquals(ChunkStatus.FULL, made.latest.getPersistedStatus());
        assertTrue(of1710(0, 0));
    }

    @Test
    void aChunkAWorkerHasInHandComesLater() throws Exception {
        explored();
        holder(0, 0, true);
        nothingLoads();
        assertEquals(List.of("0,0"), chunks.tickets);
        holder(0, 0, false); // the game keeps a note of the chunks around the loaded ones, with nothing going on
        assertTrue(of1710(0, 0));
    }

    @Test
    void notInAStructureSearchNorInTheEventOfAChunk() throws Exception {
        explored();
        LegacySearches.run(new Object(), "Stronghold", 0, 0, false, () -> {
            nothingLoads();
            assertEquals(List.of(), chunks.tickets);
            return null;
        });
        var in1710 = legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest.MCC_CHUNK_LOADING;
        in1710.set(true);
        legacyconnector.v1_12_2.net.minecraft.world.World.mcc$inChunkLoad.set(true);
        try {
            nothingLoads();
        } finally {
            in1710.set(false);
            legacyconnector.v1_12_2.net.minecraft.world.World.mcc$inChunkLoad.remove();
        }
        assertTrue(of1710(0, 0));
    }

    @Test
    void whatRunsWhileAChunkLoadsLoadsNoOther() throws Exception {
        explored();
        chunks.meanwhile = () -> {
            assertFalse(of1710(0, 0));
            assertFalse(of1122(0, 0));
        };
        assertTrue(of1710(0, 0));
        assertEquals(List.of("0,0"), chunks.loads);
    }

    @Test
    void notOnAnotherThreadNorWhenTheServerStops() throws Exception {
        explored();
        var worker = new Thread(this::nothingLoads);
        var failed = new AtomicReference<Throwable>();
        worker.setUncaughtExceptionHandler((t, e) -> failed.set(e));
        worker.start();
        worker.join();
        assertNull(failed.get());
        assertEquals(List.of(), chunks.tickets);
        Allocated.set(level.getServer(), MinecraftServer.class, "running", false);
        nothingLoads();
        assertEquals(List.of(), chunks.tickets);
    }

    @Test
    void aModThatAsksForAnotherChunkEveryTickKeepsABoundedNumber() throws Exception {
        int most = 0;
        var kept = new HashMap<String, Integer>();
        for (int tick = 0; tick < 3 * ExplicitLoads.KEPT; tick++) {
            Allocated.set(level.getServer(), MinecraftServer.class, "tickCount", tick);
            int before = chunks.tickets.size(), now = tick;
            of1710(tick, 7);
            for (String at : chunks.tickets.subList(before, chunks.tickets.size())) kept.put(at, tick + ExplicitLoads.KEPT);
            kept.values().removeIf(until -> until <= now);
            most = Math.max(most, kept.size());
        }
        assertEquals(ExplicitLoads.MOST, most);
        assertEquals(3 * ExplicitLoads.MOST, chunks.tickets.size(), "others get their turn when the first have run out");
    }
}
