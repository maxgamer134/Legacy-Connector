package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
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
        /** Where every chunk can be loaded: the ones that are, and the ones with a ticket. The game lets go of the others after each tick. */
        java.util.Set<Long> many, ticketed;

        private Chunks() {
            super(null, null, null, null, null, null, 0, 0, false, null, null, null);
        }

        /** A loaded chunk always has one. */
        ChunkHolder ready;

        @Override public ChunkHolder getVisibleChunkIfPresent(long pos) { return there && pos == 0 || many != null && many.contains(pos) ? ready : holders.get(pos); }
        @Override public LevelChunk getChunkNow(int x, int z) { return there && x == 0 && z == 0 || many != null && many.contains(ChunkPos.asLong(x, z)) ? chunk : null; }

        @Override
        public ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean required) {
            if (required && getChunkNow(x, z) == null) {
                loads.add(x + "," + z);
                if (meanwhile != null) meanwhile.run();
                there |= x == 0 && z == 0;
                if (many != null) many.add(ChunkPos.asLong(x, z));
            }
            return getChunkNow(x, z);
        }

        @Override
        public <T> void addRegionTicket(TicketType<T> type, ChunkPos pos, int distance, T value) {
            assertEquals(ExplicitLoads.KEPT, type.timeout(), "it runs out by itself");
            if (ticketed != null) ticketed.add(pos.toLong());
            tickets.add(pos.x + "," + pos.z + (distance == 0 ? "" : " ticking " + distance));
        }

        @Override
        public <T> void removeRegionTicket(TicketType<T> type, ChunkPos pos, int distance, T value) {
            tickets.add("no more " + pos.x + "," + pos.z + (distance == 0 ? "" : " ticking " + distance));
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

        /** As for a chunk that was only read; a chunk near a player or the spawn has a lower one. */
        int ticket;

        @Override public int getTicketLevel() { return ticket; }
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
        machines(0);
        var ready = Allocated.of(Holder.class);
        ready.latest = chunks.chunk;
        ready.ready = true;
        ready.ticket = 33;
        chunks.ready = ready;
        chunks.holders = new HashMap<>();
        chunks.loads = new ArrayList<>();
        chunks.tickets = new ArrayList<>();
        Allocated.set(level, BlocksLevel.class, "chunks", chunks);
    }

    /** What stands in the chunk 0,0. */
    private void machines(int count) throws ReflectiveOperationException {
        var there = new HashMap<net.minecraft.core.BlockPos, net.minecraft.world.level.block.entity.BlockEntity>();
        for (int i = 0; i < count; i++) there.put(new net.minecraft.core.BlockPos(i, 64, 0), null);
        Allocated.set(chunks.chunk, ChunkAccess.class, "blockEntities", there);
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

    /** In a mod's handler for the server's start, as the platforms run it. */
    private static boolean starting(java.util.function.BooleanSupplier call) {
        boolean[] answer = new boolean[1];
        LegacySearches.starting("explicitloads", () -> legacyconnector.v1_7_10.net.minecraft.world.World.mcc$loadingReads(() -> answer[0] = call.getAsBoolean()));
        return answer[0];
    }

    /** The first tick would let go of it, and the mod wants it then. */
    @Test
    void aChunkLoadedWhileTheServerStartsIsKeptAsWell() throws Exception {
        explored();
        for (boolean old : new boolean[] {true, false}) {
            chunks.there = false;
            chunks.loads.clear();
            chunks.tickets.clear();
            tick(old ? 0 : 2 * ExplicitLoads.KEPT);
            assertTrue(starting(() -> old ? of1710(0, 0) : of1122(0, 0)));
            assertEquals(List.of("0,0"), chunks.loads);
            assertEquals(List.of("0,0"), chunks.tickets);
        }
        ((Holder) chunks.ready).ticket = 31; // near the spawn
        chunks.tickets.clear();
        tick(4 * ExplicitLoads.KEPT);
        assertTrue(starting(() -> of1710(0, 0) && of1122(0, 0)));
        assertEquals(List.of(), chunks.tickets, "others keep it");
    }

    @Test
    void whileTheServerStartsLoadChunkMakesOneIn1710Only() throws Exception {
        tick(0);
        assertFalse(starting(() -> of1122(0, 0)));
        assertEquals(List.of(), chunks.loads, "loadChunk made none in 1.12.2, provideChunk did");
        assertEquals(List.of(), chunks.tickets);
        assertTrue(starting(() -> of1710(0, 0)), "in 1.7.10 it did");
        assertEquals(List.of("0,0"), chunks.loads);
    }

    private static final class Stored extends legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk {
        private Stored() {
            super(null, 0, 0);
        }

        @Override
        public void onChunkLoad() {}
    }

    /** What a mod's own storage has never reaches the game's save; what it has not is the game's, and the storage is asked once. */
    @Test
    void aModsOwnStorageComesFirstIn1710() throws Exception {
        explored();
        var world = (legacyconnector.v1_7_10.net.minecraft.world.WorldServer) legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
        var storage = new testmod1710.Machine1710.Storage();
        storage.chunk = Allocated.of(Stored.class);
        assertSame(storage.chunk, new legacyconnector.v1_7_10.net.minecraft.world.gen.ChunkProviderServer(world, storage, null).loadChunk(0, 0));
        assertEquals(List.of("load 0 0"), storage.asked);
        assertEquals(List.of(), chunks.loads);
        assertEquals(List.of(), chunks.tickets);
        storage.chunk = null;
        var games = new legacyconnector.v1_7_10.net.minecraft.world.gen.ChunkProviderServer(world, storage, null).loadChunk(0, 0);
        assertFalse(games instanceof legacyconnector.v1_7_10.net.minecraft.world.chunk.EmptyChunk);
        assertEquals(List.of("load 0 0", "load 0 0"), storage.asked);
        assertEquals(List.of("0,0"), chunks.loads);
    }

    @Test
    void aModsOwnStorageIsTheOnlyOneIn1122() throws Exception {
        explored();
        var world = (legacyconnector.v1_12_2.net.minecraft.world.WorldServer) org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level);
        var storage = new testmod1122.Machine1122.Storage();
        assertNull(new legacyconnector.v1_12_2.net.minecraft.world.gen.ChunkProviderServer(world, storage, null).loadChunk(0, 0));
        assertEquals(List.of("load 0 0"), storage.asked);
        assertEquals(List.of(), chunks.loads);
        assertEquals(List.of(), chunks.tickets);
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

    /** 1.7.10's chunksToUnload: the hold ends with both tickets it can have, and only a hold of the layer's own. */
    @Test
    void aChunkThatAModWantsUnloadedIsLetGo() throws Exception {
        explored();
        tick(0);
        ExplicitLoads.letGo(level, 0, 0);
        assertEquals(List.of(), chunks.tickets, "nobody asked for it, so others keep it");
        assertTrue(of1710(0, 0));
        tick(1);
        ExplicitLoads.letGo(level, 0, 0);
        assertEquals(List.of("no more 0,0", "no more 0,0 ticking 1"), chunks.tickets);
        tick(2);
        assertTrue(of1710(0, 0));
        assertEquals(List.of(), chunks.tickets, "the next call finds it there and holds nothing that was let go");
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
        assertEquals(List.of("0,0 ticking 1"), chunks.tickets, "1.12.2 asks for it as well: it is saved, and may have machines");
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
        assertEquals(List.of("0,0 ticking 1"), chunks.tickets);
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

    private void fetch(int x, int z) {
        var world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level);
        assertNotNull(new legacyconnector.v1_12_2.net.minecraft.world.gen.ChunkProviderServer(world).provideChunk(x, z));
    }

    /** One tick of a handler that fetches the chunk. */
    private void handled(int tick, int x, int z) throws ReflectiveOperationException {
        tick(tick);
        ExplicitLoads.inHandlers(() -> fetch(x, z));
    }

    @Test
    void aChunkATickHandlerFetchesInEveryTickIsLoadedAndItsMachinesWork() throws Exception {
        explored();
        machines(1);
        for (int tick = 1; tick < ExplicitLoads.RUNNING; tick++) {
            handled(tick, 0, 0);
            ExplicitLoads.inHandlers(() -> fetch(0, 0)); // a second time in one tick is no further tick
            assertEquals(List.of(), chunks.loads);
            assertEquals(List.of(), chunks.tickets);
        }
        handled(ExplicitLoads.RUNNING, 0, 0);
        assertEquals(List.of("0,0"), chunks.loads);
        assertEquals(List.of("0,0 ticking 1"), chunks.tickets);
        for (int tick = ExplicitLoads.RUNNING + 1; tick < 2 * ExplicitLoads.KEPT; tick++) {
            handled(tick, 0, 0);
            assertEquals(List.of("0,0 ticking 1"), chunks.tickets, "its time starts anew at " + tick);
        }
        assertEquals(List.of("0,0"), chunks.loads);
    }

    @Test
    void aHandlerThatWasPutOffForSomeTicksCounts() throws Exception {
        explored();
        for (int i = 1; i <= ExplicitLoads.RUNNING; i++) {
            assertEquals(List.of(), chunks.loads);
            handled(i * ExplicitLoads.GAP, 0, 0);
        }
        assertEquals(List.of("0,0"), chunks.loads);
    }

    public static final class Handler {
        Runnable fetch;
        boolean server;

        @legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent
        public void world(legacyconnector.v1_12_2.net.minecraftforge.fml.common.gameevent.TickEvent.WorldTickEvent e) {
            if (!server) fetch.run();
        }

        @legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent
        public void server(legacyconnector.v1_12_2.net.minecraftforge.fml.common.gameevent.TickEvent.ServerTickEvent e) {
            if (server) fetch.run();
        }
    }

    @Test
    void theTickEventsOfAModAreSuchHandlers() throws Exception {
        explored();
        var bridge = Class.forName("org.kylebeep.legacyconnector.v1_12_2.bridge.EventBridge1122");
        var phase = legacyconnector.v1_12_2.net.minecraftforge.fml.common.gameevent.TickEvent.Phase.START;
        var ofWorld = bridge.getDeclaredMethod("worldTick", Level.class, phase.getClass());
        var ofServer = bridge.getDeclaredMethod("serverTick", phase.getClass());
        ofWorld.setAccessible(true);
        ofServer.setAccessible(true);
        var handler = new Handler();
        handler.fetch = () -> fetch(0, 0);
        legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(handler);
        try {
            for (boolean server : new boolean[] {true, false}) {
                handler.server = server;
                chunks.there = false;
                chunks.loads.clear();
                for (int i = 1; i <= ExplicitLoads.RUNNING; i++) {
                    tick((server ? 0 : 10 * ExplicitLoads.KEPT) + i);
                    assertEquals(List.of(), chunks.loads);
                    if (server) ofServer.invoke(null, phase);
                    else ofWorld.invoke(null, level, phase);
                }
                assertEquals(List.of("0,0"), chunks.loads, server ? "server tick" : "world tick");
            }
        } finally {
            legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(handler);
        }
    }

    @Test
    void aFetchedChunkThatWasNeverMadeIsAskedFor() throws Exception {
        for (int tick = 1; tick <= ExplicitLoads.RUNNING; tick++) handled(tick, 3, 4);
        assertEquals(List.of("3,4"), chunks.tickets, "no machine stands in a chunk nobody ever saw");
        assertEquals(List.of(), chunks.loads);
    }

    @Test
    void whatSomethingElseKeepsGetsATicketOnlyOnceThatLetsGo() throws Exception {
        explored();
        machines(1);
        chunks.there = true;
        int tick = 1;
        for (; tick < 3 * ExplicitLoads.RUNNING; tick++) {
            handled(tick, 0, 0);
            assertEquals(List.of(), chunks.tickets);
        }
        chunks.there = false;
        handled(tick, 0, 0);
        assertEquals(List.of("0,0"), chunks.loads);
        assertEquals(List.of("0,0 ticking 1"), chunks.tickets);
    }

    @Test
    void aChunkWithMachinesIsKeptSoThatTheyWork() throws Exception {
        explored();
        for (java.util.function.BooleanSupplier call : List.<java.util.function.BooleanSupplier>of(() -> of1710(0, 0), () -> of1122(0, 0))) {
            tick(level.getServer().getTickCount() + 2 * ExplicitLoads.KEPT);
            chunks.there = false;
            machines(1);
            assertTrue(call.getAsBoolean());
            assertEquals(List.of("0,0 ticking 1"), chunks.tickets);
            machines(0);
            tick(level.getServer().getTickCount() + 1);
            assertTrue(call.getAsBoolean());
            assertEquals(List.of("0,0"), chunks.tickets, "without one the chunks around it are not needed");
        }
    }

    @Test
    void aSavedChunkThatComesLaterMayHaveMachines() throws Exception {
        explored();
        holder(0, 0, true);
        assertFalse(of1710(0, 0));
        assertEquals(List.of("0,0 ticking 1"), chunks.tickets);
        assertEquals(List.of(), chunks.loads);
    }

    @Test
    void theEdgeOfWhatAPlayerSeesNeedsATicketForItsMachinesOnly() throws Exception {
        chunks.there = true;
        level.still = true;
        assertTrue(of1710(0, 0));
        assertTrue(of1122(0, 0));
        assertEquals(List.of(), chunks.tickets);
        machines(1);
        assertTrue(of1122(0, 0));
        assertEquals(List.of("0,0 ticking 1"), chunks.tickets);
    }

    @Test
    void aFetchedChunkAtTheEdgeOfWhatAPlayerSeesWorksToo() throws Exception {
        chunks.there = true;
        level.still = true;
        machines(1);
        for (int tick = 1; tick <= ExplicitLoads.RUNNING; tick++) {
            assertEquals(List.of(), chunks.tickets);
            handled(tick, 0, 0);
        }
        assertEquals(List.of("0,0 ticking 1"), chunks.tickets);
        assertEquals(List.of(), chunks.loads);
    }

    @Test
    void probesKeepNothing() throws Exception {
        explored();
        for (int tick = 1; tick < 3 * ExplicitLoads.RUNNING * ExplicitLoads.GAP; tick++) {
            tick(tick);
            fetch(0, 0); // a machine's tick, a command: no handler
            int at = tick;
            ExplicitLoads.inHandlers(() -> fetch(40 + at, 7)); // another place in every tick
            if (tick % (ExplicitLoads.GAP + 1) == 0) ExplicitLoads.inHandlers(() -> fetch(9, 9)); // now and then
            assertEquals(List.of(), chunks.tickets);
        }
        assertEquals(List.of(), chunks.loads);
    }

    @Test
    void aHandlerThatFailedIsOver() throws Exception {
        explored();
        for (int tick = 1; tick < 3 * ExplicitLoads.RUNNING; tick++) {
            tick(tick);
            org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> ExplicitLoads.inHandlers(() -> {
                throw new IllegalStateException("of the mod");
            }));
            fetch(0, 0);
        }
        assertEquals(List.of(), chunks.loads);
    }

    @Test
    void tickHandlersKeepABoundedNumberAndLeaveTheOtherBoundAlone() throws Exception {
        for (int tick = 1; tick <= ExplicitLoads.RUNNING; tick++) for (int i = tick(tick, 0); i < 2 * ExplicitLoads.MOST_FETCHED; i++) {
            int x = 10 + i;
            ExplicitLoads.inHandlers(() -> fetch(x, 7));
        }
        assertEquals(ExplicitLoads.MOST_FETCHED, chunks.tickets.size());
        chunks.tickets.clear();
        of1710(5, 5);
        assertEquals(List.of("5,5"), chunks.tickets);
    }

    @Test
    void savedChunksAboveTheBoundAreNotReadAgainAndAgainAndTheOthersAFewAtATime() throws Exception {
        for (int x = 9; x < 23; x++) for (int z = 9; z < 23; z++) save(x, z, "minecraft:full");
        chunks.many = new java.util.HashSet<>();
        chunks.ticketed = new java.util.HashSet<>();
        for (int tick = 1; tick <= 120; tick++) {
            int before = chunks.loads.size();
            tick(tick);
            ExplicitLoads.inHandlers(() -> {
                for (int x = 10; x < 22; x++) for (int z = 10; z < 22; z++) fetch(x, z);
            });
            assertTrue(chunks.loads.size() - before <= ExplicitLoads.READ_AT_ONCE, "in tick " + tick);
            chunks.many.retainAll(chunks.ticketed);
        }
        assertEquals(ExplicitLoads.MOST_FETCHED, chunks.loads.size());
        assertEquals(ExplicitLoads.MOST_FETCHED, new java.util.HashSet<>(chunks.loads).size());
        assertEquals(ExplicitLoads.MOST_FETCHED, chunks.ticketed.size());
    }

    private int tick(int tick, int first) throws ReflectiveOperationException {
        tick(tick);
        return first;
    }
}
