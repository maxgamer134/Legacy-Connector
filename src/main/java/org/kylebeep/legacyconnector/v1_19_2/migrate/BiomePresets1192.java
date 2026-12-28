package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList;

/**
 * 1.18.2 / 1.19.2's {@code MultiNoiseBiomeSource.Preset.biomeSource(Registry<Biome>)} (forward stage C): 1.19.4 moved the presets to
 * {@code MultiNoiseBiomeSourceParameterList.Preset} and builds the source from a parameter list over a biome lookup. Mods call it to list the biomes of
 * the overworld or nether preset (biome dictionaries). Vanilla biomes are data driven in 1.21.1 and need not be in the registry the mod passes: a key it
 * lacks gets a stand-alone holder of that key, so the source still names every biome of the preset. The end's source ({@code new
 * TheEndBiomeSource(registry)}, with a seed in 1.18.2; {@code TheEndBiomeSource.create(lookup)} since 1.19.3) is made the same way.
 */
public final class BiomePresets1192 {
    private BiomePresets1192() {}

    public static MultiNoiseBiomeSource biomeSource(MultiNoiseBiomeSourceParameterList.Preset preset, Registry<Biome> registry) {
        return MultiNoiseBiomeSource.createFromList(new MultiNoiseBiomeSourceParameterList(preset, lookup(registry)).parameters());
    }

    /**
     * {@code MultiNoiseBiomeSource.Preset.parameterSource} (1.18.2 / 1.19.2: registry -> parameter list): the preset's parameters over the registry,
     * read by mods that build their own layered biome source from a vanilla preset.
     */
    public static java.util.function.Function<Registry<Biome>, net.minecraft.world.level.biome.Climate.ParameterList<Holder<Biome>>> parameterSource(
            MultiNoiseBiomeSourceParameterList.Preset preset) {
        return registry -> new MultiNoiseBiomeSourceParameterList(preset, lookup(registry)).parameters();
    }

    /** {@code new TheEndBiomeSource(registry)} (1.19.2). */
    public static net.minecraft.world.level.biome.TheEndBiomeSource theEnd(Registry<Biome> registry) {
        return net.minecraft.world.level.biome.TheEndBiomeSource.create(lookup(registry));
    }

    /** {@code new TheEndBiomeSource(registry, seed)} (1.18.2; the seed went to the noise router in 1.19). */
    public static net.minecraft.world.level.biome.TheEndBiomeSource theEnd(Registry<Biome> registry, long seed) {
        return theEnd(registry);
    }

    /** The biomes of {@code registry}, a stand-alone holder for a key it lacks. */
    static HolderGetter<Biome> lookup(Registry<Biome> registry) {
        return new HolderGetter<>() {
            @Override
            public Optional<Holder.Reference<Biome>> get(ResourceKey<Biome> key) {
                Optional<Holder.Reference<Biome>> found = registry == null ? Optional.empty() : registry.get(key);
                if (found.isPresent()) return found;
                return Optional.of(Holder.Reference.createStandAlone(registry != null ? registry : new net.minecraft.core.HolderOwner<>() {}, key));
            }

            @Override
            public Optional<HolderSet.Named<Biome>> get(TagKey<Biome> tag) {
                return registry == null ? Optional.empty() : registry.get(tag);
            }
        };
    }
}
