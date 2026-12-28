package org.kylebeep.legacyconnector.v1_19_2.migrate;

import com.google.common.collect.ImmutableList;
import com.mojang.datafixers.util.Either;
import com.mojang.datafixers.util.Pair;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList;

/**
 * 1.18.2 / 1.19.2's mod-made multi-noise presets and the multi-noise constructors a subclass called (forward stage C). Until 1.19.2 a mod built its own
 * {@code MultiNoiseBiomeSource.Preset(id, registry -> parameters)}, wrapped it with a biome registry in a {@code PresetInstance}
 * ({@link PresetInstance1192}) and handed both the parameter list and the instance to {@code MultiNoiseBiomeSource}'s constructor. 1.19.4 moved the
 * presets to {@code MultiNoiseBiomeSourceParameterList.Preset} (built from a biome lookup), and 1.21.1's source takes either a parameter list or a
 * parameter list holder ({@code MultiNoiseBiomeSource(Either)}, made protected by the layer's access transformer). A subclass's old super call is
 * rewritten (loader {@code BiomeSourceSuper1192Pass}) to that constructor with {@link #parameters}: the list the mod passed, which is what the 1.19.2
 * source sampled. The preset instance only chose the codec of a source that did not declare its own; 1.21.1's codec writes the list.
 */
public final class MultiNoisePresets1192 {
    private MultiNoisePresets1192() {}

    /** {@code super(parameters, Optional<PresetInstance>)} of a 1.18.2 / 1.19.2 multi-noise subclass. */
    public static Either<Climate.ParameterList<Holder<Biome>>, Holder<MultiNoiseBiomeSourceParameterList>> parameters(Climate.ParameterList<Holder<Biome>> parameters,
            Optional<?> preset) {
        if (parameters == null && preset != null && preset.orElse(null) instanceof PresetInstance1192 instance) parameters = instance.parameters();
        return Either.left(parameters);
    }

    /** {@code super(parameters)} of a 1.19.2 multi-noise subclass. */
    public static Either<Climate.ParameterList<Holder<Biome>>, Holder<MultiNoiseBiomeSourceParameterList>> parameters(Climate.ParameterList<Holder<Biome>> parameters) {
        return Either.left(parameters);
    }

    /** {@code new MultiNoiseBiomeSource.Preset(id, registry -> parameters)}: a 1.21.1 preset of that id whose provider runs the mod's function. */
    public static MultiNoiseBiomeSourceParameterList.Preset preset(Identifier id, Function<Registry<Biome>, Climate.ParameterList<Holder<Biome>>> parameters) {
        return new MultiNoiseBiomeSourceParameterList.Preset(id, new LegacyProvider(parameters));
    }

    /** The parameters of {@code preset} over {@code biomes}: the mod's function for a mod-made preset, vanilla's list for a vanilla one. */
    static Climate.ParameterList<Holder<Biome>> parameters(MultiNoiseBiomeSourceParameterList.Preset preset, Registry<Biome> biomes) {
        if (preset.provider() instanceof LegacyProvider legacy) return legacy.parameters.apply(biomes);
        return new MultiNoiseBiomeSourceParameterList(preset, BiomePresets1192.lookup(biomes)).parameters();
    }

    /**
     * A mod-made preset's provider. The mod's function reads a biome registry; 1.21.1 asks a provider for the list over any value of a biome key (the
     * preset list screen asks for the keys), so it runs the function over the running server's biomes and maps each holder through that getter.
     */
    private record LegacyProvider(Function<Registry<Biome>, Climate.ParameterList<Holder<Biome>>> parameters)
            implements MultiNoiseBiomeSourceParameterList.Preset.SourceProvider {
        @Override
        public <T> Climate.ParameterList<T> apply(Function<ResourceKey<Biome>, T> valueGetter) {
            var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
            if (server == null) throw new IllegalStateException("a 1.18.2 / 1.19.2 multi-noise preset reads the biome registry, which exists only in a running world");
            Climate.ParameterList<Holder<Biome>> list = parameters.apply(server.registryAccess().registryOrThrow(Registries.BIOME));
            ImmutableList.Builder<Pair<Climate.ParameterPoint, T>> values = ImmutableList.builder();
            for (Pair<Climate.ParameterPoint, Holder<Biome>> value : list.values()) {
                values.add(Pair.of(value.getFirst(), valueGetter.apply(value.getSecond().unwrapKey().orElseThrow())));
            }
            return new Climate.ParameterList<>(values.build());
        }
    }
}
