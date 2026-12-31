package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import net.minecraft.world.level.biome.Biomes;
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
