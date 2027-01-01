package org.kylebeep.legacyconnector.v1_16_5.world;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.common.world.ModifiableBiomeInfo;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.kylebeep.legacyconnector.v1_17_1.world.Features1171;
import org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192;
import org.slf4j.Logger;

/**
 * The features a 1.16 or 1.17 biome file names that no file of its jar makes ({@code Worldgen1165} writes them down): registered in code, or another mod's. They
 * are put in the places the file gives them before any other modifier and {@code BiomeLoadingEvent}, which found them in the biome.
 */
public record NamedFeatures1165(ResourceLocation biome, List<Entry> named) implements BiomeModifier {
    private static final Logger LOG = LogUtils.getLogger();
    private static final Set<ResourceLocation> UNKNOWN = ConcurrentHashMap.newKeySet();

    public record Entry(int step, int at, ResourceLocation feature) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, GenerationStep.Decoration.values().length - 1).fieldOf("step").forGetter(Entry::step),
                Codec.INT.fieldOf("at").forGetter(Entry::at),
                ResourceLocation.CODEC.fieldOf("feature").forGetter(Entry::feature)).apply(i, Entry::new));
    }

    public static final MapCodec<NamedFeatures1165> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            ResourceLocation.CODEC.fieldOf("biome").forGetter(NamedFeatures1165::biome),
            Entry.CODEC.listOf().fieldOf("named").forGetter(NamedFeatures1165::named)).apply(i, NamedFeatures1165::new));

    public static void install(net.neoforged.bus.api.IEventBus layerBus) {
        layerBus.addListener((RegisterEvent e) -> e.register(NeoForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS,
                ResourceLocation.fromNamespaceAndPath("legacyconnector", "named_features_1165"), () -> CODEC));
    }

    @Override
    public void modify(Holder<Biome> holder, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        if (phase != Phase.BEFORE_EVERYTHING || !holder.is(biome)) return;
        insert(step -> builder.getGenerationSettings().getFeatures(step), NamedFeatures1165::find);
    }

    void insert(Function<GenerationStep.Decoration, List<Holder<PlacedFeature>>> steps, Function<ResourceLocation, Holder<PlacedFeature>> find) {
        int[] missing = new int[GenerationStep.Decoration.values().length];
        for (Entry e : named) {
            Holder<PlacedFeature> feature = null;
            try {
                feature = find.apply(e.feature());
            } catch (RuntimeException | LinkageError broken) {
                LOG.warn("The feature {} named by the biome {} cannot be placed: {}", e.feature(), biome, broken.toString());
            }
            if (feature == null) {
                missing[e.step()]++;
                if (UNKNOWN.add(e.feature())) LOG.warn("The biome {} names the feature {}, which nobody registered; it is left out", biome, e.feature());
                continue;
            }
            List<Holder<PlacedFeature>> list = steps.apply(GenerationStep.Decoration.values()[e.step()]);
            list.add(Math.clamp(e.at() - missing[e.step()], 0, list.size()), feature);
        }
    }

    /** The world's placed feature of that id, else the configured feature a mod registered in code, with its decoration. */
    private static Holder<PlacedFeature> find(ResourceLocation id) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            var placed = server.registryAccess().registryOrThrow(Registries.PLACED_FEATURE).getHolder(ResourceKey.create(Registries.PLACED_FEATURE, id));
            if (placed.isPresent()) return placed.get();
        }
        return BuiltinRegistries1192.registeredIds(Registries.CONFIGURED_FEATURE).contains(id)
                && BuiltinRegistries1192.getBeforeWorld(Registries.CONFIGURED_FEATURE, id) instanceof ConfiguredFeature<?, ?> f ? Features1171.placed(f) : null;
    }

    @Override
    public MapCodec<? extends BiomeModifier> codec() {
        return CODEC;
    }
}
