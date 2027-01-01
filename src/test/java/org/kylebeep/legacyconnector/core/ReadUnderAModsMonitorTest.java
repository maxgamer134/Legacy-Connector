package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.ChunkInTheMaking;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * A mod's network looks at the blocks around a pipe inside a synchronized method, and the mod's village house enters the same method while its chunk is made.
 * The server thread has the monitor and waits for the chunk, whose worker stands at the monitor.
 */
class ReadUnderAModsMonitorTest {
    private final Object network = new Object();

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** {@code read} under the mod's monitor on the server thread, while a worker enters it in a legacy generator; what the read said. */
    private boolean reads(ChunkInTheMaking chunks, java.util.function.BooleanSupplier read) throws Exception {
        chunks.done(0, 0);
        chunks.work = () -> generates(() -> {
            synchronized (network) {
                network.notifyAll();
            }
        });
        var found = new boolean[2];
        chunks.onServerThread(() -> {
            synchronized (network) {
                found[0] = read.getAsBoolean();
            }
            while (chunks.getChunkNow(1, 0) == null) sleep(1);
            synchronized (network) {
                found[1] = read.getAsBoolean();
            }
        });
        assertTrue(chunks.waits > 0);
        assertTrue(found[1], "the monitor was free again, the chunk came, and the next read finds what is there");
        return found[0];
    }

    private static void furnace(ChunkInTheMaking chunks) {
        var at = new net.minecraft.core.BlockPos(16, 64, 5);
        chunks.tiles.put(at, new net.minecraft.world.level.block.entity.FurnaceBlockEntity(at, net.minecraft.world.level.block.Blocks.FURNACE.defaultBlockState()));
    }

    private static void generates(Runnable body) {
        ServerWork.enter();
        try {
            body.run();
        } finally {
            ServerWork.exit();
        }
    }

    @Test
    void aTileEntityOf1710() throws Exception {
        var chunks = ChunkInTheMaking.of(Biomes.OCEAN);
        var world = new legacyconnector.v1_7_10.net.minecraft.world.WorldServer(chunks.level) {};
        chunks.level.legacyconnector$setSlot1710(world);
        furnace(chunks);
        assertFalse(reads(chunks, () -> world.getTileEntity(16, 64, 5) != null));
    }

    @Test
    void aTileEntityOf1122() throws Exception {
        var chunks = ChunkInTheMaking.of(Biomes.OCEAN);
        var world = new legacyconnector.v1_12_2.net.minecraft.world.World(chunks.level) {};
        furnace(chunks);
        assertFalse(reads(chunks, () -> world.getTileEntity(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(16, 64, 5)) != null));
    }

