package org.kylebeep.legacyconnector.v1_16_5.world;

import com.mojang.serialization.Codec;
import java.util.BitSet;
import java.util.Random;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.ConstantFloat;
import net.minecraft.util.valueproviders.TrapezoidFloat;
import net.minecraft.util.valueproviders.UniformFloat;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.CarvingMask;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.carver.CanyonCarverConfiguration;
import net.minecraft.world.level.levelgen.carver.CarverConfiguration;
import net.minecraft.world.level.levelgen.carver.CarverDebugSettings;
import net.minecraft.world.level.levelgen.carver.CarvingContext;
import net.minecraft.world.level.levelgen.carver.CaveCarverConfiguration;
import net.minecraft.world.level.levelgen.carver.ConfiguredWorldCarver;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.ProbabilityFeatureConfiguration;
import net.minecraft.world.level.levelgen.heightproviders.BiasedToBottomHeight;
import net.minecraft.world.level.levelgen.heightproviders.HeightProvider;
import org.apache.commons.lang3.mutable.MutableBoolean;
import org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182;
import org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192;

/**
 * The super class of a 1.16 mod's carver (forward stage A1; the loader's {@code Carver1165Pass} puts it in place of {@code WorldCarver}).
 * 1.16 asked a carver {@code isStartChunk(Random, chunkX, chunkZ, config)} and {@code carve(chunk, biomes, Random, seaLevel, chunkX, chunkZ,
 * originChunkX, originChunkZ, BitSet carvingMask, config)}; 1.17 replaced both. This class answers 1.21's calls with the mod's 1.16 ones: the
 * chunk and its biomes, a {@link Random} of the call's random, the carving mask as 1.16's bit set (copied back), and the configuration itself
 * (1.21's carver configuration is a {@link ProbabilityFeatureConfiguration}, 1.16's usual carver configuration, so the mod reads its
 * {@code probability}).
 */
public class WorldCarver1165 extends WorldCarver<CarverConfiguration> {
    /** 1.16's sea level (the carve context does not carry the dimension's). */
    private static final int SEA_LEVEL = 63;

    /** 1.16's {@code genHeight}: the top of what the carver carves (256 for the overworld carvers). */
    protected final int genHeight;

    /**
     * 1.16's {@code replaceableBlocks}: the blocks {@link #canReplaceBlock(BlockState)} carves, set in the constructor and changed by mods (add
     * their stone, or put a copy back). 1.16's list, plus deepslate and tuff: 1.21.1 puts them where 1.16 had stone (y 0 to 8).
     */
    protected java.util.Set<Block> replaceableBlocks = new java.util.HashSet<>(java.util.List.of(Blocks.STONE, Blocks.GRANITE, Blocks.DIORITE,
            Blocks.ANDESITE, Blocks.DIRT, Blocks.COARSE_DIRT, Blocks.PODZOL, Blocks.GRASS_BLOCK, Blocks.TERRACOTTA, Blocks.WHITE_TERRACOTTA,
            Blocks.ORANGE_TERRACOTTA, Blocks.MAGENTA_TERRACOTTA, Blocks.LIGHT_BLUE_TERRACOTTA, Blocks.YELLOW_TERRACOTTA, Blocks.LIME_TERRACOTTA,
            Blocks.PINK_TERRACOTTA, Blocks.GRAY_TERRACOTTA, Blocks.LIGHT_GRAY_TERRACOTTA, Blocks.CYAN_TERRACOTTA, Blocks.PURPLE_TERRACOTTA,
            Blocks.BLUE_TERRACOTTA, Blocks.BROWN_TERRACOTTA, Blocks.GREEN_TERRACOTTA, Blocks.RED_TERRACOTTA, Blocks.BLACK_TERRACOTTA, Blocks.SANDSTONE,
            Blocks.RED_SANDSTONE, Blocks.MYCELIUM, Blocks.SNOW, Blocks.PACKED_ICE, Blocks.DEEPSLATE, Blocks.TUFF));

