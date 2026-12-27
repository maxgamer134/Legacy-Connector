package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraft.world.gen.MapGenCaves;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The 1.7.10 cave carver: Forge's two hooks, the biome's own surface, and where a cave lies. */
class Carvers1710Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        PopulationEvents1710Test.bootstrap();
    }

    private static class Caves extends MapGenCaves {
        final BiomeGenBase biome;
        final List<int[]> dug = new ArrayList<>();

        Caves(BiomeGenBase biome) {
            this.biome = biome;
        }

        @Override
        public BiomeGenBase mcc$biomeAt(int x, int z, int chunkX, int chunkZ) {
            return biome;
        }

        @Override
        public void digBlock(Block[] data, int index, int x, int y, int z, int chunkX, int chunkZ, boolean foundTop) {
            dug.add(new int[] {index, x, y, z});
            super.digBlock(data, index, x, y, z, chunkX, chunkZ, foundTop);
        }

        /** One round room in the middle of chunk 0, 0. */
        void room(Block[] blocks, double y) {
            func_151541_a(7L, 0, 0, blocks, 8, y, 8, 5, 0, 0, -1, -1, 1.0D);
        }
    }

    private static Block[] full(Block block) {
        Block[] all = new Block[65536];
        Arrays.fill(all, block);
        return all;
    }

    @Test
    void aCaveIsDugOneBlockAboveTheHeightItIsTestedAt() {
        var caves = new Caves(BiomeGenBase.plains);
        Block[] blocks = full(Blocks.stone);
        caves.room(blocks, 60);
        assertFalse(caves.dug.isEmpty(), "the hook is asked for every block");
        for (int[] d : caves.dug) {
            assertEquals((d[1] * 16 + d[3]) * 256 + d[2] + 1, d[0]);
            assertNull(blocks[d[0]]);
        }
        assertEquals(caves.dug.size(), Arrays.stream(blocks).filter(b -> b == null).count());
    }

    @Test
    void lavaBelowTen() {
        var caves = new Caves(BiomeGenBase.plains);
        Block[] blocks = full(Blocks.stone);
        caves.room(blocks, 10);
        for (int[] d : caves.dug) assertSame(d[2] < 10 ? Blocks.lava : null, blocks[d[0]]);
    }

    @Test
    void theBiomesOwnGroundIsDugAndItsSurfacePutBack() {
        var biome = new BiomeGenBase(210, false) {};
        biome.topBlock = Blocks.netherrack;
        biome.fillerBlock = Blocks.end_stone;
        var caves = new Caves(biome);
        Block[] blocks = full(Blocks.end_stone);
        for (int column = 0; column < 256; column++) for (int y = 60; y < 256; y++) blocks[column * 256 + y] = Blocks.netherrack;
        caves.room(blocks, 60);
        int centre = (8 * 16 + 8) * 256;
        assertNull(blocks[centre + 60]);
        int floor = 60;
        while (blocks[centre + floor] == null) floor--;
        assertSame(Blocks.netherrack, blocks[centre + floor], "the floor of a cave open to the surface");
        assertSame(Blocks.end_stone, blocks[centre + floor - 1]);

        var other = new Caves(BiomeGenBase.plains);
        Block[] untouched = full(Blocks.end_stone);
        other.room(untouched, 60);
        assertTrue(Arrays.stream(untouched).allMatch(b -> b == Blocks.end_stone), "not the ground of this biome");
    }

    @Test
    void waterStopsACaveAsTheHookSays() {
        Block[] blocks = full(Blocks.water); // a room that is stopped is tried again a block further on
        var caves = new Caves(BiomeGenBase.plains);
        caves.room(blocks, 60);
        assertTrue(caves.dug.isEmpty());
        var through = new Caves(BiomeGenBase.plains) {
            @Override
            public boolean isOceanBlock(Block[] data, int index, int x, int y, int z, int chunkX, int chunkZ) {
                return false;
            }
        };
        through.room(blocks, 60);
        assertFalse(through.dug.isEmpty());
    }

    @Test
    void logarithmsRoundDown() {
        assertEquals(2, MathHelper.calculateLogBaseTwo(4));
        assertEquals(2, MathHelper.calculateLogBaseTwo(5));
        assertEquals(2, MathHelper.calculateLogBaseTwo(7));
        assertEquals(3, MathHelper.calculateLogBaseTwo(8));
        assertEquals(-1, MathHelper.calculateLogBaseTwo(0));
    }

    private static final class Seeded extends legacyconnector.v1_7_10.net.minecraft.world.World {
        final long seed;
        final BiomeGenBase biome;

        Seeded(long seed, BiomeGenBase biome) {
            super((net.minecraft.world.level.LevelAccessor) null);
            this.seed = seed;
            this.biome = biome;
        }

        @Override
        public long getSeed() {
            return seed;
        }

        @Override
        public BiomeGenBase getBiomeGenForCoords(int x, int z) {
            return biome;
        }
    }

    /**
     * What the original 1.7.10 classes carve out of the same 17x17 chunks (bedrock, stone, pockets of water, ground above): biome, carver, seed, blocks changed,
     * lava among them, checksum over place and new block. Measured by running the original classes.
     */
    private static final java.util.List<String> ORIGINAL = java.util.List.of(
            "plains ravine 1 72261 5327 24bf3976", "plains ravine -4172144997902289642 30775 814 76f30996", "plains ravine 20131125 88100 4403 7d430955",
            "plains caves 1 140804 27301 fd1f2912", "plains caves -4172144997902289642 122556 13172 511a805a", "plains caves 20131125 109474 32242 d78ecbb9",
            "desert ravine 1 68757 5327 ae73b9fd", "desert ravine -4172144997902289642 29063 814 aebf8c22", "desert ravine 20131125 86576 4403 1ac9a41e",
            "desert caves 1 135160 27301 c7130654", "desert caves -4172144997902289642 119278 13172 c9864b4e", "desert caves 20131125 105323 32242 d79020ec");

    private static Block ground(boolean desert, int chunkX, int x, int y) {
        if (y == 0) return Blocks.bedrock;
        if (y >= 60) return desert ? Blocks.sand : y == 63 ? Blocks.grass : Blocks.dirt;
        if (y >= 40 && y < 44 && chunkX % 3 == 0 && x < 4) return Blocks.water;
        return Blocks.stone;
    }

    @Test
    void cavesAndRavinesLieWhereTheOriginalsLie() {
        var measured = new java.util.ArrayList<String>();
        for (boolean desert : new boolean[] {false, true}) for (boolean ravine : new boolean[] {true, false}) for (long seed : new long[] {1L, -4172144997902289642L, 20131125L}) {
            var world = new Seeded(seed, desert ? BiomeGenBase.desert : BiomeGenBase.plains);
            var carver = ravine ? new legacyconnector.v1_7_10.net.minecraft.world.gen.MapGenRavine() : new legacyconnector.v1_7_10.net.minecraft.world.gen.MapGenCaves();
            var sum = new java.util.zip.CRC32();
            int changed = 0, lava = 0;
            for (int cx = -8; cx <= 8; cx++) for (int cz = -8; cz <= 8; cz++) {
                var chunk = new Block[65536];
                for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) for (int y = 0; y < 64; y++) chunk[x << 12 | z << 8 | y] = ground(desert, cx, x, y);
                carver.generate(null, world, cx, cz, chunk);
                for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) for (int y = 0; y < 64; y++) {
                    var now = chunk[x << 12 | z << 8 | y];
                    if (now == ground(desert, cx, x, y)) continue;
                    int kind = now == null || now == Blocks.air ? 1 : now == Blocks.lava || now == Blocks.flowing_lava ? 2 : now == Blocks.grass ? 3 : 4;
                    changed++;
                    if (kind == 2) lava++;
                    for (int part : new int[] {cx + 8, cz + 8, x, y, z, kind}) sum.update(part);
                }
            }
            measured.add((desert ? "desert " : "plains ") + (ravine ? "ravine " : "caves ") + seed + " " + changed + " " + lava + " " + Long.toHexString(sum.getValue()));
        }
        assertEquals(String.join("\n", ORIGINAL), String.join("\n", measured));
    }
}
