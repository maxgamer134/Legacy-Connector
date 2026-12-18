package org.kylepitcock.legacyconnector.v1_16_5.world;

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
import net.minecraft.world.level.levelgen.Noises;
import net.minecraft.world.level.levelgen.SurfaceRules;
import org.kylepitcock.legacyconnector.v1_16_5.migrate.ConfiguredSurfaceBuilder1165;
import org.kylepitcock.legacyconnector.v1_16_5.migrate.SurfaceBuilder1165;
import org.kylepitcock.legacyconnector.v1_16_5.migrate.SurfaceBuilderConfig1165;
import org.kylepitcock.legacyconnector.v1_16_5.migrate.SurfaceBuilderConfiguration1165;

/**
 * Surface rule {@code legacyconnector:surface_builder_1165}: a 1.16 mod's own surface builder lays the surface of its biome, as in 1.16. The first
 * time the surface system asks for a block of a column, the builder runs once for the whole column on the chunk the noise filled ({@link
 * SurfaceBuilder1165#apply}, with 1.16's surface noise read from 1.21's, the column's height and the chunk's 1.16 random); the surface system reads
 * the chunk as it goes, so the blocks the builder laid stay, and every block it asks for in that column is answered with what the builder left.
 * With {@code builder} the builder registered under that id lays it with the given blocks; without, the biome's own builder from its code
 * ({@link BiomeTerrain1165#surface}). Answers null (the next rule decides) when there is no builder or it failed.
 */
public record LegacySurfaceRule1165(Optional<String> builder, Optional<BlockState> top, Optional<BlockState> under, Optional<BlockState> underwater,
        BlockState defaultBlock, BlockState defaultFluid, int seaLevel) implements SurfaceRules.RuleSource {
    public static final MapCodec<LegacySurfaceRule1165> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            com.mojang.serialization.Codec.STRING.optionalFieldOf("builder").forGetter(LegacySurfaceRule1165::builder),
            BlockState.CODEC.optionalFieldOf("top").forGetter(LegacySurfaceRule1165::top),
            BlockState.CODEC.optionalFieldOf("under").forGetter(LegacySurfaceRule1165::under),
            BlockState.CODEC.optionalFieldOf("underwater").forGetter(LegacySurfaceRule1165::underwater),
            BlockState.CODEC.fieldOf("default_block").forGetter(LegacySurfaceRule1165::defaultBlock),
            BlockState.CODEC.fieldOf("default_fluid").forGetter(LegacySurfaceRule1165::defaultFluid),
            com.mojang.serialization.Codec.INT.fieldOf("sea_level").forGetter(LegacySurfaceRule1165::seaLevel)).apply(i, LegacySurfaceRule1165::new));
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
        private long seed;
        private long lastColumn = Long.MIN_VALUE;
        private boolean built;

        Column(LegacySurfaceRule1165 rule, SurfaceRules.Context context) {
            this.rule = rule;
            this.context = context;
        }

        @Override
        public BlockState tryApply(int x, int y, int z) {
            long column = net.minecraft.world.level.ChunkPos.asLong(x, z);
            if (column != lastColumn) {
                lastColumn = column;
                built = build(x, z);
            }
            return built ? context.chunk.getBlockState(pos.set(x, y, z)) : null;
        }

        private boolean build(int x, int z) {
            Holder<Biome> biome = context.biome.get();
            SurfaceBuilder1165 builder;
            SurfaceBuilderConfiguration1165 config;
            if (rule.builder.isPresent()) {
                builder = SurfaceBuilders1165.get(rule.builder.get());
                config = new SurfaceBuilderConfig1165(rule.top.orElse(rule.defaultBlock), rule.under.orElse(rule.defaultBlock),
                        rule.underwater.orElse(rule.under.orElse(rule.defaultBlock)));
            } else {
                String id = biome.unwrapKey().map(k -> k.location().toString()).orElse(null);
                if (!(id != null && BiomeTerrain1165.surface(id) instanceof ConfiguredSurfaceBuilder1165 configured)) return false;
                builder = configured.surfaceBuilder;
                config = configured.config;
            }
            if (builder == null || config == null || FAILED.contains(builder)) return false;
            ChunkAccess chunk = context.chunk;
            if (random == null) {
                // 1.16 seeded one random per chunk (setBaseChunkSeed) and passed the world seed, which a 1.21 rule cannot read: a seed of this world
                seed = context.randomState.getOrCreateRandomFactory(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "surface_builder_1165"))
                        .at(0, 0, 0).nextLong();
                int cx = chunk.getPos().x;
                int cz = chunk.getPos().z;
                random = new Random((long) cx * 341873128712L + (long) cz * 132897987541L);
            }
            int height = chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x & 15, z & 15) + 1;
            // 1.16's surface noise (about -8 to 8): 1.21's surface noise at 8.25 times, the scale vanilla's own rules took over from 1.16
            double noise = context.randomState.getOrCreateNoise(Noises.SURFACE).getValue(x, 0, z) * 8.25D;
            try {
                builder.initNoise(seed);
                builder.apply(random, chunk, biome.value(), x, z, height, noise, rule.defaultBlock, rule.defaultFluid, rule.seaLevel, seed, config);
                return true;
            } catch (Throwable t) {
                if (FAILED.add(builder)) {
                    org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.16.5").warn(
                            "1.16 surface builder {} failed; its biomes get the default surface pattern from now on", builder, t);
                }
                return false;
            }
        }
    }
}