    /** The 1.16 constructor's codec (of the mod's configuration) is not the configured carver's: 1.21's configuration is. */
    public WorldCarver1165(Codec<?> legacyCodec) {
        this(legacyCodec, 256);
    }

    /** 1.16's {@code WorldCarver(codec, genHeight)}: 1.21 reaches eight chunks around every chunk. */
    public WorldCarver1165(Codec<?> legacyCodec, int genHeight) {
        super(configCodec(legacyCodec));
        this.genHeight = genHeight;
    }

    // ---- 1.14.4's and 1.15.2's shapes --------------------------------------------------------------------------------------------------

    /** Bits of {@link #older}: the step a mod's class wrote in the shape of a version before 1.16. */
    static final int CARVE = 1, SPHERE = 2, BLOCK_1144 = 4, BLOCK_1152 = 8, ROOM = 16, TUNNEL = 32;

    /**
     * Which steps the mod's class overrides in an older shape: 1.14.4 passed no biomes, and before 1.16 the opened surface was an {@code AtomicBoolean}. The
     * layer asks those overrides ({@link #carveStep}, {@link #sphere}, {@link #block}, ...); the older shape here is what their super calls and calls reach.
     */
    final int older = OLDER.get(getClass());

    /** Where the mod's classes end: these declare every shape themselves. */
    private static final java.util.Set<Class<?>> STAND_INS = java.util.Set.of(WorldCarver1165.class, CaveWorldCarver1165.class, CanyonWorldCarver1165.class,
            NetherWorldCarver1165.class, UnderwaterCaveWorldCarver1165.class, UnderwaterCanyonWorldCarver1165.class);

    private static final ClassValue<Integer> OLDER = new ClassValue<>() {
        @Override
        protected Integer computeValue(Class<?> type) {
            int bits = 0;
            for (Class<?> c = type; c != null && !STAND_INS.contains(c); c = c.getSuperclass()) {
                for (org.kylebeep.legacyconnector.util.OwnMethods.Sig m : org.kylebeep.legacyconnector.util.OwnMethods.of(c)) {
                    int count = m.count();
                    boolean biomes = m.takes(1, Function.class);
                    if (count < 2 || !m.takes(0, ChunkAccess.class)) continue;
                    switch (m.name()) {
                        case "carve" -> bits |= !biomes && count == 9 ? CARVE : 0;
                        case "carveSphere" -> bits |= !biomes && count == 11 ? SPHERE : 0;
                        case "carveBlock" -> bits |= !m.takes(count - 1, AtomicBoolean.class) ? 0 : biomes ? BLOCK_1152 : BLOCK_1144;
                        case "genRoom" -> bits |= !biomes && count == 11 ? ROOM : 0;
                        case "genTunnel" -> bits |= !biomes && count == 15 ? TUNNEL : 0;
                        default -> { }
                    }
                }
            }
            return bits;
        }
    };

    /** The biomes of a chunk, for an older call that names none. */
    static Function<BlockPos, Biome> biomesOf(ChunkAccess chunk) {
        return pos -> chunk.getNoiseBiome(pos.getX() >> 2, pos.getY() >> 2, pos.getZ() >> 2).value();
    }

    /** The carving, in the shape the mod's class wrote it. */
    final boolean carveStep(ChunkAccess chunk, Function<BlockPos, Biome> biomes, Random random, int seaLevel, int chunkX, int chunkZ, int originChunkX,
            int originChunkZ, BitSet carvingMask, CarverConfiguration config) {
        return (older & CARVE) != 0 ? carve(chunk, random, seaLevel, chunkX, chunkZ, originChunkX, originChunkZ, carvingMask, config)
                : carve(chunk, biomes, random, seaLevel, chunkX, chunkZ, originChunkX, originChunkZ, carvingMask, config);
    }

