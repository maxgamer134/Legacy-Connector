package org.kylebeep.legacyconnector.v1_16_5.world;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.SurfaceRules;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ConfiguredSurfaceBuilder1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.SurfaceBuilder1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.SurfaceBuilderConfig1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.SurfaceBuilderConfiguration1165;

/**
 * Surface rule {@code legacyconnector:surface_builder_1165}: a 1.16 mod's own surface builder lays the surface of its biome, as in 1.16. The first
 * time the surface system asks for a block of a column, the builder runs once for the whole column on the chunk the noise filled ({@link
 * SurfaceBuilder1165#apply}, with 1.16's surface noise read from 1.21's, the column's height and the chunk's 1.16 random); the surface system reads
 * the chunk as it goes, so the blocks the builder laid stay, and every block it asks for in that column is answered with what the builder left.
 * With {@code builder} the builder registered under that id lays it with the given blocks; without, the biome's own builder from its code
 * ({@link BiomeTerrain1165#surface}). Answers null (the next rule decides) when there is no builder or it failed. A carver that dug through
 * grass asks for the block to put on the dirt below: that is the config's top block, as 1.16's carvers read it, and no builder runs.
 * <p>{@code overworld} is for 1.16 biomes in 1.21.1's own overworld, whose noise already holds caves and which is deepslate below: 1.16 carved its caves
 * after the surface, so the builder sees the column without them (it would lay gravel on every cave floor), and the stone it leaves becomes
 * deepslate where vanilla's does.
 * <p>{@code bedrock}: 1.16 put a dimension's bedrock down after the builders, over whatever they laid. The surface system asks no rule for a block
 * that is no longer the default one, so in a column a builder laid the bedrock of the settings is this rule's to place.
 * <p>{@code seed} is the seed of a 1.16 dimension's generator, which 1.16 made the surface noise from (the world's without one).
 */
