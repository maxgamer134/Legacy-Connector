package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.util.List;
import java.util.stream.Stream;

import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;

/**
 * A class extending {@code BiomeSource} and calling its 1.19.2 (or 1.18.2) constructor with the biomes it can produce ({@code (Stream)} or
 * {@code (List)}; Blue Skies' dimensions): 1.19.4 removed those constructors and asks {@code collectPossibleBiomes()} instead, which such a class never
 * declares. It extends this stand-in instead, which keeps the list it was given and answers with it. Swapped in by {@code Mc1201Migration}.
 */
public abstract class LegacyBiomeSource extends BiomeSource {
    private final List<Holder<Biome>> legacyPossibleBiomes;

    protected LegacyBiomeSource(Stream<Holder<Biome>> biomes) {
        this.legacyPossibleBiomes = biomes.distinct().toList();
    }

    protected LegacyBiomeSource(List<Holder<Biome>> biomes) {
        this.legacyPossibleBiomes = List.copyOf(biomes);
    }

    @Override
    protected Stream<Holder<Biome>> collectPossibleBiomes() {
        return legacyPossibleBiomes.stream();
    }
}
