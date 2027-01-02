package org.kylebeep.legacyconnector.v1_15_2.world;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.synth.ImprovedNoise;
import net.minecraft.world.level.levelgen.synth.PerlinNoise;
import net.minecraft.world.level.levelgen.synth.PerlinSimplexNoise;
import org.kylebeep.legacyconnector.v1_15_2.migrate.Biomes1152;
import org.kylebeep.legacyconnector.v1_16_5.world.BiomeMembers1165;
import org.kylebeep.legacyconnector.v1_16_5.world.Noises1165;
import org.kylebeep.legacyconnector.v1_16_5.world.SurfaceNoises1165;

/**
 * 1.15's {@code NoiseBasedChunkGenerator} (MCP {@code NoiseChunkGenerator}, abstract then): terrain from two limit noises blended by a third, sampled per
 * cell of {@code chunkWidth x chunkHeight} blocks and interpolated; the subclass gives the depth and scale of a column. Written after 1.15's formula. The
 * ground 1.15 raised under villages and lowered in outposts is not shaped here (1.21.1's structure pieces of its own generators do that).
 */
public abstract class LegacyNoiseGenerator1152 extends LegacyChunkGenerator1152 {
    public final int chunkHeight;
    public final int chunkWidth;
    public final int chunkCountX;
    public final int chunkCountY;
    public final int chunkCountZ;
    protected final WorldgenRandom random;
    private final PerlinNoise minLimitPerlinNoise;
    private final PerlinNoise maxLimitPerlinNoise;
    private final PerlinNoise mainPerlinNoise;
    private final Object surfaceNoise;
    protected final BlockState defaultBlock;
    protected final BlockState defaultFluid;

    protected LegacyNoiseGenerator1152(LevelAccessor level, BiomeSource source, int cellWidth, int cellHeight, int height, LegacyGeneratorSettings1152 settings,
            boolean simplexSurface) {
        super(level, source, settings);
        this.chunkHeight = cellHeight;
        this.chunkWidth = cellWidth;
        this.defaultBlock = this.settings.getDefaultBlock();
        this.defaultFluid = this.settings.getDefaultFluid();
        this.chunkCountX = 16 / cellWidth;
        this.chunkCountY = height / cellHeight;
        this.chunkCountZ = 16 / cellWidth;
        this.random = new WorldgenRandom(new LegacyRandomSource(seed));
        this.minLimitPerlinNoise = Generation1152.perlin(random, 15, 0);
        this.maxLimitPerlinNoise = Generation1152.perlin(random, 15, 0);
        this.mainPerlinNoise = Generation1152.perlin(random, 7, 0);
        this.surfaceNoise = simplexSurface ? Generation1152.simplex(random, 3, 0) : Generation1152.perlin(random, 3, 0);
    }

    private double sampleAndClampNoise(int x, int y, int z, double horizontal, double vertical, double mainHorizontal, double mainVertical) {
        double low = 0.0D;
        double high = 0.0D;
        double main = 0.0D;
        double scale = 1.0D;
        for (int octave = 0; octave < 16; octave++) {
            double nx = PerlinNoise.wrap(x * horizontal * scale);
            double ny = PerlinNoise.wrap(y * vertical * scale);
            double nz = PerlinNoise.wrap(z * horizontal * scale);
            double step = vertical * scale;
            low += noise(minLimitPerlinNoise, octave, nx, ny, nz, step, y * step) / scale;
            high += noise(maxLimitPerlinNoise, octave, nx, ny, nz, step, y * step) / scale;
            if (octave < 8) {
                main += noise(mainPerlinNoise, octave, PerlinNoise.wrap(x * mainHorizontal * scale), PerlinNoise.wrap(y * mainVertical * scale),
                        PerlinNoise.wrap(z * mainHorizontal * scale), mainVertical * scale, y * mainVertical * scale) / scale;
            }
            scale /= 2.0D;
        }
        return Mth.clampedLerp(low / 512.0D, high / 512.0D, (main / 10.0D + 1.0D) / 2.0D);
    }

    @SuppressWarnings("deprecation")
    private static double noise(PerlinNoise noise, int octave, double x, double y, double z, double yStep, double yMax) {
        ImprovedNoise n = noise.getOctaveNoise(octave);
        return n == null ? 0.0D : n.noise(x, y, z, yStep, yMax);
    }

    protected double[] makeAndFillNoiseColumn(int x, int z) {
        double[] column = new double[chunkCountY + 1];
        fillNoiseColumn(column, x, z);
        return column;
    }

    protected void fillNoiseColumn(double[] column, int x, int z, double horizontal, double vertical, double mainHorizontal, double mainVertical, int slide,
            int slideTarget) {
        double[] shape = getDepthAndScale(x, z);
        double top = getTopSlideStart();
        double bottom = getBottomSlideStart();
        for (int y = 0; y < getNoiseSizeY(); y++) {
            double density = sampleAndClampNoise(x, y, z, horizontal, vertical, mainHorizontal, mainVertical) - getYOffset(shape[0], shape[1], y);
            if (y > top) density = Mth.clampedLerp(density, slideTarget, (y - top) / slide);
            else if (y < bottom) density = Mth.clampedLerp(density, -30.0D, (bottom - y) / (bottom - 1.0D));
            column[y] = density;
        }
    }

    protected abstract double[] getDepthAndScale(int x, int z);

    protected abstract double getYOffset(double depth, double scale, int y);

    protected double getTopSlideStart() {
        return getNoiseSizeY() - 4;
    }

    protected double getBottomSlideStart() {
        return 0.0D;
    }

    protected abstract void fillNoiseColumn(double[] column, int x, int z);

