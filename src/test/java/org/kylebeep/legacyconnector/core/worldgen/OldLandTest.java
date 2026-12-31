package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.apache.commons.lang3.mutable.MutableObject;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class OldLandTest {
    private static final LevelHeightAccessor HEIGHT = LevelHeightAccessor.create(-64, 384);

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** Stone up to 60 everywhere; the old code puts a cliff to 100 with a hole at 70 to 79 into column 3, 5 of each chunk. */
    static class Cliff implements OldLand.Maker {
        final AtomicInteger made = new AtomicInteger(), reads = new AtomicInteger();
        java.util.function.Consumer<ChunkAccess> also = c -> {};

        @Override
        public OldLand.Bare bare(int cx, int cz) {
            made.incrementAndGet();
            var chunk = new OldLand.Bare(new ChunkPos(cx, cz), HEIGHT, new MappedRegistry<Biome>(Registries.BIOME, com.mojang.serialization.Lifecycle.stable()) {
                @Override
                public net.minecraft.core.Holder.Reference<Biome> getHolderOrThrow(net.minecraft.resources.ResourceKey<Biome> key) {
                    return null;
                }
            }) {
                @Override
                public BlockState getBlockState(BlockPos pos) {
                    reads.incrementAndGet();
                    return super.getBlockState(pos);
                }
            };
            for (int c = 0; c < 256; c++) fill(chunk, c & 15, c >> 4, -64, 60);
            reads.set(0);
            return chunk;
        }

        @Override
        public void shape(ChunkAccess chunk) {
            fill(chunk, 3, 5, 60, 70);
            fill(chunk, 3, 5, 80, 100);
            also.accept(chunk);
        }

        static void fill(ChunkAccess chunk, int x, int z, int from, int to) {
            var pos = new BlockPos.MutableBlockPos();
            for (int y = from; y < to; y++) chunk.setBlockState(pos.set(chunk.getPos().getMinBlockX() + x, y, chunk.getPos().getMinBlockZ() + z), Blocks.STONE.defaultBlockState(), false);
        }
    }

    @Test
    void theCliffIsKnownAndTheLandBesideItIsTheGames() {
        var maker = new Cliff();
        var land = new OldLand.Land(maker);
        assertEquals(OptionalInt.of(100), land.answer(HEIGHT, 3, 5, null, s -> !s.isAir()));
        assertEquals(OptionalInt.empty(), land.answer(HEIGHT, 3, 5, null, s -> s.is(Blocks.DIRT)));
        assertNull(land.answer(HEIGHT, 4, 5, null, s -> !s.isAir()));
        assertEquals(1, maker.made.get(), "a chunk is made once");
        assertEquals(OptionalInt.of(100), land.answer(HEIGHT, -13, -11, null, s -> !s.isAir()), "chunk -1 -1");
        assertEquals(2, maker.made.get());
    }

    @Test
    void theWholeColumnIsAnswered() {
        var column = new MutableObject<NoiseColumn>();
        assertEquals(OptionalInt.empty(), new OldLand.Land(new Cliff()).answer(HEIGHT, 3, 5, column, null));
        BlockState air = Blocks.AIR.defaultBlockState(), stone = Blocks.STONE.defaultBlockState();
        int[] at = {-64, 59, 69, 70, 79, 80, 99, 100, 319};
        BlockState[] want = {stone, stone, stone, air, air, stone, stone, air, air};
        for (int i = 0; i < at.length; i++) assertEquals(want[i], column.getValue().getBlock(at[i]), "at " + at[i]);
    }

    /** The whole chunk was read twice, 196,608 blocks, for the one column the old code changes here. */
    @Test
    void onlyTheColumnsTheOldCodeTouchesAreRead() {
        var maker = new Cliff();
        assertNotNull(new OldLand.Land(maker).answer(HEIGHT, 3, 5, null, s -> !s.isAir()));
        assertTrue(maker.reads.get() <= 2 * HEIGHT.getHeight() + 30, maker.reads + " blocks read for one column and 30 blocks set");
        maker = new Cliff() {
            @Override
            public void shape(ChunkAccess chunk) {}
        };
        assertNull(new OldLand.Land(maker).answer(HEIGHT, 3, 5, null, s -> !s.isAir()));
        assertEquals(0, maker.reads.get(), "nothing was changed");
    }

    /** The lowest and the highest block, a block set to what it was, one put back, and one above the land's end. */
    @Test
    void theFirstAndLastBlockCountAndAColumnPutBackIsTheGames() {
        BlockState air = Blocks.AIR.defaultBlockState(), stone = Blocks.STONE.defaultBlockState();
        var maker = new Cliff() {
            @Override
            public void shape(ChunkAccess chunk) {
                int x = chunk.getPos().getMinBlockX(), z = chunk.getPos().getMinBlockZ();
                chunk.setBlockState(new BlockPos(x, -64, z), air, false);
                chunk.setBlockState(new BlockPos(x + 15, 319, z + 15), stone, false);
                chunk.setBlockState(new BlockPos(x + 1, 0, z), stone, false);
                chunk.setBlockState(new BlockPos(x + 2, 0, z), air, false);
                chunk.setBlockState(new BlockPos(x + 2, 0, z), stone, false);
                chunk.setBlockState(new BlockPos(x + 4, 320, z), stone, false);
            }
        };
        var land = new OldLand.Land(maker);
        var column = new MutableObject<NoiseColumn>();
        assertEquals(OptionalInt.of(60), land.answer(HEIGHT, -16, -16, column, s -> !s.isAir()));
        assertEquals(air, column.getValue().getBlock(-64));
        assertEquals(stone, column.getValue().getBlock(-63));
        assertEquals(OptionalInt.of(320), land.answer(HEIGHT, -1, -1, null, s -> !s.isAir()));
        for (int x : new int[] {1, 2, 4}) assertNull(land.answer(HEIGHT, x - 16, -16, null, s -> !s.isAir()), "column " + x);
        assertEquals(1, maker.made.get());
    }

    /** What the old code itself asks is the game's own land, or it would wait for itself. */
    @Test
    void theOldCodeSeesTheGamesOwnLand() {
        var maker = new Cliff();
        var land = new OldLand.Land(maker);
        var seen = new java.util.ArrayList<OptionalInt>();
        maker.also = c -> seen.add(land.answer(HEIGHT, 3, 5, null, s -> !s.isAir()));
        assertNotNull(land.answer(HEIGHT, 3, 5, null, s -> !s.isAir()));
        assertEquals(java.util.Collections.singletonList(null), seen);
    }

    /** Old code that fails leaves the game's own answer, and is not asked again for that chunk. */
    @Test
    void aFailingModLeavesTheGamesAnswer() {
        var maker = new Cliff();
        maker.also = c -> { throw new IllegalStateException("a mod's own error"); };
        var land = new OldLand.Land(maker);
        assertNull(land.answer(HEIGHT, 3, 5, null, s -> !s.isAir()));
        assertNull(land.answer(HEIGHT, 3, 5, null, s -> !s.isAir()));
        assertEquals(1, maker.made.get());
    }
}
