package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.synth.PerlinSimplexNoise;

/**
 * 1.16's {@code BadlandsSurfaceBuilder}: terracotta bands under the badlands' red sand, from a 64-band pattern seeded by the world seed. Mods extend
 * it for their own mesa-like biomes (and read its pillar noises); 1.21.1 draws vanilla badlands with its surface rules, so this keeps 1.16's code for
 * those builders and for {@code SurfaceBuilder.BADLANDS}. It runs through the layer's surface rule like every 1.16 builder ({@link SurfaceBuilder1165}).
 * It lays 15 blocks of a column at most: in a dimension of several floors the lower ones stay the dimension's stone.
 */
public class BadlandsSurfaceBuilder1165 extends SurfaceBuilder1165 {
    private static final BlockState WHITE_TERRACOTTA = Blocks.WHITE_TERRACOTTA.defaultBlockState();
    private static final BlockState ORANGE_TERRACOTTA = Blocks.ORANGE_TERRACOTTA.defaultBlockState();
    private static final BlockState TERRACOTTA = Blocks.TERRACOTTA.defaultBlockState();
    private static final BlockState YELLOW_TERRACOTTA = Blocks.YELLOW_TERRACOTTA.defaultBlockState();
    private static final BlockState BROWN_TERRACOTTA = Blocks.BROWN_TERRACOTTA.defaultBlockState();
    private static final BlockState RED_TERRACOTTA = Blocks.RED_TERRACOTTA.defaultBlockState();
    private static final BlockState LIGHT_GRAY_TERRACOTTA = Blocks.LIGHT_GRAY_TERRACOTTA.defaultBlockState();
    /** The coloured terracottas 1.16 turned to orange where they were the under block below sea level. */
    private static final List<Block> COLOURED = List.of(Blocks.WHITE_TERRACOTTA, Blocks.ORANGE_TERRACOTTA, Blocks.MAGENTA_TERRACOTTA,
            Blocks.LIGHT_BLUE_TERRACOTTA, Blocks.YELLOW_TERRACOTTA, Blocks.LIME_TERRACOTTA, Blocks.PINK_TERRACOTTA, Blocks.GRAY_TERRACOTTA,
            Blocks.LIGHT_GRAY_TERRACOTTA, Blocks.CYAN_TERRACOTTA, Blocks.PURPLE_TERRACOTTA, Blocks.BLUE_TERRACOTTA, Blocks.BROWN_TERRACOTTA,
            Blocks.GREEN_TERRACOTTA, Blocks.RED_TERRACOTTA, Blocks.BLACK_TERRACOTTA);

    protected BlockState[] clayBands;
    protected long seed;
    protected PerlinSimplexNoise pillarNoise;
    protected PerlinSimplexNoise pillarRoofNoise;
    protected PerlinSimplexNoise clayBandsOffsetNoise;

    /** 1.16 {@code new BadlandsSurfaceBuilder(codec)} as a mod's subclass calls it. */
    public BadlandsSurfaceBuilder1165(com.mojang.serialization.Codec<?> codec) {
        super(codec);
    }

    /** The vanilla builder of this type ({@code SurfaceBuilder.BADLANDS}). */
    BadlandsSurfaceBuilder1165(String name) {
        super((Object) name);
    }