    /** 1.14.4's {@code carve(...)}. */
    public boolean carve(ChunkAccess chunk, Random random, int seaLevel, int chunkX, int chunkZ, int originChunkX, int originChunkZ, BitSet carvingMask,
            CarverConfiguration config) {
        return carve(chunk, biomesOf(chunk), random, seaLevel, chunkX, chunkZ, originChunkX, originChunkZ, carvingMask, config);
    }

    /** One sphere, in the shape the mod's class wrote it. */
    final boolean sphere(ChunkAccess chunk, Function<BlockPos, Biome> biomes, long seed, int seaLevel, int chunkX, int chunkZ, double x, double y, double z,
            double horizontalRadius, double verticalRadius, BitSet carvingMask) {
        return (older & SPHERE) != 0 ? carveSphere(chunk, seed, seaLevel, chunkX, chunkZ, x, y, z, horizontalRadius, verticalRadius, carvingMask)
                : carveSphere(chunk, biomes, seed, seaLevel, chunkX, chunkZ, x, y, z, horizontalRadius, verticalRadius, carvingMask);
    }

    /** 1.14.4's {@code carveSphere(...)}. */
    protected boolean carveSphere(ChunkAccess chunk, long seed, int seaLevel, int chunkX, int chunkZ, double x, double y, double z, double horizontalRadius,
            double verticalRadius, BitSet carvingMask) {
        return carveSphere(chunk, biomesOf(chunk), seed, seaLevel, chunkX, chunkZ, x, y, z, horizontalRadius, verticalRadius, carvingMask);
    }

    /** One block, in the shape the mod's class wrote it. */
    final boolean block(ChunkAccess chunk, Function<BlockPos, Biome> biomes, BitSet carvingMask, Random random, BlockPos.MutableBlockPos pos,
            BlockPos.MutableBlockPos above, BlockPos.MutableBlockPos below, int seaLevel, int chunkX, int chunkZ, int x, int z, int localX, int y, int localZ,
            MutableBoolean reachedSurface) {
        if ((older & (BLOCK_1144 | BLOCK_1152)) == 0) {
            return carveBlock(chunk, biomes, carvingMask, random, pos, above, below, seaLevel, chunkX, chunkZ, x, z, localX, y, localZ, reachedSurface);
        }
        AtomicBoolean surface = new AtomicBoolean(reachedSurface.isTrue());
        boolean carved = (older & BLOCK_1144) != 0
                ? carveBlock(chunk, carvingMask, random, pos, above, below, seaLevel, chunkX, chunkZ, x, z, localX, y, localZ, surface)
                : carveBlock(chunk, biomes, carvingMask, random, pos, above, below, seaLevel, chunkX, chunkZ, x, z, localX, y, localZ, surface);
        reachedSurface.setValue(surface.get());
        return carved;
    }

    /** 1.14.4's {@code carveBlock(...)}. */
    protected boolean carveBlock(ChunkAccess chunk, BitSet carvingMask, Random random, BlockPos.MutableBlockPos pos, BlockPos.MutableBlockPos above,
            BlockPos.MutableBlockPos below, int seaLevel, int chunkX, int chunkZ, int x, int z, int localX, int y, int localZ, AtomicBoolean reachedSurface) {
        return carveBlock(chunk, biomesOf(chunk), carvingMask, random, pos, above, below, seaLevel, chunkX, chunkZ, x, z, localX, y, localZ, reachedSurface);
    }

    /** 1.15.2's {@code carveBlock(...)}. */
    protected boolean carveBlock(ChunkAccess chunk, Function<BlockPos, Biome> biomes, BitSet carvingMask, Random random, BlockPos.MutableBlockPos pos,
            BlockPos.MutableBlockPos above, BlockPos.MutableBlockPos below, int seaLevel, int chunkX, int chunkZ, int x, int z, int localX, int y, int localZ,
            AtomicBoolean reachedSurface) {
        MutableBoolean surface = new MutableBoolean(reachedSurface.get());
        boolean carved = carveBlock(chunk, biomes, carvingMask, random, pos, above, below, seaLevel, chunkX, chunkZ, x, z, localX, y, localZ, surface);
        reachedSurface.set(surface.isTrue());
        return carved;
    }

