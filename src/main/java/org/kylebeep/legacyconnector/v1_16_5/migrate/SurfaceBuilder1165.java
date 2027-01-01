package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.util.Random;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;

/**
 * 1.16's {@code SurfaceBuilder} (and {@code DefaultSurfaceBuilder}). 1.18 replaced per-biome surface builders by the dimension's surface rules; a
 * mod's own builder still lays its surface: the layer's surface rule {@code legacyconnector:surface_builder_1165} ({@code LegacySurfaceRule1165})
 * calls {@link #apply} once per column, on the chunk as the noise left it, as 1.16 did. The vanilla builders keep 1.16's code here (mods call
 * {@code SurfaceBuilder.DEFAULT.apply(...)} from their own).
 */
public class SurfaceBuilder1165 {
    /** Until 1.15 (1.16 dropped both). */
    public static final SurfaceBuilderConfig1165 CONFIG_EMPTY = config(Blocks.AIR, Blocks.AIR, Blocks.AIR);
    public static final SurfaceBuilderConfig1165 CONFIG_DIRT = config(Blocks.DIRT, Blocks.DIRT, Blocks.GRAVEL);
    public static final SurfaceBuilderConfig1165 CONFIG_PODZOL = config(Blocks.PODZOL, Blocks.DIRT, Blocks.GRAVEL);
    public static final SurfaceBuilderConfig1165 CONFIG_GRAVEL = config(Blocks.GRAVEL, Blocks.GRAVEL, Blocks.GRAVEL);
    public static final SurfaceBuilderConfig1165 CONFIG_GRASS = config(Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.GRAVEL);
    public static final SurfaceBuilderConfig1165 CONFIG_STONE = config(Blocks.STONE, Blocks.STONE, Blocks.GRAVEL);
    public static final SurfaceBuilderConfig1165 CONFIG_COARSE_DIRT = config(Blocks.COARSE_DIRT, Blocks.DIRT, Blocks.GRAVEL);
    public static final SurfaceBuilderConfig1165 CONFIG_DESERT = config(Blocks.SAND, Blocks.SAND, Blocks.GRAVEL);
    public static final SurfaceBuilderConfig1165 CONFIG_OCEAN_SAND = config(Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.SAND);
    public static final SurfaceBuilderConfig1165 CONFIG_FULL_SAND = config(Blocks.SAND, Blocks.SAND, Blocks.SAND);
    public static final SurfaceBuilderConfig1165 CONFIG_BADLANDS = config(Blocks.RED_SAND, Blocks.WHITE_TERRACOTTA, Blocks.GRAVEL);
    public static final SurfaceBuilderConfig1165 CONFIG_MYCELIUM = config(Blocks.MYCELIUM, Blocks.DIRT, Blocks.GRAVEL);
    public static final SurfaceBuilderConfig1165 CONFIG_HELL = config(Blocks.NETHERRACK, Blocks.NETHERRACK, Blocks.NETHERRACK);
    public static final SurfaceBuilderConfig1165 CONFIG_CRIMSON_FOREST = config(Blocks.CRIMSON_NYLIUM, Blocks.NETHERRACK, Blocks.NETHER_WART_BLOCK);
    public static final SurfaceBuilderConfig1165 CONFIG_WARPED_FOREST = config(Blocks.WARPED_NYLIUM, Blocks.NETHERRACK, Blocks.WARPED_WART_BLOCK);
    public static final SurfaceBuilderConfig1165 CONFIG_SOUL_SAND_VALLEY = config(Blocks.SOUL_SAND, Blocks.SOUL_SOIL, Blocks.GRAVEL);
    public static final SurfaceBuilderConfig1165 CONFIG_BASALT_DELTAS = config(Blocks.BLACKSTONE, Blocks.BASALT, Blocks.MAGMA_BLOCK);
    public static final SurfaceBuilderConfig1165 CONFIG_THEEND = config(Blocks.END_STONE, Blocks.END_STONE, Blocks.END_STONE);

