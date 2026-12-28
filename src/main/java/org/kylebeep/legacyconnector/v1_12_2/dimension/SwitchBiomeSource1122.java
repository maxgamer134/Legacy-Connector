package org.kylebeep.legacyconnector.v1_12_2.dimension;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;

/**
 * Biome source of the overworld of a 1.12.2 world type whose mod replaces dimension 0's world provider while the server starts (see
 * {@link SwitchGenerator1122}): the vanilla source until then, the provider's biomes ({@link LegacyBiomeSource1122}) once the mod replaced the provider.
 */
public class SwitchBiomeSource1122 extends BiomeSource implements org.kylebeep.legacyconnector.core.worldgen.LateBiomes.Source {
    public static final MapCodec<SwitchBiomeSource1122> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BiomeSource.CODEC.fieldOf("vanilla").forGetter(s -> s.vanilla),
            LegacyBiomeSource1122.CODEC.codec().fieldOf("legacy").forGetter(s -> s.legacy)).apply(i, SwitchBiomeSource1122::new));

    final BiomeSource vanilla;
    final LegacyBiomeSource1122 legacy;

    public SwitchBiomeSource1122(BiomeSource vanilla, LegacyBiomeSource1122 legacy) {
        this.vanilla = vanilla;
        this.legacy = legacy;
    }

    @Override
    protected MapCodec<? extends BiomeSource> codec() {
        return CODEC;
    }

    @Override
    protected Stream<Holder<Biome>> collectPossibleBiomes() {
        return Stream.concat(vanilla.possibleBiomes().stream(), legacy.possibleBiomes().stream()).distinct();
    }

    private volatile java.util.Set<Holder<Biome>> all;

    @Override
    public java.util.Set<Holder<Biome>> possibleBiomes() {
        var now = all;
        return now != null ? now : super.possibleBiomes();
    }

    @Override
    public java.util.Map<net.minecraft.resources.Identifier, java.util.function.Supplier<com.google.gson.JsonObject>> askProvider(net.minecraft.server.level.ServerLevel level) {
        return SwitchGenerator1122.replacesTerrain() ? legacy.askProvider(level) : java.util.Map.of();
    }

    @Override
    public void joined(java.util.Map<net.minecraft.resources.Identifier, Holder<Biome>> joined) {
        legacy.joined(joined);
        all = collectPossibleBiomes().collect(java.util.stream.Collectors.toCollection(java.util.LinkedHashSet::new));
    }

    @Override
    public Holder<Biome> getNoiseBiome(int qx, int qy, int qz, Climate.Sampler sampler) {
        return SwitchGenerator1122.replacesTerrain() ? legacy.getNoiseBiome(qx, qy, qz, sampler) : vanilla.getNoiseBiome(qx, qy, qz, sampler);
    }
}
