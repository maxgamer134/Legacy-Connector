package org.kylebeep.legacyconnector.v1_13_2.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.CarvingMask;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.ProbabilityFeatureConfiguration;
import net.minecraft.world.level.material.FluidState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_16_5.world.WorldCarver1165;

/**
 * 1.13.2's carvers. The numbers and digests were made by running the classes of the 1.13.2 server over the same made up land with the same seeds: every block
 * set, in order, the visited blocks and the next random number of each of 60 carvings.
 */
class Carvers1132Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    private final Map<BlockPos, BlockState> set = new HashMap<>();
    private final StringBuilder log = new StringBuilder();
    private int count;
    private boolean nether;

    private BlockState at(BlockPos pos) {
        BlockState changed = set.get(pos);
        if (changed != null) return changed;
        int x = pos.getX() & 15, y = pos.getY(), z = pos.getZ() & 15;
        if (nether) return (y < 120 ? Blocks.NETHERRACK : Blocks.AIR).defaultBlockState();
        if (y > 63) return Blocks.AIR.defaultBlockState();
        if (y >= 40 && y < 44 && (x & 7) < 2 && z > 11) return Blocks.WATER.defaultBlockState();
        if (y >= 30 && y < 36 && x > 4 && x < 9 && z > 4 && z < 9) return Blocks.AIR.defaultBlockState();
        if (y == 63) return Blocks.GRASS_BLOCK.defaultBlockState();
        if (y > 59) return Blocks.DIRT.defaultBlockState();
        if (y >= 50 && y < 53 && z < 5) return Blocks.GRAVEL.defaultBlockState();
        return Blocks.STONE.defaultBlockState();
    }

    private LevelAccessor level() {
        return (LevelAccessor) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {LevelAccessor.class}, (proxy, method, args) -> {
            Class<?> type = method.getReturnType();
            if (type == BlockState.class) return at((BlockPos) args[0]);
            if (type == FluidState.class) return at((BlockPos) args[0]).getFluidState();
            if (type == Holder.class) return Holder.direct(null); // no biome of a name: grass on top
            if (method.getName().equals("setBlock")) {
                BlockPos pos = ((BlockPos) args[0]).immutable();
                BlockState state = (BlockState) args[1];
                set.put(pos, state);
                log.append(pos.getX()).append(',').append(pos.getY()).append(',').append(pos.getZ()).append(',').append(state.getBlock().getDescriptionId()).append(';');
                count++;
                return true;
            }
            if (method.getName().equals("hashCode")) return 1;
            if (type == int.class) return 63;
            if (type == boolean.class) return false;
            if (type == long.class) return 5L;
            return null;
        });
    }

    private void same(Carver1132<ProbabilityFeatureConfiguration> carver, int blocks, int visited, String digest) throws Exception {
        nether = carver instanceof NetherCaveWorldCarver1132;
        LevelAccessor level = level();
        int marked = 0;
        for (int seed = 0; seed < 60; seed++) {
            set.clear();
            BitSet mask = new BitSet(65536);
            Random random = new Random(seed);
            carver.func_202522_a(level, random, seed % 5 - 2, seed / 5 % 5 - 2, 0, 0, mask, new ProbabilityFeatureConfiguration(1.0F));
            marked += mask.cardinality();
            log.append(mask.cardinality()).append('|').append(random.nextInt()).append('\n');
        }
        assertEquals(List.of(blocks, visited), List.of(count, marked));
        assertEquals(digest, HexFormat.of().formatHex(MessageDigest.getInstance("MD5").digest(log.toString().getBytes(StandardCharsets.UTF_8))));
    }

    @Test
    void cavesAreThoseOf1132() throws Exception {
        same(new CaveWorldCarver1132(), 7738, 8599, "7e4c5e350e393f4f63e45acb7ca603c3");
    }

    @Test
    void ravinesAreThoseOf1132() throws Exception {
        same(new CanyonWorldCarver1132(), 5072, 5146, "8713047f4b10e52ab809b76925bfcab4");
    }

    @Test
    void netherCavesAreThoseOf1132() throws Exception {
        same(new NetherCaveWorldCarver1132(), 27565, 27894, "6c8fc3452392a50eca5dc8a26479e253");
    }

    @Test
    void ravinesBelowTheSeaAreThoseOf1132() throws Exception {
        same(new UnderwaterCanyonWorldCarver1132(), 7831, 7831, "7773621b510b6b0cda15b46fdec6c06b");
    }

    @Test
    void cavesBelowTheSeaAreThoseOf1132() throws Exception {
        same(new UnderwaterCaveWorldCarver1132(), 7877, 7877, "da7cb7e59f0dab7eaf9c398d25eb5958");
    }

    /** A mod's class on the interface alone, with a configuration no later carver takes. */
    private static final class Crater extends Carver1132<NoneFeatureConfiguration> {
        private final int[] seen = new int[6];
        private Object config;
        private boolean visited;
        private boolean starts = true;

        @Override
        public boolean func_212246_a(BlockGetter level, Random random, int chunkX, int chunkZ, NoneFeatureConfiguration config) {
            seen[0] = chunkX;
            seen[1] = chunkZ;
            return starts;
        }

        @Override
        public boolean func_202522_a(LevelAccessor level, Random random, int chunkX, int chunkZ, int originalX, int originalZ, BitSet mask,
                NoneFeatureConfiguration config) {
            seen[2] = chunkX;
            seen[3] = chunkZ;
            seen[4] = originalX;
            seen[5] = originalZ;
            this.config = config;
            visited = mask.get(3 | 4 << 4 | 70 << 8);
            mask.set(5 | 6 << 4 | 80 << 8);
            return true;
        }
    }

    @Test
    void aCarverOnTheInterfaceIsAskedAsIn1132() {
        Crater crater = new Crater();
        var configured = WorldCarver1165.configured(crater, NoneFeatureConfiguration.INSTANCE);
        assertSame(crater, configured.worldCarver());
        CarvingMask mask = new CarvingMask(384, -64);
        mask.set(3, 70, 4);
        var step = new Carvers1132.Step(null, level());
        ChunkPos source = new ChunkPos(7, -3), target = new ChunkPos(2, 1);
        assertTrue(crater.isStartChunk((net.minecraft.world.level.levelgen.carver.CarverConfiguration) configured.config(), null), "asked with its chunk later");
        assertTrue(crater.carve(step, (net.minecraft.world.level.levelgen.carver.CarverConfiguration) configured.config(), target, -64, 320, new Random(1), source, mask));
        assertEquals(List.of(7, -3, 7, -3, 2, 1), java.util.Arrays.stream(crater.seen).boxed().toList());
        assertSame(NoneFeatureConfiguration.INSTANCE, crater.config);
        assertTrue(crater.visited, "what the game's carvers took is in the mask");
        assertTrue(mask.get(5, 80, 6), "what the mod's took is in the game's");
        crater.starts = false;
        assertFalse(crater.carve(step, (net.minecraft.world.level.levelgen.carver.CarverConfiguration) configured.config(), target, -64, 320, new Random(1), source, mask));
    }

    @Test
    void aGameCarverCalledByAModCarvesAsIn1132() {
        assertTrue(Carvers1132.func_212246_a(WorldCarver.CAVE, level(), new Random(1), 0, 0, new ProbabilityFeatureConfiguration(1.0F)));
        assertFalse(Carvers1132.func_212246_a(WorldCarver.CANYON, level(), new Random(1), 0, 0, new ProbabilityFeatureConfiguration(0.0F)));
    }
}