    /**
     * The codec a configured carver of this carver reads its configuration with (data packs: {@code worldgen/configured_carver}): the mod's own, as in
     * 1.16. A configuration that is a 1.21 one stays (a mod's own configuration class extends {@code CarverConfiguration1165}); 1.16's probability
     * configuration becomes a carver configuration of that probability, as {@link #configured} makes in code. A carver without a codec reads 1.21's.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static Codec<CarverConfiguration> configCodec(Codec<?> legacyCodec) {
        if (legacyCodec == null) return CarverConfiguration.CODEC.codec();
        Codec<Object> own = (Codec<Object>) legacyCodec;
        return own.xmap(v -> v instanceof CarverConfiguration c ? c
                        : plain(v instanceof ProbabilityFeatureConfiguration p ? p.probability : 0.1F),
                c -> c);
    }

    /** 1.16's {@code isStartChunk(Random, chunkX, chunkZ, config)}: the mod overrides it. */
    public boolean isStartChunk(Random random, int chunkX, int chunkZ, CarverConfiguration config) {
        return false;
    }

    /** 1.16's {@code carve(...)}: the mod overrides it. */
    public boolean carve(ChunkAccess chunk, Function<BlockPos, Biome> biomes, Random random, int seaLevel, int chunkX, int chunkZ, int originChunkX,
            int originChunkZ, BitSet carvingMask, CarverConfiguration config) {
        return false;
    }

    @Override
    public boolean isStartChunk(CarverConfiguration config, RandomSource random) {
        // 1.21 seeds the random per chunk and does not name it; 1.16 carvers use the coordinates only for that seeding
        return isStartChunk(Random1182.random(random), 0, 0, config);
    }

    @Override
    public boolean carve(CarvingContext context, CarverConfiguration config, ChunkAccess chunk, Function<BlockPos, Holder<Biome>> biomes,
            RandomSource random, Aquifer aquifer, ChunkPos source, CarvingMask mask) {
        if (chunk.isUpgrading()) return false; // land of an older game: only its new depths are made, and these carvers dig from 0 up
        // 1.16 kept one set of visited blocks for all carvers of the chunk's step: a block one carver passed, opened or not, stays shut for the next
        BitSet before = bits(mask, chunk.getMinBuildHeight());
        BitSet bits = (BitSet) before.clone();
        ChunkPos target = chunk.getPos();
        boolean carved = carveStep(chunk, pos -> biomes.apply(pos).value(), Random1182.random(random), SEA_LEVEL, source.x, source.z, target.x, target.z,
                bits, config);
        bits.andNot(before);
        copy(bits, mask, chunk.getMinBuildHeight(), chunk.getMaxBuildHeight());
        return carved;
    }

    /** 1.21's carving mask (the same order of bits, from the chunk's floor) as 1.16's, which begins at y 0: a layer of 256 blocks is four longs. */
    static BitSet bits(CarvingMask mask, int minY) {
        long[] words = mask.toArray();
        int below = -minY * 4;
        if (below >= words.length) return new BitSet(65536);
        if (below >= 0) return BitSet.valueOf(java.util.Arrays.copyOfRange(words, below, words.length));
        long[] moved = new long[words.length - below];
        System.arraycopy(words, 0, moved, -below, words.length);
        return BitSet.valueOf(moved);
    }

    /** 1.16's carving mask (index {@code x | z << 4 | y << 8}, y from 0) into 1.21's. */
    static void copy(BitSet bits, CarvingMask mask, int minY, int maxY) {
        for (int i = bits.nextSetBit(0); i >= 0; i = bits.nextSetBit(i + 1)) {
            int y = i >> 8;
            if (y < minY || y >= maxY) continue;
            mask.set(i & 15, y, (i >> 4) & 15);
        }
    }

