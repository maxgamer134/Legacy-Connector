package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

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
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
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
    private static final class Cliff implements OldLand.Maker {
        final AtomicInteger made = new AtomicInteger();
        java.util.function.Consumer<ChunkAccess> also = c -> {};

        @Override
        public ChunkAccess bare(int cx, int cz) {
            made.incrementAndGet();
            var chunk = new ProtoChunk(new ChunkPos(cx, cz), UpgradeData.EMPTY, HEIGHT, new MappedRegistry<Biome>(Registries.BIOME, com.mojang.serialization.Lifecycle.stable()) {
                @Override
                public net.minecraft.core.Holder.Reference<Biome> getOrThrow(net.minecraft.resources.ResourceKey<Biome> key) {
                    return null;
                }
            }, null);
            for (int c = 0; c < 256; c++) fill(chunk, c & 15, c >> 4, -64, 60);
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
            for (int y = from; y < to; y++) chunk.setBlockState(pos.set(chunk.getPos().getMinBlockX() + x, y, chunk.getPos().getMinBlockZ() + z), Blocks.STONE.defaultBlockState(), false ? 64 : 0);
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
