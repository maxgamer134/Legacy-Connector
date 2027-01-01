package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.OptionalLong;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicReferenceArray;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.StaticCache2D;
import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkPyramid;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.ticks.ProtoChunkTicks;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The reads a generator run shares ({@link GenerationReads}) answer exactly what the ordinary reads of the same world answer. */
class GenerationReadsTest {
    /** The chunk being decorated: west of 0, so chunk borders at negative positions are covered. */
    private static final int CX = -1, CZ = 2;

    private static sun.misc.Unsafe unsafe;

    private WorldGenRegion region;
    private World world;
    private StaticCache2D<GenerationChunkHolder> holders;

    @BeforeAll
    static void bootstrap() throws Exception {
        PopulationEvents1710Test.bootstrap();
        Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        unsafe = (sun.misc.Unsafe) f.get(null);
    }

    private static void set(Class<?> owner, Object target, String name, Object value) throws ReflectiveOperationException {
        unsafe.putObject(target, unsafe.objectFieldOffset(owner.getDeclaredField(name)), value);
    }

    /** Layers of rock, ore, deep rock, bedrock and air, different in every chunk. */
    private static ProtoChunk terrain(int cx, int cz) {
        var sections = new LevelChunkSection[24];
        for (int i = 0; i < sections.length; i++) {
            BlockState fill = i < 4 ? Blocks.DEEPSLATE.defaultBlockState() : i < 8 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState();
            sections[i] = new LevelChunkSection(new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, fill, PalettedContainer.Strategy.SECTION_STATES), null);
        }
        var chunk = new ProtoChunk(new ChunkPos(cx, cz), UpgradeData.EMPTY, sections, new ProtoChunkTicks<>(), new ProtoChunkTicks<>(),
                LevelHeightAccessor.create(-64, 384), null, null);
        BlockState[] some = {Blocks.GOLD_ORE.defaultBlockState(), Blocks.TUFF.defaultBlockState(), Blocks.WATER.defaultBlockState(), Blocks.RED_WOOL.defaultBlockState(),
                Blocks.BEDROCK.defaultBlockState(), Blocks.AIR.defaultBlockState(), Blocks.GRANITE.defaultBlockState(), Blocks.OAK_STAIRS.defaultBlockState()};
        var random = new java.util.Random(cx * 31L + cz);
        for (int n = 0; n < 20000; n++) {
            sections[random.nextInt(24)].setBlockState(random.nextInt(16), random.nextInt(16), random.nextInt(16), some[random.nextInt(some.length)]);
        }
        return chunk;
    }

    @BeforeEach
    void makeRegion() throws Exception {
        var server = unsafe.allocateInstance(net.minecraft.server.dedicated.DedicatedServer.class);
        var level = (ServerLevel) unsafe.allocateInstance(ServerLevel.class);
        set(ServerLevel.class, level, "server", server);
        set(Level.class, level, "dimensionTypeRegistration", Holder.direct(new DimensionType(OptionalLong.empty(), true, false, false, true, 1.0, true, false, -64, 384, 384,
                net.minecraft.tags.BlockTags.INFINIBURN_OVERWORLD, net.minecraft.world.level.dimension.BuiltinDimensionTypes.OVERWORLD_EFFECTS, 0.0F,
                new DimensionType.MonsterSettings(false, true, ConstantInt.of(0), 0))));
        holders = StaticCache2D.create(CX, CZ, 1, (x, z) -> {
            var holder = new GenerationChunkHolder(new ChunkPos(x, z)) {
                @Override
                public int getTicketLevel() {
                    return 0;
                }

                @Override
                public int getQueueLevel() {
                    return 0;
                }
            };
            ready(holder, terrain(x, z));
            return holder;
        });
        region = (WorldGenRegion) unsafe.allocateInstance(AskedRegion.class);
        set(WorldGenRegion.class, region, "level", level);
        set(WorldGenRegion.class, region, "dimensionType", level.dimensionType());
        set(WorldGenRegion.class, region, "cache", holders);
        set(WorldGenRegion.class, region, "generatingStep", ChunkPyramid.GENERATION_PYRAMID.getStepTo(ChunkStatus.FEATURES));
        set(WorldGenRegion.class, region, "center", chunk(CX, CZ));
        world = World.mcc$wrap(region);
    }

    /** Counts the requests the game answers with a crash report. */
    private static final class AskedRegion extends WorldGenRegion {
        int thrown;

        @Override
        public net.minecraft.world.level.lighting.LevelLightEngine getLightEngine() {
            // no block light and no sky light: every place is dark, as before the lighting step
            return new net.minecraft.world.level.lighting.LevelLightEngine(new net.minecraft.world.level.chunk.LightChunkGetter() {
                @Override
                public net.minecraft.world.level.chunk.LightChunk getChunkForLighting(int x, int z) {
                    return null;
                }

                @Override
                public net.minecraft.world.level.BlockGetter getLevel() {
                    return net.minecraft.world.level.EmptyBlockGetter.INSTANCE;
                }
            }, false, false);
        }

        private AskedRegion() {
            super(null, null, null, null);
        }

        @Override
        public ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean require) {
            try {
                return super.getChunk(x, z, status, require);
            } catch (RuntimeException e) {
                thrown++;
                throw e;
            }
        }
    }

    /** Mushrooms want less than 13 and flowers 8: the modern game has not lit a new chunk yet and answers daylight in its caves too. */
    @Test
    void aNewChunkHasTheSkyLightOfItsColumns() {
        int x = CX * 16 + 3, z = CZ * 16 + 3;
        var chunk = chunk(CX, CZ);
        for (int y = 90; y < 320; y++) {
            var block = y == 99 || y == 98 ? Blocks.OAK_LEAVES : y == 94 ? Blocks.WATER : y == 93 ? Blocks.STONE : Blocks.AIR;
            chunk.getSection(chunk.getSectionIndex(y)).setBlockState(3, y & 15, 3, block.defaultBlockState());
        }
        var newer = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(region);
        int[] light = {0, 0, 7, 10, 11, 12, 13, 14, 15, 15}; // from 92, a cave under the stone, up to 101, the open
        for (int i = 0; i < light.length; i++) {
            int y = 92 + i;
            assertEquals(light[i], world.getFullBlockLightValue(x, y, z), "1.7.10 at " + y);
            assertEquals(light[i], world.getBlockLightValue(x, y, z), "1.7.10 at " + y);
            assertEquals(light[i], world.getSavedLightValue(legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock.Sky, x, y, z), "1.7.10 at " + y);
            var at = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(x, y, z);
            assertEquals(light[i], newer.getLight(at), "1.12.2 at " + y);
            assertEquals(light[i], newer.getLightFor(legacyconnector.v1_12_2.net.minecraft.world.EnumSkyBlock.SKY, at), "1.12.2 at " + y);
            assertEquals(0, newer.getLightFor(legacyconnector.v1_12_2.net.minecraft.world.EnumSkyBlock.BLOCK, at));
        }
    }

    /** A generator that compares its chunk with one at a fixed place (Fossils) asked for it in every chunk, and each time the game built a crash report. */
    @Test
    void aChunkOutOfReachIsAnsweredWithoutACrashReport() {
        for (int[] far : new int[][] {{CX + 40, CZ}, {-5, -5}, {CX, CZ + 2}, {CX - 9, CZ}}) {
            assertNull(world.mcc$chunkOrNull(far[0], far[1]));
            assertTrue(world.getChunkFromChunkCoords(far[0], far[1]) instanceof legacyconnector.v1_7_10.net.minecraft.world.chunk.EmptyChunk);
            assertEquals(0, world.getChunkHeightMapMinimum(far[0] << 4, far[1] << 4));
        }
        assertNotNull(world.mcc$chunkOrNull(CX + 1, CZ - 1));
        // equal: the object is kept with the game's chunk, by a mixin that is not applied here (OneChunkObjectTest)
        assertEquals(world.getChunkFromChunkCoords(CX, CZ), world.getChunkFromBlockCoords(CX * 16 + 5, CZ * 16 + 9));
        assertEquals(0, ((AskedRegion) region).thrown);
    }

    @AfterEach
    void otherRegion() throws Exception {
        World.mcc$wrap((WorldGenRegion) unsafe.allocateInstance(WorldGenRegion.class)); // the thread keeps its last region
    }

    @SuppressWarnings("unchecked")
    private static void ready(GenerationChunkHolder holder, ChunkAccess chunk) {
        try {
            Field f = GenerationChunkHolder.class.getDeclaredField("futures");
            f.setAccessible(true);
            var futures = (AtomicReferenceArray<CompletableFuture<ChunkResult<ChunkAccess>>>) f.get(holder);
            for (int i = 0; i < futures.length(); i++) futures.set(i, chunk == null ? null : CompletableFuture.completedFuture(ChunkResult.of(chunk)));
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private ChunkAccess chunk(int cx, int cz) {
        return holders.get(cx, cz).getChunkIfPresentUnchecked(ChunkStatus.EMPTY);
    }

    /** Every read in and around the region, below, above and at the borders of the world, as one list of answers. */
    private java.util.List<Object> answers() {
        var out = new java.util.ArrayList<Object>();
        for (int x = (CX - 1) * 16 - 1; x <= (CX + 2) * 16; x += 3) {
            for (int z = (CZ - 1) * 16 - 1; z <= (CZ + 2) * 16; z += 5) {
                if (x >> 4 < CX - 1 || x >> 4 > CX + 1 || z >> 4 < CZ - 1 || z >> 4 > CZ + 1) continue; // far reads ask the level's chunk source
                for (int y = -70; y < 400; y++) {
                    out.add(world.getBlock(x, y, z));
                    out.add(world.getBlockMetadata(x, y, z));
                    out.add(world.isAirBlock(x, y, z));
                }
            }
        }
        for (int y = -2; y < 3; y++) out.add(world.getBlock(0, y, 0));
        return out;
    }

    private void sameAnswers() {
        var ordinary = answers();
        var reads = world.mcc$beginReads();
        assertNotNull(reads);
        try {
            assertEquals(ordinary, answers());
        } finally {
            world.mcc$endReads(reads);
        }
        assertEquals(ordinary, answers());
    }

    @Test
    void theNormalPassReadsTheSame() {
        sameAnswers();
    }

    @Test
    void everyShiftedPassReadsTheSame() {
        for (int shift = -64; shift < 0; shift += 16) {
            World.mcc$enterShiftedPass(shift);
            try {
                sameAnswers();
            } finally {
                World.mcc$leaveDeepPass();
            }
        }
    }

    @Test
    void theSplitPassReadsTheSame() {
        World.mcc$enterDeepPass(-64);
        try {
            sameAnswers();
        } finally {
            World.mcc$leaveDeepPass();
        }
    }

    @Test
    void theNormalPassOfASplitGeneratorReadsTheSame() {
        World.mcc$setOreSplit(true);
        try {
            sameAnswers();
        } finally {
            World.mcc$setOreSplit(false);
        }
    }

    /** A write goes into the chunk; the next read has it, in the same chunk and across the border, also where a read came before. */
    @Test
    void aWriteIsReadBack() {
        var reads = world.mcc$beginReads();
        try {
            for (int x : new int[] {CX * 16 - 1, CX * 16, CX * 16 + 15, CX * 16 + 16}) {
                for (int y : new int[] {15, 16, 200}) {
                    var before = world.getBlock(x, y, CZ * 16);
                    var other = before == legacyconnector.v1_7_10.net.minecraft.init.Blocks.gold_block ? Blocks.STONE : Blocks.GOLD_BLOCK;
                    chunk(x >> 4, CZ).setBlockState(new BlockPos(x, y, CZ * 16), other.defaultBlockState(), false);
                    assertSame(BlockBridge.legacyBlock(other.defaultBlockState()), world.getBlock(x, y, CZ * 16));
                }
            }
        } finally {
            world.mcc$endReads(reads);
        }
    }

    /** A chunk the region cannot serve is air until it can. */
    @Test
    void aMissingNeighbourIsLeftToTheOrdinaryRead() {
        var holder = holders.get(CX + 1, CZ);
        var chunk = chunk(CX + 1, CZ);
        ready(holder, null);
        var reads = world.mcc$beginReads();
        try {
            assertNull(reads.state(CX * 16 + 16, 10, CZ * 16));
            assertSame(legacyconnector.v1_7_10.net.minecraft.init.Blocks.air, world.getBlock(CX * 16 + 16, 10, CZ * 16));
            ready(holder, chunk);
            assertSame(chunk.getBlockState(new BlockPos(CX * 16 + 16, 10, CZ * 16)), reads.state(CX * 16 + 16, 10, CZ * 16));
        } finally {
            world.mcc$endReads(reads);
        }
    }

    /** A run inside a run: the inner one has its own heights, and the outer one no longer trusts the ones it began with. */
    @Test
    void aDeepPassInsideARun() {
        var ordinary = answers();
        var outer = world.mcc$beginReads();
        try {
            assertNotNull(outer.state(CX * 16, 10, CZ * 16));
            World.mcc$enterShiftedPass(-64);
            try {
                assertNull(outer.state(CX * 16, 10, CZ * 16));
                var inner = world.mcc$beginReads();
                try {
                    assertSame(chunk(CX, CZ).getBlockState(new BlockPos(CX * 16, -54, CZ * 16)), inner.state(CX * 16, 10, CZ * 16));
                } finally {
                    world.mcc$endReads(inner);
                }
            } finally {
                World.mcc$leaveDeepPass();
            }
            assertNull(outer.state(CX * 16, 10, CZ * 16));
            assertEquals(ordinary, answers());
        } finally {
            world.mcc$endReads(outer);
        }
    }

    @Test
    void aRunInsideARunOfTheSamePass() {
        var outer = world.mcc$beginReads();
        var inner = world.mcc$beginReads();
        assertSame(outer, inner.outer());
        world.mcc$endReads(inner);
        assertNotNull(outer.state(CX * 16, 10, CZ * 16));
        var next = world.mcc$beginReads();
        assertSame(outer, next.outer());
        world.mcc$endReads(next);
        world.mcc$endReads(outer);
        var after = world.mcc$beginReads();
        assertNull(after.outer());
        world.mcc$endReads(after);
    }

    /** Another thread that has the same world object reads as before. */
    @Test
    void otherThreadsDoNotUseTheRun() throws Exception {
        var reads = world.mcc$beginReads();
        var mine = new AtomicReference<Boolean>();
        var block = new AtomicReference<Object>();
        var thread = new Thread(() -> {
            mine.set(reads.mine());
            block.set(world.getBlock(CX * 16, 10, CZ * 16));
        });
        thread.start();
        thread.join();
        assertFalse(mine.get());
        assertTrue(reads.mine());
        assertSame(world.getBlock(CX * 16, 10, CZ * 16), block.get());
        world.mcc$endReads(reads);
    }

    /** What a run held goes with it: a world a mod keeps must not keep the region or its chunks. */
    @Test
    void nothingIsHeldAfterTheRun() throws Exception {
        world.mcc$reading(() -> world.getBlock(CX * 16, 10, CZ * 16));
        var ref = new WeakReference<Object>(chunk(CX, CZ));
        var regionRef = new WeakReference<Object>(region);
        region = null;
        holders = null;
        otherRegion();
        for (int i = 0; i < 50 && (ref.get() != null || regionRef.get() != null); i++) {
            System.gc();
            Thread.sleep(20);
        }
        assertNull(regionRef.get());
        assertNull(ref.get());
        assertNotNull(world);
    }

    private static final class Waits implements GenerationReads.Source {
        final ChunkAccess chunk = terrain(0, 0);
        boolean waiting;
        int asked;

        @Override
        public ChunkAccess chunk(int cx, int cz) {
            return chunk;
        }

        @Override
        public boolean waiting(int cx, int cz) {
            asked++;
            return waiting;
        }

        @Override
        public boolean deepslateHost(BlockState state) {
            return false;
        }
    }

    /** Blocks that wait for a chunk are the ordinary read's business, also when they start to wait during the run; a deep pass does not see them. */
    @Test
    void waitingBlocks() {
        var source = new Waits();
        int[] version = {5};
        var reads = new GenerationReads(null, null, source, () -> version[0], 0, 0, -64, 320, false, 0);
        assertNotNull(reads.state(1, 1, 1));
        assertNotNull(reads.state(1, 2, 1));
        assertEquals(1, source.asked);
        source.waiting = true;
        version[0]++;
        assertNull(reads.state(1, 1, 1));
        assertNull(reads.state(1, 1, 1));
        source.waiting = false; // placed or overwritten meanwhile
        assertNotNull(reads.state(1, 1, 1));
        source.waiting = true;
        assertNotNull(new GenerationReads(null, null, source, () -> version[0], 0, 0, -64, 320, true, -64).state(1, 1, 1));
    }

    @Test
    void biomesAreKeptPerCellAndNotForTheCentre() {
        var reads = new GenerationReads(null, null, new Waits(), () -> 0, -1, 2, -64, 320, false, 0);
        assertTrue(reads.center(-1, 32));
        assertTrue(reads.center(-16, 47));
        assertFalse(reads.center(0, 32));
        assertFalse(reads.center(-1, 31));
        assertNull(reads.biome(0, 0));
        reads.rememberBiome(0, 0, "a");
        reads.rememberBiome(-1, 0, "b");
        assertEquals("a", reads.biome(0, 0));
        assertEquals("b", reads.biome(-1, 0));
        assertNull(reads.biome(16, 0)); // the same slot
        reads.rememberBiome(16, 0, "c");
        assertEquals("c", reads.biome(16, 0));
        assertNull(reads.biome(0, 0));
    }

    /** A neighbour that has not come far enough, and a place past the region: no sky and no light, and no crash report on the way. */
    @Test
    void aChunkThatIsNotThereHasNoSkyAndNoLight() {
        ready(holders.get(CX + 1, CZ), null);
        for (int cx : new int[] {CX + 1, CX + 9}) {
            assertFalse(world.canBlockSeeTheSky(cx * 16 + 3, 300, CZ * 16 + 3));
            assertEquals(0, world.getFullBlockLightValue(cx * 16 + 3, 300, CZ * 16 + 3));
        }
    }
}