    // ---- 1.16's carving helpers (a mod's carver calls carveSphere and overrides skip, carveBlock, canReplaceBlock) ---------------------

    /**
     * 1.16's {@code carveSphere(chunk, biomes, seed, seaLevel, chunkX, chunkZ, x, y, z, horizontalRadius, verticalRadius, carvingMask)}: carves the
     * ellipsoid's part inside the chunk, block by block through {@link #carveBlock}, skipping what {@link #skip} rejects and stopping at water.
     */
    protected boolean carveSphere(ChunkAccess chunk, Function<BlockPos, Biome> biomes, long seed, int seaLevel, int chunkX, int chunkZ, double x, double y,
            double z, double horizontalRadius, double verticalRadius, BitSet carvingMask) {
        Random random = new Random(seed + (long) chunkX + (long) chunkZ);
        double centerX = chunkX * 16 + 8;
        double centerZ = chunkZ * 16 + 8;
        if (x < centerX - 16.0 - horizontalRadius * 2.0 || z < centerZ - 16.0 - horizontalRadius * 2.0 || x > centerX + 16.0 + horizontalRadius * 2.0
                || z > centerZ + 16.0 + horizontalRadius * 2.0) return false;
        int minX = Math.max(Mth.floor(x - horizontalRadius) - chunkX * 16 - 1, 0);
        int maxX = Math.min(Mth.floor(x + horizontalRadius) - chunkX * 16 + 1, 16);
        int minY = Math.max(Mth.floor(y - verticalRadius) - 1, Math.max(1, chunk.getMinBuildHeight() + 1));
        int maxY = Math.min(Mth.floor(y + verticalRadius) + 1, Math.min(genHeight - 8, chunk.getMaxBuildHeight() - 1));
        int minZ = Math.max(Mth.floor(z - horizontalRadius) - chunkZ * 16 - 1, 0);
        int maxZ = Math.min(Mth.floor(z + horizontalRadius) - chunkZ * 16 + 1, 16);
        if (hasWater(chunk, chunkX, chunkZ, minX, maxX, minY, maxY, minZ, maxZ)) return false;
        boolean carved = false;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos above = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos below = new BlockPos.MutableBlockPos();
        for (int localX = minX; localX < maxX; localX++) {
            int worldX = localX + chunkX * 16;
            double dx = (worldX + 0.5 - x) / horizontalRadius;
            for (int localZ = minZ; localZ < maxZ; localZ++) {
                int worldZ = localZ + chunkZ * 16;
                double dz = (worldZ + 0.5 - z) / horizontalRadius;
                if (dx * dx + dz * dz >= 1.0) continue;
                MutableBoolean surface = new MutableBoolean(false);
                for (int worldY = maxY; worldY > minY; worldY--) {
                    double dy = (worldY - 0.5 - y) / verticalRadius;
                    if (!skip(dx, dy, dz, worldY)) {
                        carved |= block(chunk, biomes, carvingMask, random, pos, above, below, seaLevel, chunkX, chunkZ, worldX, worldZ, localX, worldY,
                                localZ, surface);
                    }
                }
            }
        }
        return carved;
    }

    /** 1.16's {@code skip(dx, dy, dz, y)}: whether the point of the ellipsoid stays (the mod's carver decides; outside the unit sphere by default). */
    protected boolean skip(double dx, double dy, double dz, int y) {
        return dx * dx + dy * dy + dz * dz >= 1.0;
    }