    public static final SurfaceBuilder1165 DEFAULT = new SurfaceBuilder1165("default");
    public static final SurfaceBuilder1165 MOUNTAIN = new SurfaceBuilder1165("mountain");
    public static final SurfaceBuilder1165 SHATTERED_SAVANNA = new SurfaceBuilder1165("shattered_savanna");
    public static final SurfaceBuilder1165 GRAVELLY_MOUNTAIN = new SurfaceBuilder1165("gravelly_mountain");
    public static final SurfaceBuilder1165 GIANT_TREE_TAIGA = new SurfaceBuilder1165("giant_tree_taiga");
    public static final SurfaceBuilder1165 SWAMP = new SurfaceBuilder1165("swamp");
    /** 1.16's badlands bands (BadlandsSurfaceBuilder1165). */
    public static final SurfaceBuilder1165 BADLANDS = new BadlandsSurfaceBuilder1165("badlands");
    public static final SurfaceBuilder1165 WOODED_BADLANDS = new WoodedBadlandsSurfaceBuilder1165("wooded_badlands");
    public static final SurfaceBuilder1165 ERODED_BADLANDS = new SurfaceBuilder1165("eroded_badlands");
    public static final SurfaceBuilder1165 FROZEN_OCEAN = new SurfaceBuilder1165("frozen_ocean");
    public static final SurfaceBuilder1165 NETHER = new SurfaceBuilder1165("nether");
    public static final SurfaceBuilder1165 NETHER_FOREST = new SurfaceBuilder1165("nether_forest");
    public static final SurfaceBuilder1165 SOUL_SAND_VALLEY = new SurfaceBuilder1165("soul_sand_valley");
    public static final SurfaceBuilder1165 BASALT_DELTAS = new SurfaceBuilder1165("basalt_deltas");
    public static final SurfaceBuilder1165 NOPE = new SurfaceBuilder1165("nope");

    private final String name;

    private com.mojang.serialization.Codec<?> configCodec = SurfaceBuilderConfig1165.CODEC;

    /** The codec of this builder's configuration in a data file: the one its constructor was given, else the usual three blocks. */
    public com.mojang.serialization.Codec<?> configCodec() {
        return configCodec;
    }

    /** 1.16's constructor took the config codec; a mod's subclass passes one. */
    public SurfaceBuilder1165(Object codec) {
        this.name = codec instanceof String s ? s : getClass().getName();
        if (codec instanceof com.mojang.serialization.Codec<?> c) configCodec = c;
    }

    /** 1.16 {@code new SurfaceBuilder(codec)} as a mod's subclass calls it. */
    public SurfaceBuilder1165(com.mojang.serialization.Codec<?> codec) {
        this((Object) codec);
    }

    /** The vanilla builder of a 1.16 type name ({@code mountain}), or null. */
    public static SurfaceBuilder1165 vanilla(String name) {
        try {
            if (SurfaceBuilder1165.class.getField(name.toUpperCase(java.util.Locale.ROOT)).get(null) instanceof SurfaceBuilder1165 b) return b;
        } catch (ReflectiveOperationException e) {
            // not a vanilla builder
        }
        return null;
    }

    /** The 1.16 id of a vanilla builder ({@code minecraft:mountain}), or null for a mod's. */
    public static net.minecraft.resources.ResourceLocation vanillaId(SurfaceBuilder1165 builder) {
        return vanilla(builder.name) == builder ? net.minecraft.resources.ResourceLocation.withDefaultNamespace(builder.name) : null;
    }

    private volatile Long lc$seeded;

    /**
     * {@link #initNoise} once for each seed, by one thread at a time. 1.16 called it for every column, on the one thread that laid surfaces; builders make
     * their noises anew when the seed is another and keep them in fields. Several threads lay surfaces here, and none may read half made noises.
     */
    final void lc$seed(long seed) {
        Long seeded = lc$seeded;
        if (seeded != null && seeded == seed) return;
        synchronized (this) {
            if (lc$seeded != null && lc$seeded == seed) return;
            initNoise(seed);
            lc$seeded = seed;
        }
    }

    /** 1.16 {@code initNoise(seed)}: called before every {@link #apply}; builders with their own noise (badlands bands) seed it here. */
    public void initNoise(long seed) {
    }