    /** 1.16 {@code apply(...)} with the base configuration type (the method a 1.16 subclass's override and {@code super} call name). */
    @Override
    public void apply(Random random, ChunkAccess chunk, Biome biome, int x, int z, int height, double noise, BlockState defaultBlock,
            BlockState defaultFluid, int seaLevel, long seed, SurfaceBuilderConfig1165 config) {
        int lx = x & 15;
        int lz = z & 15;
        BlockState top = WHITE_TERRACOTTA;
        // 1.16 read the materials from the biome's own settings, not the configuration passed in
        SurfaceBuilderConfiguration1165 own = biomeConfig(biome, config);
        BlockState configUnder = own.getUnderMaterial();
        BlockState configTop = own.getTopMaterial();
        BlockState under = configUnder;
        int thickness = (int) (noise / 3.0D + 3.0D + random.nextDouble() * 0.25D);
        boolean plainBands = Math.cos(noise / 3.0D * Math.PI) > 0.0D;
        int depth = -1;
        boolean orangeBelow = false;
        int laid = 0;
        int pillar = pillarTop(x, z, noise);
        int most = mostBlocks();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = Math.max(height, pillar + 1); y >= chunk.getMinBuildHeight(); --y) {
            if (laid >= most) break;
            pos.set(lx, y, lz);
            if (y < pillar && y >= 0 && chunk.getBlockState(pos).isAir()) chunk.setBlockState(pos, defaultBlock, false);
            BlockState current = chunk.getBlockState(pos);
            if (current.isAir()) {
                depth = -1;
            } else if (current.is(defaultBlock.getBlock())) {
                if (depth == -1) {
                    orangeBelow = false;
                    if (thickness <= 0) {
                        top = Blocks.AIR.defaultBlockState();
                        under = defaultBlock;
                    } else if (y >= seaLevel - 4 && y <= seaLevel + 1) {
                        top = WHITE_TERRACOTTA;
                        under = configUnder;
                    }
                    if (y < seaLevel && (top == null || top.isAir())) top = defaultFluid;
                    depth = thickness + Math.max(0, y - seaLevel);
                    if (y >= seaLevel - 1) {
                        BlockState high = highGround(y, thickness, plainBands);
                        if (high != null) {
                            chunk.setBlockState(pos, high, false);
                        } else if (y > seaLevel + 3 + thickness) {
                            BlockState band;
                            if (y >= 64 && y <= 127) band = plainBands ? TERRACOTTA : getBand(x, y, z);
                            else band = ORANGE_TERRACOTTA;
                            chunk.setBlockState(pos, band, false);
                        } else {
                            chunk.setBlockState(pos, configTop, false);
                            orangeBelow = true;
                        }
                    } else {
                        chunk.setBlockState(pos, under, false);
                        if (turnsOrange(under)) chunk.setBlockState(pos, ORANGE_TERRACOTTA, false);
                    }
                } else if (depth > 0) {
                    --depth;
                    chunk.setBlockState(pos, orangeBelow ? ORANGE_TERRACOTTA : getBand(x, y, z), false);
                }
                ++laid;
            }
        }
    }

    @Override
    public void apply(Random random, ChunkAccess chunk, Biome biome, int x, int z, int height, double noise, BlockState defaultBlock,
            BlockState defaultFluid, int seaLevel, long seed, SurfaceBuilderConfiguration1165 config) {
        SurfaceBuilderConfig1165 base = config instanceof SurfaceBuilderConfig1165 b ? b
                : config == null ? CONFIG_BADLANDS : new SurfaceBuilderConfig1165(config.getTopMaterial(), config.getUnderMaterial(), config.getUnderMaterial());
        apply(random, chunk, biome, x, z, height, noise, defaultBlock, defaultFluid, seaLevel, seed, base);
    }

    /** The height up to which the column's air becomes rock before the ground is laid: no pillar here ({@link ErodedBadlandsSurfaceBuilder1165} has them). */
    int pillarTop(int x, int z, double noise) {
        return Integer.MIN_VALUE;
    }

    /** How many blocks of a column this builder goes through before it stops. */
    int mostBlocks() {
        return 15;
    }

    /** The top block of ground so high up that the bands end there, or null: the plain badlands have none ({@link WoodedBadlandsSurfaceBuilder1165} has). */
    BlockState highGround(int y, int thickness, boolean plainBands) {
        return null;
    }

    /** Whether the under block becomes orange where it is the top of ground below the sea level. */
    boolean turnsOrange(BlockState under) {
        return COLOURED.contains(under.getBlock());
    }

    private static SurfaceBuilderConfiguration1165 biomeConfig(Biome biome, SurfaceBuilderConfiguration1165 fallback) {
        if (biome != null) {
            ConfiguredSurfaceBuilder1165 surface = org.kylebeep.legacyconnector.v1_16_5.world.BiomeTerrain1165.surfaceOf(biome);
            if (surface != null && surface.config != null) return surface.config;
        }
        return fallback != null ? fallback : CONFIG_BADLANDS;
    }

    /** 1.16 {@code initNoise(seed)}: the bands and the pillar noises of this seed (made again only when the seed changes). */
    @Override
    public void initNoise(long seed) {
        // a mod's builder may ask this one itself, for every column and on several threads
        if (noisesDone && this.seed == seed && clayBands != null && pillarNoise != null && pillarRoofNoise != null) return;
        synchronized (this) {
            makeNoises(seed);
            noisesDone = true;
        }
    }

    /** Set when all noises are there: a thread that sees it sees them. */
    private volatile boolean noisesDone;

    private void makeNoises(long seed) {
        if (this.seed != seed || clayBands == null) generateBands(seed);
        if (this.seed != seed || pillarNoise == null || pillarRoofNoise == null) {
            WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(seed));
            pillarNoise = new PerlinSimplexNoise(random, IntStream.rangeClosed(-3, 0).boxed().collect(Collectors.toList()));
            pillarRoofNoise = new PerlinSimplexNoise(random, List.of(0));
        }
        this.seed = seed;
    }

    /** 1.16 {@code generateBands(seed)}: terracotta with orange, yellow, brown and red runs and white bands edged with light grey. */
    protected void generateBands(long seed) {
        clayBands = new BlockState[64];
        Arrays.fill(clayBands, TERRACOTTA);
        WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(seed));
        clayBandsOffsetNoise = new PerlinSimplexNoise(random, List.of(0));
        for (int i = 0; i < 64; ++i) {
            i += random.nextInt(5) + 1;
            if (i < 64) clayBands[i] = ORANGE_TERRACOTTA;
        }
        runs(random, YELLOW_TERRACOTTA, 1);
        runs(random, BROWN_TERRACOTTA, 2);
        runs(random, RED_TERRACOTTA, 1);
        int whites = random.nextInt(3) + 3;
        int at = 0;
        for (int i = 0; i < whites; ++i) {
            at += random.nextInt(16) + 4;
            for (int k = 0; at + k < 64 && k < 1; ++k) {
                clayBands[at + k] = WHITE_TERRACOTTA;
                if (at + k > 1 && random.nextBoolean()) clayBands[at + k - 1] = LIGHT_GRAY_TERRACOTTA;
                if (at + k < 63 && random.nextBoolean()) clayBands[at + k + 1] = LIGHT_GRAY_TERRACOTTA;
            }
        }
    }

    /** 2 to 5 runs of the colour, each {@code minLength} to {@code minLength + 2} bands long at a random band. */
    private void runs(WorldgenRandom random, BlockState colour, int minLength) {
        int count = random.nextInt(4) + 2;
        for (int i = 0; i < count; ++i) {
            int length = random.nextInt(3) + minLength;
            int start = random.nextInt(64);
            for (int k = 0; start + k < 64 && k < length; ++k) clayBands[start + k] = colour;
        }
    }

    /** 1.16 {@code getBand(x, y, z)}: the band at height y, shifted by the offset noise (wrapped for heights below 0, which 1.16 had none of). */
    protected BlockState getBand(int x, int y, int z) {
        if (clayBands == null) initNoise(seed);
        int offset = (int) Math.round(clayBandsOffsetNoise.getValue(x / 512.0D, z / 512.0D, false) * 2.0D);
        return clayBands[Math.floorMod(y + offset + 64, 64)];
    }
}
