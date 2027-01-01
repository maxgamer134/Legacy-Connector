package org.kylebeep.legacyconnector.v1_16_5.world;

import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.SurfaceRules;

/**
 * Surface condition {@code legacyconnector:column_biome_1165}: the game's {@code minecraft:biome}, asked as 1.16 asked it, once for a whole column
 * ({@link ColumnBiome1165}). The loader writes it into the ground rules of a 1.16 dimension.
 */
public record ColumnBiomeCondition1165(List<ResourceKey<Biome>> biomes) implements SurfaceRules.ConditionSource {
    public static final MapCodec<ColumnBiomeCondition1165> CODEC = ResourceKey.codec(Registries.BIOME).listOf().fieldOf("biome_is")
            .xmap(ColumnBiomeCondition1165::new, ColumnBiomeCondition1165::biomes);
    private static final KeyDispatchDataCodec<ColumnBiomeCondition1165> DISPATCH = KeyDispatchDataCodec.of(CODEC);

    @Override
    public KeyDispatchDataCodec<? extends SurfaceRules.ConditionSource> codec() {
        return DISPATCH;
    }

    @Override
    public SurfaceRules.Condition apply(SurfaceRules.Context context) {
        return new Test(Set.copyOf(biomes), context, ColumnBiome1165.of(context));
    }

    private static final class Test implements SurfaceRules.Condition {
        private final Set<ResourceKey<Biome>> biomes;
        private final SurfaceRules.Context context;
        private final ColumnBiome1165 ground;
        private long column = Long.MIN_VALUE;
        private boolean result;

        Test(Set<ResourceKey<Biome>> biomes, SurfaceRules.Context context, ColumnBiome1165 ground) {
            this.biomes = biomes;
            this.context = context;
            this.ground = ground;
        }

        @Override
        public boolean test() {
            if (column != context.lastUpdateXZ) {
                result = ground.get().unwrapKey().filter(biomes::contains).isPresent();
                column = context.lastUpdateXZ;
            }
            return result;
        }
    }
}