    @Test
    void theHeightOf1122() throws Exception {
        var chunks = ChunkInTheMaking.of(Biomes.OCEAN);
        var world = new legacyconnector.v1_12_2.net.minecraft.world.World(chunks.level) {};
        chunks.level.put(new net.minecraft.core.BlockPos(16, 99, 5), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        assertFalse(reads(chunks, () -> world.getHeight(16, 5) == 100), "not there, as an unloaded chunk");
    }

    /** A block read in a tile entity's own tick waits for the chunk beside it. */
    @Test
    void aBlockReadInATileEntitysTick() throws Exception {
        var chunks = ChunkInTheMaking.of(Biomes.OCEAN);
        var world = new legacyconnector.v1_7_10.net.minecraft.world.WorldServer(chunks.level) {};
        chunks.level.legacyconnector$setSlot1710(world);
        chunks.level.put(new net.minecraft.core.BlockPos(16, 64, 5), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        var at = new net.minecraft.core.BlockPos(15, 64, 5);
        var host = new net.minecraft.world.level.block.entity.FurnaceBlockEntity(at, net.minecraft.world.level.block.Blocks.FURNACE.defaultBlockState());
        host.setLevel(chunks.level);
        assertFalse(reads(chunks, () -> {
            var outer = org.kylebeep.legacyconnector.v1_7_10.bridge.TileTickReads.enter(host);
            try {
                return !world.isAirBlock(16, 64, 5);
            } finally {
                org.kylebeep.legacyconnector.v1_7_10.bridge.TileTickReads.leave(host, outer);
            }
        }));
    }

    @Test
    void theGroundOf1122() throws Exception {
        var chunks = ChunkInTheMaking.of(Biomes.OCEAN);
        var world = new legacyconnector.v1_12_2.net.minecraft.world.World(chunks.level) {};
        chunks.level.put(new net.minecraft.core.BlockPos(16, 99, 5), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        assertFalse(reads(chunks, () -> world.getTopSolidOrLiquidBlock(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(16, 64, 5)).getY() == 100));
    }

    /** A teleporter, a command or a player's packet loads what it reads. */
    @Test
    void theGroundAnActionOf1710Loads() throws Exception {
        var chunks = ChunkInTheMaking.of(Biomes.OCEAN);
        var world = new legacyconnector.v1_7_10.net.minecraft.world.WorldServer(chunks.level) {};
        chunks.level.legacyconnector$setSlot1710(world);
        chunks.level.put(new net.minecraft.core.BlockPos(16, 99, 5), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        var ground = new int[1];
        assertFalse(reads(chunks, () -> {
            legacyconnector.v1_7_10.net.minecraft.world.World.mcc$loadingReads(() -> ground[0] = world.getTopSolidOrLiquidBlock(16, 5));
            return ground[0] == 100;
        }));
    }

    @Test
    void aBlockAnActionOf1710Loads() throws Exception {
        var chunks = ChunkInTheMaking.of(Biomes.OCEAN);
        var world = new legacyconnector.v1_7_10.net.minecraft.world.WorldServer(chunks.level) {};
        chunks.level.legacyconnector$setSlot1710(world);
        chunks.level.put(new net.minecraft.core.BlockPos(16, 64, 5), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        var air = new boolean[1];
        assertFalse(reads(chunks, () -> {
            legacyconnector.v1_7_10.net.minecraft.world.World.mcc$loadingReads(() -> air[0] = world.isAirBlock(16, 64, 5));
            return !air[0];
        }));
    }

    /** The biome is never missing: the generator knows the one the chunk will have. */
    @Test
    void theBiomeOf1710() throws Exception {
        var chunks = ChunkInTheMaking.of(Biomes.OCEAN);
        var world = new legacyconnector.v1_7_10.net.minecraft.world.WorldServer(chunks.level) {};
        chunks.level.legacyconnector$setSlot1710(world);
        assertTrue(reads(chunks, () -> world.getBiomeGenForCoords(16, 5) == legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.ocean));
    }

    /** At the edge of a chunk that is ready the biome is now and then that of a cell in the next. */
    @Test
    void theBiomeOf1122() throws Exception {
        var chunks = ChunkInTheMaking.of(Biomes.OCEAN);
        var world = new legacyconnector.v1_12_2.net.minecraft.world.World(chunks.level) {};
        org.kylebeep.legacyconnector.Allocated.set(chunks.level, net.minecraft.world.level.Level.class, "biomeManager", new net.minecraft.world.level.biome.BiomeManager(chunks.level, 42L));
        var ocean = org.kylebeep.legacyconnector.v1_12_2.bridge.BiomeBridge1122.legacy(Biomes.OCEAN.location());
        assertTrue(reads(chunks, () -> {
            for (int z = 0; z < 16; z++) if (world.getBiome(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(15, 64, z)) != ocean) return false;
            return true;
        }));
    }

    /** One worker stands at the monitor, the one that makes the chunk behind it at the turn of another mod. */
    @Test
    void theWorkerMayStandBehindAnother() throws Exception {
        ReentrantLock turn = LegacyModLocks.of(String.class);
        var has = new CountDownLatch(1);
        assertFalse(waits(chunks -> {
            var first = new Thread(() -> generates(() -> LegacyModLocks.generation(turn, () -> {
                has.countDown();
                synchronized (network) {
                    network.notifyAll();
                }
            })));
            first.setDaemon(true);
            first.start();
            await(has);
            generates(() -> LegacyModLocks.generation(turn, () -> {}));
        }));
    }

    /** The worker at the monitor makes a chunk of another dimension. It is one of the workers this chunk needs too, and it does not get on while this read waits. */
    @Test
    void aWorkerOfAnotherDimensionCounts() throws Exception {
        var other = ChunkInTheMaking.of(Biomes.PLAINS);
        other.work = () -> generates(() -> {
            synchronized (network) {
                network.notifyAll();
            }
        });
        assertFalse(waits(chunks -> {
            var asks = new Thread(() -> other.getChunk(3, 3, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, true));
            asks.setDaemon(true);
            asks.start();
            generates(() -> sleep(3_000));
        }));
    }

    /** Nobody stands at the monitor: the chunk is waited for however long it takes. */
    @Test
    void aSlowChunkIsWaitedFor() throws Exception {
        assertTrue(waits(chunks -> generates(() -> sleep(600))));
    }

    /** A thread that generates nothing (the client's drawing, a mod's own) may stand there: the chunk comes without it. */
    @Test
    void somebodyElseAtTheMonitorEndsNothing() throws Exception {
        assertTrue(waits(chunks -> {
            var other = new Thread(() -> {
                synchronized (network) {
                    network.notifyAll();
                }
            });
            other.setDaemon(true);
            other.start();
            generates(() -> sleep(600));
        }));
    }

    /** The worker is blocked, but at a monitor the server thread does not have: it is let in some time, and the chunk arrives. */
    @Test
    void aWorkerAtAnothersMonitorIsWaitedFor() throws Exception {
        var others = new Object();
        var has = new CountDownLatch(1);
        var holder = new Thread(() -> {
            synchronized (others) {
                has.countDown();
                sleep(600);
            }
        });
        holder.setDaemon(true);
        assertTrue(waits(chunks -> {
            holder.start();
            await(has);
            generates(() -> {
                synchronized (others) {
                    others.notifyAll();
                }
            });
        }));
    }

    /** The turn of a mod is lent to the worker, so that one gets on and the chunk arrives. */
    @Test
    void aTurnIsLentAndTheChunkArrives() throws Exception {
        ReentrantLock turn = LegacyModLocks.of(java.sql.Connection.class);
        var there = new boolean[1];
        var chunks = ChunkInTheMaking.of(Biomes.OCEAN);
        chunks.work = () -> generates(() -> LegacyModLocks.generation(turn, () -> sleep(200)));
        chunks.onServerThread(() -> LegacyModLocks.generation(turn, () -> there[0] = LegacyChunkRead.ready(chunks.level, 16, 0)));
        assertTrue(there[0]);
    }

    /** The place at the edge of the chunk that is there, and the one beside it, in the chunk that is still being made. */
    private static final BlockPos EDGE = new BlockPos(15, 64, 5), BEYOND = EDGE.east();

    private static legacyconnector.v1_7_10.net.minecraft.world.World world1710(ChunkInTheMaking chunks) {
        var world = new legacyconnector.v1_7_10.net.minecraft.world.WorldServer(chunks.level) {};
        chunks.level.legacyconnector$setSlot1710(world);
        return world;
    }

    /** A lever on the far side of the block at the edge, switched on. */
    private static ChunkInTheMaking lever() throws Exception {
        var chunks = ChunkInTheMaking.of(Biomes.OCEAN).ofItsChunks();
        chunks.blocks.put(BEYOND, Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, AttachFace.WALL)
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST).setValue(BlockStateProperties.POWERED, true));
        return chunks;
    }

    @Test
    void thePowerOf1710() throws Exception {
        for (int way = 0; way < 4; way++) {
            var chunks = lever();
            var world = world1710(chunks);
            int asked = way;
            assertFalse(reads(chunks, () -> switch (asked) {
                case 0 -> world.isBlockIndirectlyGettingPowered(15, 64, 5);
                case 1 -> world.getStrongestIndirectPower(15, 64, 5) == 15;
                case 2 -> world.getIndirectPowerLevelTo(16, 64, 5, 5) == 15;
                default -> world.getBlockPowerInput(15, 64, 5) == 15;
            }), "way " + way);
        }
    }

    @Test
    void thePowerOf1122() throws Exception {
        for (int way = 0; way < 4; way++) {
            var chunks = lever();
            var world = new legacyconnector.v1_12_2.net.minecraft.world.World(chunks.level) {};
            var edge = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(15, 64, 5);
            int asked = way;
            assertFalse(reads(chunks, () -> switch (asked) {
                case 0 -> world.isBlockPowered(edge);
                case 1 -> world.isBlockIndirectlyGettingPowered(edge) == 15;
                case 2 -> world.getRedstonePower(edge.east(), legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.EAST) == 15;
                default -> world.getStrongPower(edge) == 15;
            }), "way " + way);
        }
    }

    /** A furnace, a dispenser or a chest turns away from a wall. */
    @Test
    void theWallAFrontTurnsAwayFrom() throws Exception {
        var chunks = ChunkInTheMaking.of(Biomes.OCEAN).ofItsChunks();
        assertFalse(reads(chunks, () -> LegacyFrontFacing.solidAt(chunks.level, BEYOND)));
    }

    /** The other three sides have nothing to hang on. */
    @Test
    void theWallATorchHangsOn() throws Exception {
        var chunks = ChunkInTheMaking.of(Biomes.OCEAN).ofItsChunks();
        for (var side : new BlockPos[] {EDGE.west(), EDGE.north(), EDGE.south()}) chunks.blocks.put(side, Blocks.AIR.defaultBlockState());
        var world = world1710(chunks);
        var attach = legacyconnector.v1_7_10.net.minecraft.world.World.class.getDeclaredMethod("mcc$attachTorch", BlockPos.class, BlockState.class);
        attach.setAccessible(true);
        assertFalse(reads(chunks, () -> {
            try {
                return ((BlockState) attach.invoke(world, EDGE, Blocks.TORCH.defaultBlockState())).is(Blocks.WALL_TORCH);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e.getCause() == null ? e : e.getCause());
            }
        }));
    }

    @Test
    void theOtherHalfOfAChest() throws Exception {
        var chunks = ChunkInTheMaking.of(Biomes.OCEAN).ofItsChunks();
        var left = Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH).setValue(BlockStateProperties.CHEST_TYPE, ChestType.LEFT);
        for (var half : new BlockPos[] {EDGE, BEYOND}) {
            var state = half == EDGE ? left : left.setValue(BlockStateProperties.CHEST_TYPE, ChestType.RIGHT);
            chunks.blocks.put(half, state);
            var chest = new net.minecraft.world.level.block.entity.ChestBlockEntity(half, state);
            chest.setLevel(chunks.level);
            chunks.tiles.put(half, chest);
        }
        var world = world1710(chunks);
        assertFalse(reads(chunks, () -> ((legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest) world.getTileEntity(15, 64, 5)).adjacentChestXPos != null));
    }

    private java.util.List<net.minecraft.tags.TagKey<net.minecraft.world.level.material.Fluid>> tagsOfWater;

    /** The game knows water by its tag, which comes with the data packs. */
    @org.junit.jupiter.api.BeforeEach
    void waterIsWater() throws Exception {
        tagsOfWater = net.minecraft.world.level.material.Fluids.WATER.builtInRegistryHolder().tags().toList();
        bind(java.util.List.of(net.minecraft.tags.FluidTags.WATER));
    }

    @org.junit.jupiter.api.AfterEach
    void asBefore() throws Exception {
        bind(tagsOfWater);
    }

    private static void bind(java.util.List<net.minecraft.tags.TagKey<net.minecraft.world.level.material.Fluid>> tags) throws Exception {
        var bind = net.minecraft.core.Holder.Reference.class.getDeclaredMethod("bindTags", java.util.Collection.class);
        bind.setAccessible(true);
        bind.invoke(net.minecraft.world.level.material.Fluids.WATER.builtInRegistryHolder(), tags);
    }

    /** Water freezes at its edge first: the land beside it is looked for on all four sides. */
    private static ChunkInTheMaking pond() throws Exception {
        var cold = net.minecraft.core.Holder.direct(new net.minecraft.world.level.biome.Biome.BiomeBuilder().hasPrecipitation(true).temperature(0F).downfall(.5F)
                .specialEffects(new net.minecraft.world.level.biome.BiomeSpecialEffects.Builder().fogColor(1).waterColor(1).waterFogColor(1).skyColor(1).build())
                .mobSpawnSettings(net.minecraft.world.level.biome.MobSpawnSettings.EMPTY).generationSettings(net.minecraft.world.level.biome.BiomeGenerationSettings.EMPTY).build());
        var chunks = ChunkInTheMaking.of(Biomes.OCEAN).ofItsChunks().dark(cold);
        for (var water : new BlockPos[] {EDGE, EDGE.west(), EDGE.north(), EDGE.south()}) chunks.blocks.put(water, Blocks.WATER.defaultBlockState());
        return chunks;
    }

    @Test
    void theLandBesideFreezingWaterOf1710() throws Exception {
        var chunks = pond();
        var world = world1710(chunks);
        assertFalse(reads(chunks, () -> world.canBlockFreezeBody(15, 64, 5, true)));
    }

    @Test
    void theLandBesideFreezingWaterOf1122() throws Exception {
        var chunks = pond();
        var world = new legacyconnector.v1_12_2.net.minecraft.world.World(chunks.level) {};
        assertFalse(reads(chunks, () -> world.canBlockFreezeBody(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(15, 64, 5), false)));
    }

    /** What a cactus stands beside cannot be seen yet: it gets the tick that looks again. */
    @Test
    void aCactusAtTheEdgeLooksLater() throws Exception {
        var chunks = ChunkInTheMaking.of(Biomes.OCEAN).ofItsChunks();
        chunks.level.withWorldData();
        chunks.blocks.put(EDGE, Blocks.CACTUS.defaultBlockState());
        chunks.blocks.put(EDGE.below(), Blocks.CACTUS.defaultBlockState()); // (sand is told by its tag, which no test has bound)
        for (var side : Direction.Plane.HORIZONTAL) chunks.blocks.put(EDGE.relative(side), Blocks.AIR.defaultBlockState());
        var looks = new java.util.ArrayList<BlockPos>();
        org.kylebeep.legacyconnector.Allocated.set(chunks.level, net.minecraft.server.level.ServerLevel.class, "blockTicks",
                new net.minecraft.world.ticks.LevelTicks<net.minecraft.world.level.block.Block>(p -> true, () -> net.minecraft.util.profiling.InactiveProfiler.INSTANCE) {
                    @Override
                    public void schedule(net.minecraft.world.ticks.ScheduledTick<net.minecraft.world.level.block.Block> tick) {
                        looks.add(tick.pos());
                    }
                });
        assertFalse(reads(chunks, () -> {
            looks.clear();
            NeighbourUpdates.checkLater(chunks.level, EDGE);
            return looks.isEmpty();
        }));
    }

    /** One question may wait for one chunk after the other. The first comes, and the worker of the second stands at the monitor. */
    @Test
    void theSecondChunkOfAQuestion() throws Exception {
        var chunks = ChunkInTheMaking.of(Biomes.OCEAN).ofItsChunks();
        var workers = new java.util.concurrent.atomic.AtomicInteger();
        chunks.work = () -> generates(workers.getAndIncrement() == 0 ? () -> {} : () -> {
            synchronized (network) {
                network.notifyAll();
            }
        });
        var said = new String[1];
        chunks.onServerThread(() -> {
            synchronized (network) {
                said[0] = LegacyChunkRead.asked(chunks.level, EDGE, () -> {
                    chunks.level.getBlockState(BEYOND);
                    chunks.level.getBlockState(new BlockPos(5, 64, 16));
                    return "both";
                }, "none");
            }
        });
        assertEquals("none", said[0]);
        assertEquals(2, chunks.waits);
    }

    private boolean waits(Consumer<ChunkInTheMaking> work) throws Exception {
        var chunks = ChunkInTheMaking.of(Biomes.OCEAN);
        chunks.work = () -> work.accept(chunks);
        var there = new boolean[1];
        chunks.onServerThread(() -> {
            synchronized (network) {
                there[0] = LegacyChunkRead.ready(chunks.level, 16, 0);
            }
        });
        return there[0];
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }
}
