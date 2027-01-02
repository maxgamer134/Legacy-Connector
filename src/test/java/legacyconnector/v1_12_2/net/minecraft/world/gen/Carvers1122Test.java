package legacyconnector.v1_12_2.net.minecraft.world.gen;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Biomes;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.biome.Biome;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.ChunkPrimer;
import net.minecraft.world.level.LevelAccessor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What the 1.12.2 cave and ravine carvers cut through, and the sine they are drawn with. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class Carvers1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final class OneBiome extends World {
        final Biome biome;

        OneBiome(Biome biome) {
            super((LevelAccessor) null);
            this.biome = biome;
        }

        @Override
        public Biome getBiome(BlockPos pos) {
            return biome;
        }
    }

    private static ChunkPrimer column(IBlockState state) {
        var primer = new ChunkPrimer();
        primer.setBlockState(1, 40, 1, state);
        primer.setBlockState(1, 39, 1, state);
        return primer;
    }

    private static boolean cave(Biome biome, IBlockState state) {
        var caves = new MapGenCaves();
        caves.world = new OneBiome(biome);
        var primer = column(state);
        caves.digBlock(primer, 1, 40, 1, 0, 0, false, state, Blocks.AIR.getDefaultState());
        return primer.getBlockState(1, 40, 1).getBlock() == Blocks.AIR;
    }

    private static boolean ravine(Biome biome, IBlockState state) {
        var ravine = new MapGenRavine();
        ravine.world = new OneBiome(biome);
        var primer = column(state);
        ravine.digBlock(primer, 1, 40, 1, 0, 0, false);
        return primer.getBlockState(1, 40, 1).getBlock() == Blocks.AIR;
    }

    private static Biome wool() {
        Biome biome = new Biome(new Biome.BiomeProperties("wool")) {};
        biome.topBlock = Blocks.WOOL.getStateFromMeta(3);
        biome.fillerBlock = Blocks.WOOL.getStateFromMeta(4);
        return biome;
    }

    @Test
    void aBiomesGroundIsTheBlockWhateverItsState() {
        assertTrue(cave(wool(), Blocks.WOOL.getStateFromMeta(9)));
        assertTrue(ravine(wool(), Blocks.WOOL.getStateFromMeta(9)));
        assertFalse(cave(Biomes.PLAINS, Blocks.WOOL.getStateFromMeta(9)));
        assertFalse(ravine(Biomes.PLAINS, Blocks.WOOL.getStateFromMeta(9)));
    }

    @Test
    void theSurfaceIsPutBackAsTheBlocksDefault() {
        var ravine = new MapGenRavine();
        ravine.world = new OneBiome(wool());
        var primer = column(Blocks.WOOL.getStateFromMeta(9));
        ravine.digBlock(primer, 1, 40, 1, 0, 0, true);
        assertSame(Blocks.WOOL.getDefaultState(), primer.getBlockState(1, 39, 1));
    }

    /** The original compares a block with a block state outside the exception biomes: no carver ever finds the ground there. */
    @Test
    void groundIsOnlyFoundInTheExceptionBiomes() throws ReflectiveOperationException {
        for (Object carver : new Object[] {new MapGenCaves(), new MapGenRavine()}) {
            var asks = carver.getClass().getDeclaredMethod("isTopBlock", ChunkPrimer.class, int.class, int.class, int.class, int.class, int.class);
            asks.setAccessible(true);
            var grass = column(Blocks.GRASS.getDefaultState());
            ((MapGenBase) carver).world = new OneBiome(Biomes.PLAINS);
            assertEquals(false, asks.invoke(carver, grass, 1, 40, 1, 0, 0));
            ((MapGenBase) carver).world = new OneBiome(wool());
            assertEquals(false, asks.invoke(carver, column(Blocks.WOOL.getStateFromMeta(3)), 1, 40, 1, 0, 0));
            ((MapGenBase) carver).world = new OneBiome(Biomes.DESERT);
            assertEquals(true, asks.invoke(carver, grass, 1, 40, 1, 0, 0));
        }
    }

    @Test
    void aRavineLeavesTheSandOfADesert() {
        assertFalse(ravine(Biomes.DESERT, Blocks.SAND.getDefaultState()));
        assertTrue(ravine(Biomes.DESERT, Blocks.DIRT.getDefaultState()));
        assertFalse(ravine(Biomes.MUSHROOM_ISLAND_SHORE, Blocks.MYCELIUM.getDefaultState()));
        assertTrue(cave(Biomes.DESERT, Blocks.SAND.getDefaultState()));
    }

    @Test
    void cavesLeaveGlass() {
        assertFalse(cave(Biomes.PLAINS, Blocks.STAINED_GLASS.getDefaultState()));
        assertTrue(cave(Biomes.PLAINS, Blocks.STAINED_HARDENED_CLAY.getDefaultState()));
    }

    @Test
    void theSineIsTheGamesTable() {
        assertEquals(0F, MathHelper.sin(0.00001F), "65536 steps to the circle");
        assertEquals((float) Math.sin(10430 * Math.PI * 2 / 65536), MathHelper.sin(1F));
        assertEquals(net.minecraft.util.Mth.atan2(0.3, 0.7), MathHelper.atan2(0.3, 0.7));
    }

    /** A mod's own ground, its sea (a fluid of the water material, which the modern game counts as water) and its lava. */
    private static Block rock, sea, fire;

    private static Block fluid(Material material, net.minecraft.world.level.block.Block modern) {
        Block block = new Block(material) {};
        block.mcc$modern = modern;
        return block;
    }

    private interface Ground {
        IBlockState at(int x, int y, int z);
    }

    private static Ground land(boolean ownRock, boolean ownSea) {
        IBlockState granite = Blocks.STONE.getStateFromMeta(1);
        return (x, y, z) -> {
            int h = 40 + (x * 7 + z * 13 & 31);
            if (y == 0) return Blocks.BEDROCK.getDefaultState();
            if (y < h - 4) return ownRock ? rock.getDefaultState() : (x + y + z & 7) == 0 ? granite : Blocks.STONE.getDefaultState();
            if (y < h) return Blocks.DIRT.getDefaultState();
            if (y == h) return (h >= 62 ? Blocks.GRASS : (h & 1) == 0 ? Blocks.SAND : Blocks.GRAVEL).getDefaultState();
            return y > 62 ? Blocks.AIR.getDefaultState() : ownSea ? sea.getDefaultState() : Blocks.WATER.getDefaultState();
        };
    }

    private static Ground nether(boolean ownLava) {
        return (x, y, z) -> {
            if (y == 0 || y == 127) return Blocks.BEDROCK.getDefaultState();
            if (y > 127) return Blocks.AIR.getDefaultState();
            return y >= 32 || ((x >> 3) + (z >> 3) & 1) != 0 ? Blocks.NETHERRACK.getDefaultState() : ownLava ? fire.getDefaultState() : Blocks.LAVA.getDefaultState();
        };
    }

    private static int number(IBlockState state) {
        Block b = state.getBlock();
        if (b == Blocks.STONE) return b.getMetaFromState(state) == 0 ? 1 : 15;
        Block[] known = {Blocks.AIR, null, rock, Blocks.DIRT, Blocks.GRASS, Blocks.SAND, Blocks.GRAVEL, Blocks.BEDROCK, Blocks.NETHERRACK, Blocks.WATER, Blocks.FLOWING_WATER,
                Blocks.LAVA, Blocks.FLOWING_LAVA, sea, fire};
        for (int i = 0; i < known.length; i++) if (known[i] == b) return i;
        throw new AssertionError(state);
    }

    /** Carves 25 chunks; the blocks changed, the highest of them, and the checksum of everything that stands there then. */
    private static String carve(MapGenBase carver, long seed, Ground ground) {
        var world = new OneBiome(Biomes.PLAINS) {
            @Override
            public long getSeed() {
                return seed;
            }
        };
        var crc = new java.util.zip.CRC32();
        int changed = 0, top = 0;
        for (int cx = -2; cx <= 2; cx++) {
            for (int cz = -2; cz <= 2; cz++) {
                var primer = new ChunkPrimer();
                for (int i = 0; i < 65536; i++) primer.setBlockState(i >> 12, i & 255, i >> 8 & 15, ground.at(cx * 16 + (i >> 12), i & 255, cz * 16 + (i >> 8 & 15)));
                carver.generate(world, cx, cz, primer);
                for (int i = 0; i < 65536; i++) {
                    int is = number(primer.getBlockState(i >> 12, i & 255, i >> 8 & 15));
                    crc.update(is);
                    if (is == number(ground.at(cx * 16 + (i >> 12), i & 255, cz * 16 + (i >> 8 & 15)))) continue;
                    changed++;
                    top = Math.max(top, i & 255);
                }
            }
        }
        return changed + " " + top + " " + Long.toHexString(crc.getValue());
    }

    private static MapGenCaves cavesInOwnRock() {
        return new MapGenCaves() {
            @Override
            protected boolean canReplaceBlock(IBlockState state, IBlockState above) {
                return state.getBlock() == rock || super.canReplaceBlock(state, above);
            }
        };
    }

    /**
     * The expected numbers were printed by 1.12.2's own compiled carvers, run over this same ground with these seeds. The last row of each group is a mod's
     * sea or lava: only the game's own water and lava ever turned a tunnel away.
     */
    private static void likeTheOriginal(java.util.function.Supplier<MapGenBase> carver, Ground ground, String... expected) {
        rock = new Block(Material.ROCK) {};
        sea = fluid(Material.WATER, net.minecraft.world.level.block.Blocks.WATER);
        fire = fluid(Material.LAVA, net.minecraft.world.level.block.Blocks.LAVA);
        var water = net.minecraft.world.level.material.Fluids.WATER.builtInRegistryHolder();
        var lava = net.minecraft.world.level.material.Fluids.LAVA.builtInRegistryHolder();
        var before = java.util.List.of(water.tags().toList(), lava.tags().toList());
        try {
            var bind = net.minecraft.core.Holder.Reference.class.getDeclaredMethod("bindTags", java.util.Collection.class);
            bind.setAccessible(true);
            bind.invoke(water, java.util.List.of(net.minecraft.tags.FluidTags.WATER));
            bind.invoke(lava, java.util.List.of(net.minecraft.tags.FluidTags.LAVA));
            try {
                long[] seeds = {1710L, -42L, 8812L};
                var is = new String[seeds.length];
                for (int i = 0; i < seeds.length; i++) is[i] = carve(carver.get(), seeds[i], ground);
                assertArrayEquals(expected, is, String.join(", ", is));
            } finally {
                bind.invoke(water, before.get(0));
                bind.invoke(lava, before.get(1));
            }
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void cavesAreTheOriginals() {
        likeTheOriginal(MapGenCaves::new, land(false, false), "14902 71 ca011ba1", "7401 71 ba076b17", "14253 71 6584a3e0");
    }

    @Test
    void cavesGoOnBesideAModsSea() {
        likeTheOriginal(Carvers1122Test::cavesInOwnRock, land(true, true), "18882 71 20e64701", "10621 71 b950c53a", "14672 71 a08a9d6e");
    }

    @Test
    void ravinesAreTheOriginals() {
        likeTheOriginal(MapGenRavine::new, land(false, false), "187 33 77d2c570", "2560 43 774c50e", "0 0 6b3c78d0");
    }

    @Test
    void ravinesGoOnBesideAModsSea() {
        likeTheOriginal(MapGenRavine::new, land(false, true), "187 33 f7456afe", "8235 47 8c85b352", "352 51 f8445d1a");
    }

    @Test
    void netherCavesAreTheOriginalsAndEndUnderTheRoof() {
        likeTheOriginal(MapGenCavesHell::new, nether(false), "6481 113 65956ce6", "8020 118 43c0f1d6", "16375 120 cc3a3a13");
    }

    @Test
    void netherCavesGoOnBesideAModsLava() {
        likeTheOriginal(MapGenCavesHell::new, nether(true), "7402 113 80c85f84", "10605 118 e1e582d4", "19224 120 203ae171");
    }
}