public record LegacySurfaceRule1165(Optional<String> builder, Optional<BlockState> top, Optional<BlockState> under, Optional<BlockState> underwater,
        BlockState defaultBlock, BlockState defaultFluid, int seaLevel, boolean simplexSurfaceNoise, boolean overworld,
        Optional<Long> seed, Optional<Bedrock> bedrock) implements SurfaceRules.RuleSource {
    /** The lowest block of the bedrock floor and the highest of the roof (none: no bedrock there). */
    public record Bedrock(Optional<Integer> floor, Optional<Integer> roof) {
        static final com.mojang.serialization.Codec<Bedrock> CODEC = RecordCodecBuilder.create(i -> i.group(
                com.mojang.serialization.Codec.INT.optionalFieldOf("floor").forGetter(Bedrock::floor),
                com.mojang.serialization.Codec.INT.optionalFieldOf("roof").forGetter(Bedrock::roof)).apply(i, Bedrock::new));

        /** 1.16's {@code setBedrock} for one column: five layers each, a layer placed when its depth is at most {@code random.nextInt(5)}. */
        void place(ChunkAccess chunk, int x, int z, Random random) {
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            BlockState bedrock = net.minecraft.world.level.block.Blocks.BEDROCK.defaultBlockState();
            for (int i = 0; i < 5; i++) {
                if (roof.isPresent() && i <= random.nextInt(5)) set(chunk, pos.set(x, roof.get() - i, z), bedrock);
                if (floor.isPresent() && i <= random.nextInt(5)) set(chunk, pos.set(x, floor.get() + i, z), bedrock);
            }
        }

        private static void set(ChunkAccess chunk, BlockPos pos, BlockState state) {
            if (!chunk.isOutsideBuildHeight(pos.getY())) chunk.setBlockState(pos, state, false);
        }
    }

    public static final MapCodec<LegacySurfaceRule1165> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            com.mojang.serialization.Codec.STRING.optionalFieldOf("builder").forGetter(LegacySurfaceRule1165::builder),
            BlockState.CODEC.optionalFieldOf("top").forGetter(LegacySurfaceRule1165::top),
            BlockState.CODEC.optionalFieldOf("under").forGetter(LegacySurfaceRule1165::under),
            BlockState.CODEC.optionalFieldOf("underwater").forGetter(LegacySurfaceRule1165::underwater),
            BlockState.CODEC.fieldOf("default_block").forGetter(LegacySurfaceRule1165::defaultBlock),
            BlockState.CODEC.fieldOf("default_fluid").forGetter(LegacySurfaceRule1165::defaultFluid),
            com.mojang.serialization.Codec.INT.fieldOf("sea_level").forGetter(LegacySurfaceRule1165::seaLevel),
            com.mojang.serialization.Codec.BOOL.optionalFieldOf("simplex_surface_noise", true).forGetter(LegacySurfaceRule1165::simplexSurfaceNoise),
            com.mojang.serialization.Codec.BOOL.optionalFieldOf("overworld", false).forGetter(LegacySurfaceRule1165::overworld),
            com.mojang.serialization.Codec.LONG.optionalFieldOf("seed").forGetter(LegacySurfaceRule1165::seed),
            Bedrock.CODEC.optionalFieldOf("bedrock").forGetter(LegacySurfaceRule1165::bedrock))
            .apply(i, LegacySurfaceRule1165::new));

    /** The rule with 1.16's default surface noise (simplex, as the overworld's settings had it). */
    public LegacySurfaceRule1165(Optional<String> builder, Optional<BlockState> top, Optional<BlockState> under, Optional<BlockState> underwater,
            BlockState defaultBlock, BlockState defaultFluid, int seaLevel) {
        this(builder, top, under, underwater, defaultBlock, defaultFluid, seaLevel, true, false, Optional.empty(), Optional.empty());
    }

    private static final SurfaceRules.RuleSource DEEPSLATE = SurfaceRules.ifTrue(SurfaceRules.verticalGradient("deepslate",
            net.minecraft.world.level.levelgen.VerticalAnchor.absolute(0), net.minecraft.world.level.levelgen.VerticalAnchor.absolute(8)),
            SurfaceRules.state(net.minecraft.world.level.block.Blocks.DEEPSLATE.defaultBlockState()));

    static final KeyDispatchDataCodec<LegacySurfaceRule1165> DISPATCH = KeyDispatchDataCodec.of(CODEC);
    private static final Set<Object> FAILED = ConcurrentHashMap.newKeySet();

    @Override
    public KeyDispatchDataCodec<? extends SurfaceRules.RuleSource> codec() {
        return DISPATCH;
    }

    @Override
    public SurfaceRules.SurfaceRule apply(SurfaceRules.Context context) {
        return new Column(this, context);
    }

    /** The rule of one chunk: runs the builder once per column. */
    private static final class Column implements SurfaceRules.SurfaceRule {
        private final LegacySurfaceRule1165 rule;
        private final SurfaceRules.Context context;
        private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        private Random random;
        private Random bedrockRandom;
        private long seed;
        private long lastColumn = Long.MIN_VALUE;
        private boolean built;
        private final SurfaceRules.SurfaceRule deepslate;
        private Caves caves;
        private final ColumnBiome1165 ground;

        Column(LegacySurfaceRule1165 rule, SurfaceRules.Context context) {
            this.rule = rule;
            this.context = context;
            this.deepslate = rule.overworld ? DEEPSLATE.apply(context) : null;
            this.ground = rule.overworld ? null : ColumnBiome1165.of(context);
        }

        /** 1.16's one biome of the column; in 1.21.1's own overworld, whose biomes differ by height, that of the block. */
        private Holder<Biome> biome() {
            return ground == null ? context.biome.get() : ground.get();
        }

        @Override
        public BlockState tryApply(int x, int y, int z) {
            if (context.context instanceof net.minecraft.world.level.levelgen.carver.CarvingContext) {
                Surface surface = surface();
                return surface == null ? null : surface.config.getTopMaterial();
            }
            long column = net.minecraft.world.level.ChunkPos.asLong(x, z);
            if (column != lastColumn) {
                lastColumn = column;
                built = build(x, y, z);
            }
            if (!built) return null;
            BlockState state = context.chunk.getBlockState(pos.set(x, y, z));
            if (deepslate != null && state == rule.defaultBlock) {
                BlockState deep = deepslate.tryApply(x, y, z);
                if (deep != null) return deep;
            }
            return state;
        }

        private record Surface(SurfaceBuilder1165 builder, SurfaceBuilderConfiguration1165 config) {}

        /** The builder and its blocks for the biome, or null. */
        private Surface surface() {
            SurfaceBuilder1165 builder;
            SurfaceBuilderConfiguration1165 config;
            if (rule.builder.isPresent()) {
                builder = SurfaceBuilders1165.get(rule.builder.get());
                config = new SurfaceBuilderConfig1165(rule.top.orElse(rule.defaultBlock), rule.under.orElse(rule.defaultBlock),
                        rule.underwater.orElse(rule.under.orElse(rule.defaultBlock)));
            } else {
                var key = biome().unwrapKey().orElse(null);
                if (key == null || !(BiomeTerrain1165.surface(key.location().toString()) instanceof ConfiguredSurfaceBuilder1165 configured)) return null;
                // a native build of the same mod lays its own ground
                if (!rule.overworld && org.kylebeep.legacyconnector.core.NativeMods.isLoaded(key.location().getNamespace())
                        && !key.location().getNamespace().equals("minecraft")) return null;
                builder = configured.surfaceBuilder;
                config = configured.config;
            }
            return builder == null || config == null || FAILED.contains(builder) ? null : new Surface(builder, config);
        }

        private boolean build(int x, int y, int z) {
            if (context.chunk.isUpgrading()) return false; // land of an older game keeps its surface; a builder writes past the game's guard for it
            Surface surface = surface();
            if (surface == null) return false;
            SurfaceBuilder1165 builder = surface.builder;
            SurfaceBuilderConfiguration1165 config = surface.config;
            Holder<Biome> biome = biome();
            ChunkAccess chunk = context.chunk;
            if (random == null) {
                // 1.16 seeded one random per chunk (setBaseChunkSeed) and passed the world seed; in the overworld a seed of this world stands for it,
                // which the land of worlds made before has
                seed = !rule.overworld ? SurfaceNoises1165.worldSeed() : context.randomState.getOrCreateRandomFactory(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "surface_builder_1165"))
                        .at(0, 0, 0).nextLong();
                int cx = chunk.getPos().x;
                int cz = chunk.getPos().z;
                random = new Random((long) cx * 341873128712L + (long) cz * 132897987541L);
                // of its own: 1.16 drew the bedrock after the builders of all columns
                bedrockRandom = new Random(~((long) cx * 341873128712L + (long) cz * 132897987541L));
            }
            int height = chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x & 15, z & 15) + 1;
            // biomes differ by height too: in a column whose surface another biome's rules laid, a 1.16 biome further down lays nothing (its builder
            // would put a second surface under the first)
            if (rule.overworld && !bareAbove(chunk, x, y, z, height)) return false;
            // 1.16's own surface noise (simplex or Perlin as the dimension's settings chose), seeded as its generator was
            double noise = SurfaceNoises1165.builderValue(rule.simplexSurfaceNoise, rule.seed.isPresent() ? rule.seed.get() : SurfaceNoises1165.worldSeed(),
                    x, z);
            if (rule.overworld) {
                if (caves == null) caves = new Caves(chunk.getHeight());
                caves.fill(chunk, x, z, Math.min(y, context.getMinSurfaceLevel()) - 1, rule.defaultBlock);
            }
            try {
                builder.initNoise(seed);
                builder.apply(random, chunk, biome.value(), x, z, height, noise, rule.defaultBlock, rule.defaultFluid, rule.seaLevel, 0, seed, config);
                if (rule.bedrock.isPresent()) rule.bedrock.get().place(chunk, x, z, bedrockRandom);
                return true;
            } catch (Throwable t) {
                if (FAILED.add(builder)) {
                    org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.16.5").warn(
                            "1.16 surface builder {} failed; its biomes get the default surface pattern from now on", builder, t);
                }
                return false;
            } finally {
                if (rule.overworld) caves.restore(chunk, x, z);
            }
        }
    }

    /** Whether only air and fluids lie above {@code y} in the column, up to {@code height}: the block at {@code y} is the ground's top. */
    static boolean bareAbove(ChunkAccess chunk, int x, int y, int z, int height) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int above = height; above > y; above--) {
            BlockState state = chunk.getBlockState(pos.set(x, above, z));
            if (!state.isAir() && state.getFluidState().isEmpty()) return false;
        }
        return true;
    }

    /**
     * The caves of one column, taken out while a 1.16 builder runs and put back after it. Written to the chunk's sections directly: the blocks are
     * the same again before anything else reads them, so no heightmap or light work is due.
     */
    static final class Caves {
        private final int[] heights;
        private final BlockState[] states;
        private int count;

        Caves(int height) {
            heights = new int[height];
            states = new BlockState[height];
        }

        void fill(ChunkAccess chunk, int x, int z, int from, BlockState stone) {
            count = 0;
            for (int y = Math.min(from, chunk.getMaxBuildHeight() - 1); y >= chunk.getMinBuildHeight(); y--) {
                var section = chunk.getSection(chunk.getSectionIndex(y));
                BlockState state = section.getBlockState(x & 15, y & 15, z & 15);
                if (!state.isAir() && state.getFluidState().isEmpty()) continue;
                heights[count] = y;
                states[count++] = state;
                section.setBlockState(x & 15, y & 15, z & 15, stone, false);
            }
        }

        void restore(ChunkAccess chunk, int x, int z) {
            for (int i = 0; i < count; i++) {
                int y = heights[i];
                chunk.getSection(chunk.getSectionIndex(y)).setBlockState(x & 15, y & 15, z & 15, states[i], false);
            }
            count = 0;
        }
    }

}