    /**
     * 1.16 {@code apply(random, chunk, biome, x, z, height, noise, defaultBlock, defaultFluid, seaLevel, seed, config)}: lays the surface of the
     * column (x, z) from {@code height} down. {@code noise} is 1.16's surface noise (about -8 to 8). The vanilla builders as 1.16 had them; the
     * builders 1.21 surface rules already draw (eroded badlands, nether, ...) lay the default pattern with their blocks.
     */
    public void apply(Random random, ChunkAccess chunk, Biome biome, int x, int z, int height, double noise, BlockState defaultBlock,
            BlockState defaultFluid, int seaLevel, long seed, SurfaceBuilderConfiguration1165 config) {
        lay(random, chunk, biome, x, z, height, noise, defaultBlock, defaultFluid, seaLevel, config);
    }

    /** 1.16 {@code DefaultSurfaceBuilder.apply(...)} with its own configuration type: what a mod's builder that extends it names in {@code super.apply}. */
    public void apply(Random random, ChunkAccess chunk, Biome biome, int x, int z, int height, double noise, BlockState defaultBlock,
            BlockState defaultFluid, int seaLevel, long seed, SurfaceBuilderConfig1165 config) {
        lay(random, chunk, biome, x, z, height, noise, defaultBlock, defaultFluid, seaLevel, config);
    }

    /**
     * 1.17's {@code apply}: the lowest surface level stands before the seed (0 in each of the game's own dimensions). The layer calls this form: a 1.17
     * mod's builder overrides it, and one made for an older game gets its own form from here.
     */
    public void apply(Random random, ChunkAccess chunk, Biome biome, int x, int z, int height, double noise, BlockState defaultBlock,
            BlockState defaultFluid, int seaLevel, int minSurfaceLevel, long seed, SurfaceBuilderConfiguration1165 config) {
        apply(random, chunk, biome, x, z, height, noise, defaultBlock, defaultFluid, seaLevel, seed, config);
    }

    /** 1.17's {@code apply} with the base configuration type: what a mod's builder that extends one of the game's names in {@code super.apply}. */
    public void apply(Random random, ChunkAccess chunk, Biome biome, int x, int z, int height, double noise, BlockState defaultBlock,
            BlockState defaultFluid, int seaLevel, int minSurfaceLevel, long seed, SurfaceBuilderConfig1165 config) {
        apply(random, chunk, biome, x, z, height, noise, defaultBlock, defaultFluid, seaLevel, seed, config);
    }

    /** 1.17 {@code DefaultSurfaceBuilder.apply(..., top, under, underwater, seaLevel, minSurfaceLevel)}. */
    public void apply(Random random, ChunkAccess chunk, Biome biome, int x, int z, int height, double noise, BlockState defaultBlock,
            BlockState defaultFluid, BlockState topMaterial, BlockState underMaterial, BlockState underwaterMaterial, int seaLevel, int minSurfaceLevel) {
        apply(random, chunk, biome, x, z, height, noise, defaultBlock, defaultFluid, topMaterial, underMaterial, underwaterMaterial, seaLevel);
    }

    private void lay(Random random, ChunkAccess chunk, Biome biome, int x, int z, int height, double noise, BlockState defaultBlock,
            BlockState defaultFluid, int seaLevel, SurfaceBuilderConfiguration1165 config) {
        SurfaceBuilderConfiguration1165 c = switch (name) {
            case "nope" -> null;
            case "mountain" -> noise > 1.0D ? CONFIG_STONE : config;
            case "shattered_savanna" -> noise > 1.75D ? CONFIG_STONE : noise > -0.5D ? CONFIG_COARSE_DIRT : config;
            case "gravelly_mountain" -> noise < -1.0D || noise > 2.0D ? CONFIG_GRAVEL : noise > 1.0D ? CONFIG_STONE : config;
            case "giant_tree_taiga" -> noise > 1.75D ? CONFIG_COARSE_DIRT : noise > -0.95D ? CONFIG_PODZOL : config;
            default -> config;
        };
        if (c == null) return;
        BlockState underwater = c instanceof SurfaceBuilderConfig1165 b ? b.getUnderwaterMaterial() : c.getUnderMaterial();
        apply(random, chunk, biome, x, z, height, noise, defaultBlock, defaultFluid, c.getTopMaterial(), c.getUnderMaterial(), underwater, seaLevel);
    }