    /**
     * 1.16's {@code carveBlock(...)}: air (lava below y 11), grass back on the dirt below where the cave opened the surface. The carving mask is 1.16's
     * ({@code x | z << 4 | y << 8}); heights below 0 are left alone (1.16 had none).
     */
    protected boolean carveBlock(ChunkAccess chunk, Function<BlockPos, Biome> biomes, BitSet carvingMask, Random random, BlockPos.MutableBlockPos pos,
            BlockPos.MutableBlockPos above, BlockPos.MutableBlockPos below, int seaLevel, int chunkX, int chunkZ, int x, int z, int localX, int y, int localZ,
            MutableBoolean reachedSurface) {
        if (y < 0) return false;
        int index = localX | localZ << 4 | y << 8;
        if (carvingMask.get(index)) return false;
        carvingMask.set(index);
        pos.set(x, y, z);
        BlockState state = chunk.getBlockState(pos);
        BlockState stateAbove = chunk.getBlockState(above.setWithOffset(pos, Direction.UP));
        if (state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.MYCELIUM)) reachedSurface.setTrue();
        if (!canReplaceBlock(state, stateAbove)) return false;
        if (y < 11) {
            chunk.setBlockState(pos, Blocks.LAVA.defaultBlockState(), false);
        } else {
            chunk.setBlockState(pos, Blocks.CAVE_AIR.defaultBlockState(), false);
            if (reachedSurface.isTrue()) {
                below.setWithOffset(pos, Direction.DOWN);
                if (chunk.getBlockState(below).is(Blocks.DIRT)) chunk.setBlockState(below, topMaterial(biomes.apply(pos)), false);
            }
        }
        return true;
    }

    /** The top block of the biome's surface builder, which 1.16 put on dirt a cave opened; grass for a biome without a 1.16 builder. */
    private static BlockState topMaterial(Biome biome) {
        org.kylebeep.legacyconnector.v1_16_5.migrate.ConfiguredSurfaceBuilder1165 surface = biome == null ? null : BiomeTerrain1165.surfaceOf(biome);
        BlockState top = surface == null || surface.config() == null ? null : surface.config().getTopMaterial();
        return top == null ? Blocks.GRASS_BLOCK.defaultBlockState() : top;
    }

    /**
     * 1.16's {@code canReach(chunkX, chunkZ, x, z, branch, branchCount, width)}: whether a tunnel at (x, z) with that many steps left can still reach the
     * chunk being carved (1.18 made it static over a chunk position); a mod's carver skips the rest of a tunnel that cannot.
     */
    protected boolean canReach(int chunkX, int chunkZ, double x, double z, int branch, int branchCount, float width) {
        double dx = x - (chunkX * 16 + 8);
        double dz = z - (chunkZ * 16 + 8);
        double left = branchCount - branch;
        double reach = width + 2.0F + 16.0F;
        return dx * dx + dz * dz - left * left <= reach * reach;
    }

    /** The answer of {@link #canReplaceBlock(BlockState)} here, for a mod's call of it ({@code Carvers1182}), which may come from its own override. */
    public final boolean replaces(BlockState state) {
        return replaceableBlocks.contains(state.getBlock());
    }

    /** 1.16's {@code canReplaceBlock(state)}: one of the carver's {@link #replaceableBlocks}. */
    protected boolean canReplaceBlock(BlockState state) {
        return replaceableBlocks.contains(state.getBlock());
    }

    /** 1.16's {@code canReplaceBlock(state, above)}: also sand and gravel with no water above. */
    protected boolean canReplaceBlock(BlockState state, BlockState above) {
        return canReplaceBlock(state) || (state.is(Blocks.SAND) || state.is(Blocks.GRAVEL)) && !above.getFluidState().is(FluidTags.WATER);
    }

    /** 1.16's {@code hasWater(...)}: whether one of the carver's {@code liquids} (water itself, no mod's fluid) touches the box's walls, floor or ceiling (a cave stops there). */
    protected boolean hasWater(ChunkAccess chunk, int chunkX, int chunkZ, int minX, int maxX, int minY, int maxY, int minZ, int maxZ) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = minX; x < maxX; x++) {
            for (int z = minZ; z < maxZ; z++) {
                for (int y = minY - 1; y <= maxY + 1; y++) {
                    if (liquids.contains(chunk.getFluidState(pos.set(x + chunkX * 16, y, z + chunkZ * 16)).getType())) return true;
                    if (y != maxY + 1 && x != minX && x != maxX - 1 && z != minZ && z != maxZ - 1) y = maxY;
                }
            }
        }
        return false;
    }

    // ---- configured(config) of 1.16 code ---------------------------------------------------------------------------------------------

    /**
     * 1.16's {@code carver.configured(config)}: 1.16's carver configuration was any {@code CarverConfiguration}, mostly a
     * {@link ProbabilityFeatureConfiguration}, which 1.21's carvers no longer take. A mod's carver gets a carver configuration of that
     * probability (its own code carves), the game's carvers the 1.18 configuration with 1.16's heights and shapes.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static ConfiguredWorldCarver<?> configured(WorldCarver<?> carver, Object config) {
        if (carver instanceof org.kylebeep.legacyconnector.v1_13_2.world.Carver1132<?> older) {
            // 1.13.2's carvers take any feature configuration and get the very one back
            return new ConfiguredWorldCarver(older, new org.kylebeep.legacyconnector.v1_13_2.world.CarverConfig1132((FeatureConfiguration) config));
        }
        float p = config instanceof ProbabilityFeatureConfiguration probability ? probability.probability : 0.1F;
        if (carver == WorldCarver.CAVE) return WorldCarver.CAVE.configured(cave(p, false));
        if (carver == WorldCarver.NETHER_CAVE) return WorldCarver.NETHER_CAVE.configured(cave(p, true));
        if (carver == WorldCarver.CANYON) return WorldCarver.CANYON.configured(canyon(p));
        CarverConfiguration c = config instanceof CarverConfiguration own ? own : plain(p);
        return new ConfiguredWorldCarver(carver, c);
    }

    static HolderSet<Block> replaceable(boolean nether) {
        return BuiltinRegistries1192.tag(Registries.BLOCK, nether ? BlockTags.NETHER_CARVER_REPLACEABLES : BlockTags.OVERWORLD_CARVER_REPLACEABLES);
    }

    /** 1.16's cave height: {@code nextInt(nextInt(120) + 8)}. */
    private static HeightProvider caveHeight() {
        return BiasedToBottomHeight.of(VerticalAnchor.absolute(0), VerticalAnchor.absolute(127), 8);
    }

    static CarverConfiguration plain(float probability) {
        return new CarverConfiguration(probability, caveHeight(), ConstantFloat.of(1.0F), VerticalAnchor.aboveBottom(10), CarverDebugSettings.DEFAULT,
                replaceable(false));
    }

    static CaveCarverConfiguration cave(float probability, boolean nether) {
        return new CaveCarverConfiguration(probability, caveHeight(), ConstantFloat.of(nether ? 0.5F : 1.0F), VerticalAnchor.aboveBottom(10),
                CarverDebugSettings.DEFAULT, replaceable(nether), ConstantFloat.of(1.0F), ConstantFloat.of(1.0F), ConstantFloat.of(-0.7F));
    }

    /** 1.16's canyon: {@code y = nextInt(nextInt(40) + 8) + 20}, thickness {@code (nextFloat() * 2 + nextFloat()) * 2}. */
    static CanyonCarverConfiguration canyon(float probability) {
        return new CanyonCarverConfiguration(probability, BiasedToBottomHeight.of(VerticalAnchor.absolute(20), VerticalAnchor.absolute(67), 8),
                ConstantFloat.of(3.0F), VerticalAnchor.aboveBottom(10), CarverDebugSettings.DEFAULT, replaceable(false), UniformFloat.of(-0.125F, 0.125F),
                new CanyonCarverConfiguration.CanyonShapeConfiguration(UniformFloat.of(0.75F, 1.0F), TrapezoidFloat.of(0.0F, 6.0F, 2.0F), 3, UniformFloat.of(0.75F, 1.0F), 1.0F, 0.0F));
    }
}
