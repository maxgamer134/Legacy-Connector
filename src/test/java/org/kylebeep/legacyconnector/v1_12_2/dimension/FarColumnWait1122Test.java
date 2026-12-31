package org.kylebeep.legacyconnector.v1_12_2.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.ChunkPrimer;
import legacyconnector.v1_12_2.net.minecraft.world.gen.IChunkGenerator;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.kylebeep.legacyconnector.GameForTests;

/** What a populator reads of a chunk that is not there yet is the land that chunk will have, however long the mod's generator is busy with another. */
@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class FarColumnWait1122Test {
    private static final LevelHeightAccessor HEIGHT = LevelHeightAccessor.create(0, 256);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static LegacyChunkGenerator1122 generator(java.util.function.IntConsumer beforeChunk) throws ReflectiveOperationException {
        var mods = (IChunkGenerator) Proxy.newProxyInstance(FarColumnWait1122Test.class.getClassLoader(), new Class<?>[] {IChunkGenerator.class}, (p, m, a) -> {
            if (!m.getName().equals("generateChunk")) return m.getName().equals("hashCode") ? (Object) 1 : null;
            beforeChunk.accept((Integer) a[0]);
            var land = new ChunkPrimer();
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) land.setBlockState(x, 10, z, Blocks.STONE.getDefaultState());
            return new Chunk(null, land, (Integer) a[0], (Integer) a[1]);
        });
        var generator = new LegacyChunkGenerator1122(77, null);
        var legacy = LegacyChunkGenerator1122.class.getDeclaredField("legacy");
        legacy.setAccessible(true);
        legacy.set(generator, mods);
        return generator;
    }

    private static net.minecraft.world.level.block.Block at10(NoiseColumn column) {
        return column.getBlock(10).getBlock();
    }

    @Test
    void aBusyGeneratorIsWaitedFor() throws Exception {
        var busy = new CountDownLatch(1);
        var generator = generator(cx -> {
            if (cx != 5) return;
            busy.countDown();
            try {
                Thread.sleep(6_500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        var other = CompletableFuture.supplyAsync(() -> generator.getBaseColumn(5 << 4, 0, HEIGHT, null), task -> new Thread(task).start());
        assertTrue(busy.await(5, TimeUnit.SECONDS));
        assertSame(net.minecraft.world.level.block.Blocks.STONE, at10(generator.getBaseColumn(0, 0, HEIGHT, null)), "the clock chose the land");
        assertSame(net.minecraft.world.level.block.Blocks.STONE, at10(other.get(20, TimeUnit.SECONDS)));
    }

    /** A generator that asks for the land around the chunk it is making is not answered for good. */
    @Test
    void anAnswerFromTheMiddleOfAChunkIsMarked() throws Exception {
        var asked = new NoiseColumn[1];
        var self = new LegacyChunkGenerator1122[1];
        self[0] = generator(cx -> {
            if (cx == 0) asked[0] = self[0].getBaseColumn(32, 0, HEIGHT, null);
        });
        assertSame(net.minecraft.world.level.block.Blocks.STONE, at10(self[0].getBaseColumn(0, 0, HEIGHT, null)));
        assertSame(org.kylebeep.legacyconnector.v1_7_10.bridge.GenerationFarReads.UNKNOWN, asked[0]);
        assertEquals(net.minecraft.world.level.block.Blocks.AIR, at10(asked[0]));
        assertSame(net.minecraft.world.level.block.Blocks.STONE, at10(self[0].getBaseColumn(32, 0, HEIGHT, null)));
    }

    /** The mod's generator is the server's side, on whatever worker, and known as a thread that generates. */
    @Test
    void theTerrainIsTheServersWork() throws Exception {
        var marked = new boolean[1];
        var generator = generator(cx -> marked[0] = org.kylebeep.legacyconnector.core.ServerWork.serverSide());
        var chunk = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.world.level.chunk.ProtoChunk.class);
        org.kylebeep.legacyconnector.Allocated.set(chunk, net.minecraft.world.level.chunk.ChunkAccess.class, "chunkPos", new net.minecraft.world.level.ChunkPos(3, 4));
        generator.fillFromNoise(null, null, null, chunk).handle((done, failure) -> 0).get(); // the chunk has no sections to write to
        assertTrue(marked[0]);
    }
}