    /**
     * 1.16 {@code DefaultSurfaceBuilder.apply(..., top, under, underwater, seaLevel)}: top and under blocks a noise-given depth deep over the default
     * block, the underwater block deep below sea level, ice or the fluid on a bare surface under sea level, sandstone under sand.
     */
    public void apply(Random random, ChunkAccess chunk, Biome biome, int x, int z, int height, double noise, BlockState defaultBlock,
            BlockState defaultFluid, BlockState topMaterial, BlockState underMaterial, BlockState underwaterMaterial, int seaLevel) {
        BlockState top = topMaterial;
        BlockState under = underMaterial;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int depth = -1;
        int thickness = (int) (noise / 3.0D + 3.0D + random.nextDouble() * 0.25D);
        int cx = x & 15;
        int cz = z & 15;
        for (int y = height; y >= chunk.getMinBuildHeight(); --y) {
            pos.set(cx, y, cz);
            BlockState current = chunk.getBlockState(pos);
            if (current.isAir()) {
                depth = -1;
            } else if (current.is(defaultBlock.getBlock())) {
                if (depth == -1) {
                    if (thickness <= 0) {
                        top = Blocks.AIR.defaultBlockState();
                        under = defaultBlock;
                    } else if (y >= seaLevel - 4 && y <= seaLevel + 1) {
                        top = topMaterial;
                        under = underMaterial;
                    }
                    if (y < seaLevel && (top == null || top.isAir())) {
                        top = biome.coldEnoughToSnow(pos.set(x, y, z)) ? Blocks.ICE.defaultBlockState() : defaultFluid;
                        pos.set(cx, y, cz);
                    }
                    depth = thickness;
                    if (y >= seaLevel - 1) {
                        chunk.setBlockState(pos, top, false);
                    } else if (y < seaLevel - 7 - thickness) {
                        top = Blocks.AIR.defaultBlockState();
                        under = defaultBlock;
                        chunk.setBlockState(pos, underwaterMaterial, false);
                    } else {
                        chunk.setBlockState(pos, under, false);
                    }
                } else if (depth > 0) {
                    --depth;
                    chunk.setBlockState(pos, under, false);
                    if (depth == 0 && under.is(Blocks.SAND) && thickness > 1) {
                        depth = random.nextInt(4) + Math.max(0, y - 63);
                        under = under.is(Blocks.RED_SAND) ? Blocks.RED_SANDSTONE.defaultBlockState() : Blocks.SANDSTONE.defaultBlockState();
                    }
                }
            }
        }
    }

    private static SurfaceBuilderConfig1165 config(Block top, Block under, Block underwater) {
        return new SurfaceBuilderConfig1165(top.defaultBlockState(), under.defaultBlockState(), underwater.defaultBlockState());
    }

    /** 1.16 {@code configured(config)}. */
    public ConfiguredSurfaceBuilder1165 configured(SurfaceBuilderConfiguration1165 config) {
        return new ConfiguredSurfaceBuilder1165(this, config);
    }

    /**
     * 1.16 {@code BiomeGenerationSettings.getSurfaceBuilder()}: the surface the settings were built with in code
     * ({@code Builder.surfaceBuilder}), else that of the world's biome with these settings (its own, or 1.16 vanilla's for a biome of the game), else
     * 1.16's default surface (grass).
     */
    public static Supplier<ConfiguredSurfaceBuilder1165> surfaceBuilderOf(BiomeGenerationSettings settings) {
        ConfiguredSurfaceBuilder1165 own = org.kylebeep.legacyconnector.v1_16_5.world.BiomeTerrain1165.surfaceOfSettings(settings);
        ConfiguredSurfaceBuilder1165 surface = own != null ? own : ConfiguredSurfaceBuilder1165.named("grass");
        return () -> surface;
    }

    /** 1.16 {@code BiomeGenerationSettings.getSurfaceBuilderConfig()}: the config of {@link #surfaceBuilderOf}. */
    public static SurfaceBuilderConfiguration1165 surfaceConfigOf(BiomeGenerationSettings settings) {
        ConfiguredSurfaceBuilder1165 own = org.kylebeep.legacyconnector.v1_16_5.world.BiomeTerrain1165.surfaceOfSettings(settings);
        return own != null && own.config != null ? own.config : CONFIG_GRASS;
    }

    @Override
    public String toString() {
        return "SurfaceBuilder[" + name + "]";
    }
}
