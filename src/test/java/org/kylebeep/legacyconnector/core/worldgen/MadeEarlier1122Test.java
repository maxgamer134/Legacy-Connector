package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilitySerializable;
import legacyconnector.v1_12_2.net.minecraftforge.event.AttachCapabilitiesEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;
import org.kylebeep.legacyconnector.core.SavedChunks;
import org.kylebeep.legacyconnector.v1_12_2.bridge.ChunkCapabilities1122;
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
        region.edge = true; // past it the save is asked
        held(Set.of(), true);
        var made = SavedChunks.class.getDeclaredConstructor(File.class);
        made.setAccessible(true);
        saved = made.newInstance(folder.toFile());
        var levels = SavedChunks.class.getDeclaredField("LEVELS");
        levels.setAccessible(true);
        ((Map<ServerLevel, SavedChunks>) levels.get(null)).put(level, saved);
    }

    /** The chunks up to eight away, each its own. */
    private void held() throws Exception {
        Allocated.set(region, WorldGenRegion.class, "cache", StaticCache2D.create(0, 0, 8, (x, z) -> new Held(x, z, region.getChunk(x, z), false)));
    }

    private ProtoChunk at(int x, int z, ChunkStatus status) {
        var chunk = (ProtoChunk) region.getChunk(x, z);
        chunk.setPersistedStatus(status);
        return chunk;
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

    /** The ring at the edge of what a player saw is never finished, and a chunk on its way to light is not yet. */
    @Test
    void aChunkTheGeneratorsAreDoneWithStands() throws Exception {
        held();
        at(-3, 2, ChunkStatus.FEATURES);
        at(-3, 3, ChunkStatus.LIGHT);
        at(-3, 4, ChunkStatus.CARVERS);
        assertEquals("-3,2 -3,3 0,0 0,1 1,0 1,1", made(-9, 9));
    }

    /** What is past the region is asked of the save, what is in it is not: the save may be from the middle of its generators' work. */
    @Test
    void aSavedChunkPastTheRegionStands() throws Exception {
        held();
        var file = folder.resolve("r.0.0.mca").toFile();
        java.nio.file.Files.write(file.toPath(), new byte[8192]);
        org.kylebeep.legacyconnector.core.SavedChunksTest.save(file, null, 9, 0, 2, 100, "minecraft:features", 9);
        org.kylebeep.legacyconnector.core.SavedChunksTest.save(file, null, 9, 1, 3, 100, "minecraft:noise", 9);
        org.kylebeep.legacyconnector.core.SavedChunksTest.save(file, null, 5, 5, 4, 100, "minecraft:features", 5);
        assertEquals("0,0 0,1 1,0 1,1 9,0", made(-9, 9));
    }

    private static final class Marked extends ProtoChunk implements ChunkMarks {
        private boolean decorated, populated, populating;

        Marked(int x, int z) {
            super(new ChunkPos(x, z), net.minecraft.world.level.chunk.UpgradeData.EMPTY, sections(), new net.minecraft.world.ticks.ProtoChunkTicks<>(),
                    new net.minecraft.world.ticks.ProtoChunkTicks<>(), net.minecraft.world.level.LevelHeightAccessor.create(0, 256), null, null);
            setPersistedStatus(ChunkStatus.FEATURES);
        }

        private static net.minecraft.world.level.chunk.LevelChunkSection[] sections() {
            var out = new net.minecraft.world.level.chunk.LevelChunkSection[16];
            for (int i = 0; i < out.length; i++) {
                out[i] = new net.minecraft.world.level.chunk.LevelChunkSection(new net.minecraft.world.level.chunk.PalettedContainer<>(
                        net.minecraft.world.level.block.Block.BLOCK_STATE_REGISTRY, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),
                        net.minecraft.world.level.chunk.PalettedContainer.Strategy.SECTION_STATES), null);
            }
            return out;
        }

        @Override public boolean legacyconnector$decorated() { return decorated; }
        @Override public void legacyconnector$setDecorated() { decorated = true; }
        @Override public boolean legacyconnector$populated() { return populated; }
        @Override public void legacyconnector$setPopulated() { populated = true; }
        @Override public boolean legacyconnector$populating() { return populating; }
        @Override public void legacyconnector$setPopulating(boolean now) { populating = now; }
    }

    /** Gives the register's only data type to the game's registry, as the loader does. */
    @SuppressWarnings("unchecked")
    private static void registered(DeferredHolder<AttachmentType<?>, ?> holder, AttachmentType<?> type) throws Exception {
        var all = (MappedRegistry<AttachmentType<?>>) NeoForgeRegistries.ATTACHMENT_TYPES;
        all.unfreeze();
        if (!all.containsKey(holder.getId())) Registry.register(all, holder.getId(), type);
        var value = DeferredHolder.class.getDeclaredField("holder");
        value.setAccessible(true);
        value.set(holder, net.minecraft.core.Holder.direct(all.get(holder.getId())));
    }

    @SuppressWarnings("unchecked")
    private static AttachmentType<?> made(DeferredRegister<AttachmentType<?>> register, DeferredHolder<AttachmentType<?>, ?> holder) throws Exception {
        var entries = DeferredRegister.class.getDeclaredField("entries");
        entries.setAccessible(true);
        return ((Map<Object, java.util.function.Supplier<AttachmentType<?>>>) entries.get(register)).get(holder).get();
    }

    /** A chunk whose generators wait for its neighbours has its features, but nothing of the mods'; while they run their notes may be missing yet. */
    @Test
    void aChunkWhoseGeneratorsWaitOrRunDoesNotStand() throws Exception {
        withWaiting((type, generators) -> {
            var chunks = marked();
            var own = chunks.get(new ChunkPos(0, 0));
            var heard = new java.util.ArrayList<Boolean>();
            generators.put(ASKS, new LegacyGenerators.Generator(new Object(), "legacytest", (level, x, z) -> heard.add(LatePopulation.over(region.getLevel(), own))));
            assertTrue(LatePopulation.over(region.getLevel(), own), "nothing waits");
            LatePopulation.step(new Object(), region, own, () -> {
                assertTrue(LatePopulation.postpone(region, own.getPos().getWorldPosition(), ASKS));
                own.setData(type, new LatePopulation.Waiting());
                assertFalse(LatePopulation.over(region.getLevel(), own), "it waits");
            });
            assertEquals(List.of(false), heard, "while they run");
            assertTrue(LatePopulation.over(region.getLevel(), own), "they are done");
            chunks.get(new ChunkPos(-2, 2)).setData(type, new LatePopulation.Waiting());
            chunks.get(new ChunkPos(-2, 1)).populating = true;
            World world = WorldBridge1122.wrap(region);
            assertTrue(world.isChunkGeneratedAt(-2, 0));
            assertFalse(world.isChunkGeneratedAt(-2, 1), "they run there");
            assertFalse(world.isChunkGeneratedAt(-2, 2), "they wait there");
            chunks.get(new ChunkPos(-2, 2)).setPersistedStatus(ChunkStatus.FULL);
            assertFalse(world.isChunkGeneratedAt(-2, 2), "and never ran, in a world from before they were caught up");
        });
    }

    private static final net.minecraft.resources.ResourceLocation ASKS = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacytest", "asks");

    private Map<ChunkPos, Marked> marked() throws Exception {
        var chunks = new HashMap<ChunkPos, Marked>();
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            var chunk = new Marked(x, z);
            chunks.put(chunk.getPos(), chunk);
            region.with(chunk);
        }
        held();
        return chunks;
    }

    private static LatePopulation.Waiting waiting() {
        var out = new LatePopulation.Waiting();
        out.features.add(ASKS);
        return out;
    }

    /** The chunk as the game writes it when it lets go of it, read again. */
    private Marked restarted(ChunkAccess chunk) {
        var tag = chunk.writeAttachmentsToNBT(net.minecraft.core.RegistryAccess.EMPTY);
        var out = new Marked(chunk.getPos().x, chunk.getPos().z);
        if (tag != null) out.readAttachmentsFromNBT(net.minecraft.core.RegistryAccess.EMPTY, tag);
        return out;
    }

    /** The server stops while a chunk waits for a neighbour: it waits on, counts as not made, and the neighbour's features run its generators. */
    @Test
    void aRestartInBetweenLosesNothing() throws Exception {
        withWaiting((type, generators) -> {
            var chunks = marked();
            var last = chunks.get(new ChunkPos(-1, 1));
            last.setPersistedStatus(ChunkStatus.CARVERS);
            var chunk = chunks.get(new ChunkPos(-2, 0));
            chunk.setData(type, waiting());
            var back = restarted(chunk);
            region.with(back);
            held();
            World world = WorldBridge1122.wrap(region);
            assertTrue(back.hasData(type));
            assertFalse(world.isChunkGeneratedAt(-2, 0), "it has no notes yet");
            var turns = LatePopulation.finished(region, last, null);
            assertEquals(1, turns.size());
            org.junit.jupiter.api.Assertions.assertSame(back, turns.get(0).chunk());
            assertEquals(List.of(ASKS), turns.get(0).waiting().features);
            assertFalse(world.isChunkGeneratedAt(-2, 0), "they are about to run");
            back.populating = false;
            assertTrue(world.isChunkGeneratedAt(-2, 0));
            assertEquals(List.of(), LatePopulation.finished(region, last, null), "once");
        });
    }

    /** The game crashes after the neighbours were written with their features, and before the chunk was: nobody takes its turn but the chunk itself. */
    @Test
    void whatACrashLeftRunsBeforeTheLight() throws Exception {
        withWaiting((type, generators) -> {
            var chunks = marked();
            var chunk = chunks.get(new ChunkPos(-2, 0));
            chunk.setData(type, waiting());
            var back = restarted(chunk);
            region.with(back);
            held();
            var ran = new java.util.ArrayList<String>();
            generators.put(ASKS, new LegacyGenerators.Generator(new Object(), "legacytest",
                    (level, x, z) -> ran.add(x + "," + z + (LatePopulation.over(region.getLevel(), back) ? " done" : " running"))));
            World world = WorldBridge1122.wrap(region);
            assertFalse(world.isChunkGeneratedAt(-2, 0));
            back.setPersistedStatus(ChunkStatus.INITIALIZE_LIGHT);
            LatePopulation.leftOver(new Object(), region.getLevel(), back, stood -> region);
            assertEquals(List.of("-2,0 running"), ran);
            assertTrue(world.isChunkGeneratedAt(-2, 0));
            LatePopulation.leftOver(new Object(), region.getLevel(), back, stood -> region);
            assertEquals(1, ran.size(), "once");
            // one that is finished comes through the step each time it is loaded, over neighbours that may not be there
            back.setData(type, waiting());
            back.setPersistedStatus(ChunkStatus.FULL);
            LatePopulation.leftOver(new Object(), region.getLevel(), back, stood -> region);
            assertEquals(1, ran.size());
        });
    }

    /** The game's step that gives a chunk its light is where that happens. */
    @Test
    void theLightStepAsks() throws Exception {
        var at = java.util.Arrays.stream(Class.forName("org.kylebeep.legacyconnector.mixin.ChunkStatusTasksLeftPopulationMixin").getDeclaredMethods())
                .filter(m -> !m.isSynthetic()).toList();
        assertEquals(1, at.size());
        var kinds = at.get(0).getParameterTypes();
        var step = java.util.Arrays.stream(net.minecraft.world.level.chunk.status.ChunkStatusTasks.class.getDeclaredMethods())
                .filter(m -> m.getName().equals("light")).toList();
        assertEquals(1, step.size());
        assertEquals(List.of(step.get(0).getParameterTypes()), List.of(kinds).subList(0, kinds.length - 1));
        try (var in = MadeEarlier1122Test.class.getResourceAsStream("/legacyconnector.mixins.json")) {
            assertTrue(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).contains("\"ChunkStatusTasksLeftPopulationMixin\""));
        }
    }

    private interface Scene {
        void run(AttachmentType<LatePopulation.Waiting> type, Map<net.minecraft.resources.ResourceLocation, LegacyGenerators.Generator> generators) throws Exception;
    }

    /** Runs a scene with what waits registered, as in the game. */
    @SuppressWarnings("unchecked")
    private static void withWaiting(Scene scene) throws Exception {
        var register = DeferredRegister.<AttachmentType<?>>create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, "legacyconnector");
        var type = LatePopulation.class.getDeclaredField("type");
        type.setAccessible(true);
        Object before = type.get(null);
        var byId = LegacyGenerators.class.getDeclaredField("BY_ID");
        byId.setAccessible(true);
        var generators = (Map<net.minecraft.resources.ResourceLocation, LegacyGenerators.Generator>) byId.get(null);
        try {
            LatePopulation.register(register);
            var holder = (DeferredHolder<AttachmentType<?>, ?>) type.get(null);
            registered(holder, made(register, holder));
            scene.run((AttachmentType<LatePopulation.Waiting>) holder.get(), generators);
        } finally {
            generators.remove(ASKS);
            type.set(null, before);
        }
    }

    public static final class Height implements ICapabilitySerializable<NBTTagCompound> {
        int value;

        @Override public boolean hasCapability(Capability<?> capability, EnumFacing facing) { return true; }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
            return (T) this;
        }

        @Override
        public NBTTagCompound serializeNBT() {
            var tag = new NBTTagCompound();
            tag.setInteger("H", value);
            return tag;
        }

        @Override public void deserializeNBT(NBTTagCompound tag) { value = tag.getInteger("H"); }
    }

    public static final class Attacher {
        @SubscribeEvent
        public void attach(AttachCapabilitiesEvent<Chunk> event) {
            event.addCapability(new ResourceLocation("legacytest", "height"), new Height());
        }
    }

    private Height note(int x, int z) {
        Object found = WorldBridge1122.wrap(region).getChunk(x, z).getCapability(null, null);
        return (Height) found;
    }

    /** What a generator noted with a chunk the game never finished is there again after a restart, where the answer sends it. */
    @Test
    @SuppressWarnings("unchecked")
    void theNoteOfAnUnfinishedChunkIsRead() throws Exception {
        var types = ChunkCapabilities1122.class.getDeclaredField("TYPES");
        types.setAccessible(true);
        var data = ChunkCapabilities1122.class.getDeclaredField("DATA");
        data.setAccessible(true);
        var holder = (DeferredHolder<AttachmentType<?>, ?>) data.get(null);
        registered(holder, made((DeferredRegister<AttachmentType<?>>) types.get(null), holder));
        var attacher = new Attacher();
        MinecraftForge.EVENT_BUS.register(attacher);
        try {
            held();
            var before = at(-3, 2, ChunkStatus.FEATURES);
            note(-3, 2).value = 71;
            var saved = before.writeAttachmentsToNBT(net.minecraft.core.RegistryAccess.EMPTY);
            region = GenRegionForTests.readable().in(level);
            held();
            at(-3, 2, ChunkStatus.FEATURES).readAttachmentsFromNBT(net.minecraft.core.RegistryAccess.EMPTY, saved);
            assertEquals("-3,2 0,0 0,1 1,0 1,1", made(-9, 9));
            assertEquals(71, note(-3, 2).value);
            assertEquals(0, note(-3, 3).value);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(attacher);
        }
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