    public int getNoiseSizeY() {
        return chunkCountY + 1;
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type) {
        int cellX = Math.floorDiv(x, chunkWidth);
        int cellZ = Math.floorDiv(z, chunkWidth);
        double dx = Math.floorMod(x, chunkWidth) / (double) chunkWidth;
        double dz = Math.floorMod(z, chunkWidth) / (double) chunkWidth;
        double[] c00 = makeAndFillNoiseColumn(cellX, cellZ);
        double[] c01 = makeAndFillNoiseColumn(cellX, cellZ + 1);
        double[] c10 = makeAndFillNoiseColumn(cellX + 1, cellZ);
        double[] c11 = makeAndFillNoiseColumn(cellX + 1, cellZ + 1);
        int sea = getSeaLevel();
        for (int cell = chunkCountY - 1; cell >= 0; cell--) {
            for (int sub = chunkHeight - 1; sub >= 0; sub--) {
                double density = Mth.lerp3(sub / (double) chunkHeight, dx, dz, c00[cell], c00[cell + 1], c10[cell], c10[cell + 1], c01[cell], c01[cell + 1],
                        c11[cell], c11[cell + 1]);
                int y = cell * chunkHeight + sub;
                if (density > 0.0D || y < sea) {
                    if (type.isOpaque().test(density > 0.0D ? defaultBlock : defaultFluid)) return y + 1;
                }
            }
        }
        return 0;
    }

    @Override
    public void buildSurfaceAndBedrock(ChunkAccess chunk) {
        WorldGenRegion region = stepRegion();
        if (region == null) return;   // outside the step
        int startX = chunk.getPos().getMinBlockX();
        int startZ = chunk.getPos().getMinBlockZ();
        WorldgenRandom columnRandom = new WorldgenRandom(new LegacyRandomSource(0L));
        columnRandom.setSeed(chunk.getPos().x * 341873128712L + chunk.getPos().z * 132897987541L);   // 1.15's setBaseChunkSeed
        java.util.Random random = org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182.random(columnRandom);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                int x = startX + dx;
                int z = startZ + dz;
                int height = chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, dx, dz) + 1;
                double noise = SurfaceNoises1165.value(surfaceNoise, x * 0.0625D, z * 0.0625D, 0.0625D, dx * 0.0625D) * 15.0D;
                BiomeMembers1165.buildSurfaceAt(Biomes1152.getBiome(region, pos.set(x, height, z)), random, chunk, x, z, height, noise, defaultBlock,
                        defaultFluid, getSeaLevel(), seed);
            }
        }
        setBedrock(chunk, random);
    }

    protected void setBedrock(ChunkAccess chunk, java.util.Random random) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int startX = chunk.getPos().getMinBlockX();
        int startZ = chunk.getPos().getMinBlockZ();
        int floor = settings.getBedrockFloorPosition();
        int roof = settings.getBedrockRoofPosition();
        BlockState bedrock = Blocks.BEDROCK.defaultBlockState();
        for (int x = startX; x < startX + 16; x++) {
            for (int z = startZ; z < startZ + 16; z++) {
                if (roof > 0) {
                    for (int y = roof; y >= roof - 4; y--) if (y >= roof - random.nextInt(5)) chunk.setBlockState(pos.set(x, y, z), bedrock, false);
                }
                if (floor < 256) {
                    for (int y = floor + 4; y >= floor; y--) if (y <= floor + random.nextInt(5)) chunk.setBlockState(pos.set(x, y, z), bedrock, false);
                }
            }
        }
    }

    @Override
    public void fillFromNoise(LevelAccessor level, ChunkAccess chunk) {
        int sea = getSeaLevel();
        int chunkX = chunk.getPos().x;
        int chunkZ = chunk.getPos().z;
        double[][][] columns = new double[chunkCountX + 1][chunkCountZ + 1][];
        for (int cx = 0; cx <= chunkCountX; cx++) {
            for (int cz = 0; cz <= chunkCountZ; cz++) columns[cx][cz] = makeAndFillNoiseColumn(chunkX * chunkCountX + cx, chunkZ * chunkCountZ + cz);
        }
        Heightmap floor = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
        Heightmap surface = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        int minY = chunk.getMinBuildHeight();
        int top = Math.min(chunkCountY * chunkHeight, chunk.getMaxBuildHeight()) - 1;
        for (int y = top; y >= Math.max(0, minY); y--) {
            LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(y));
            int cell = y / chunkHeight;
            double dy = (y % chunkHeight) / (double) chunkHeight;
            for (int x = 0; x < 16; x++) {
                int cx = x / chunkWidth;
                double fx = (x % chunkWidth) / (double) chunkWidth;
                for (int z = 0; z < 16; z++) {
                    int cz = z / chunkWidth;
                    double fz = (z % chunkWidth) / (double) chunkWidth;
                    double[] c00 = columns[cx][cz];
                    double[] c10 = columns[cx + 1][cz];
                    double[] c01 = columns[cx][cz + 1];
                    double[] c11 = columns[cx + 1][cz + 1];
                    double density = Mth.lerp3(dy, fx, fz, c00[cell], c00[cell + 1], c10[cell], c10[cell + 1], c01[cell], c01[cell + 1], c11[cell], c11[cell + 1]);
                    BlockState state = density > 0.0D ? defaultBlock : y < sea ? defaultFluid : null;
                    if (state == null || state.isAir()) continue;
                    section.setBlockState(x, y & 15, z, state, false);
                    floor.update(x, y, z, state);
                    surface.update(x, y, z, state);
                }
            }
        }
    }

    /** 1.15's {@code getContribution}: how much a nearby structure piece raises a noise cell; the terrain does not bend to structures here. */
    protected static double getContribution(int x, int y, int z) {
        return 0.0;
    }
}
