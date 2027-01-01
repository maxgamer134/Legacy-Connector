package org.kylebeep.legacyconnector.v1_18_2.world;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.MapCodec;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.common.world.ModifiableBiomeInfo;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.slf4j.Logger;

/**
 * Forge 1.18.2's biome hooks on NeoForge 1.21.1: {@code BiomeLoadingEvent} is posted from a biome modifier of the layer (a native extension point,
 * so the pack's other biome modifiers and generators are untouched), and biome categories and dictionary types are read from biome tags.
 */
public final class Biomes1182 {
    private static final Logger LOG = LogUtils.getLogger();
    private static final ResourceLocation TYPE = ResourceLocation.fromNamespaceAndPath("legacyconnector", "biome_loading_1182");
    private static final Set<String> WARNED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private Biomes1182() {}

    /** The layer's biome modifier: posts the 1.18.2 event for each biome in the add phase. */
    public record Modifier() implements BiomeModifier {
        public static final MapCodec<Modifier> CODEC = MapCodec.unit(Modifier::new);

        @Override
        public void modify(Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
            if (phase != Phase.ADD) return;
            Optional<ResourceKey<Biome>> key = biome.unwrapKey();
            if (key.isEmpty()) return;
            try {
                NeoForge.EVENT_BUS.post(new BiomeLoading1182(key.get().location(), BiomeCategory1182.of(biome), builder));
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("1.18.2 BiomeLoadingEvent for {} failed: {}", key.get().location(), e.toString());
            }
            if (org.kylebeep.legacyconnector.v1_19_2.migrate.WorldgenData1192.madeBy1165(key.get().location()))
                ownLoadedFeatures1165(key.get().location(), builder.getGenerationSettings());
            internDirectFeatures(builder.getGenerationSettings());
            dropRepeatedFeatures(key.get().location(), builder.getGenerationSettings());
        }

        @Override
        public MapCodec<? extends BiomeModifier> codec() {
            return CODEC;
        }
    }

    /**
     * A 1.16 mod's biome gets its own copy of each feature it lists that is not one already: the features its {@code BiomeLoadingEvent} added (a
     * mod filling its biome with the game's features by name, as Atmospheric's rainforest does), each with a {@code legacyconnector:distinct} step
     * naming the biome, its step and its place. Its data features are own copies already ({@code WorldgenData1192.ownFeatures1165}, which says why:
     * 1.16 decorated each biome in its own order, and shared features in another order than a game biome's are a feature order cycle).
     */
    static int ownLoadedFeatures1165(ResourceLocation biome, net.neoforged.neoforge.common.world.BiomeGenerationSettingsBuilder generation) {
        int copied = 0;
        for (GenerationStep.Decoration step : GenerationStep.Decoration.values()) {
            List<Holder<PlacedFeature>> features = generation.getFeatures(step);
            for (int i = 0; i < features.size(); i++) {
                Holder<PlacedFeature> feature = features.get(i);
                try {
                    PlacedFeature placed = feature.value();
                    if (placed.placement().stream().anyMatch(m -> m instanceof org.kylebeep.legacyconnector.core.worldgen.DistinctPlacement)) continue;
                    List<net.minecraft.world.level.levelgen.placement.PlacementModifier> placement = new java.util.ArrayList<>(placed.placement());
                    placement.add(new org.kylebeep.legacyconnector.core.worldgen.DistinctPlacement(biome + "#" + step.ordinal() + "/loading/" + i));
                    features.set(i, Holder.direct(new PlacedFeature(placed.feature(), List.copyOf(placement))));
                    copied++;
                } catch (RuntimeException e) {
                    // unbound: left as it is
                }
            }
        }
        return copied;
    }

    /** One instance per placed feature value: see {@link #internDirectFeatures}. */
    private static final Map<PlacedFeature, Holder<PlacedFeature>> DIRECT_FEATURES = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Legacy mods add their features to each biome as values (a direct holder made per biome by the same code), so biomes hold equal but
     * distinct {@link PlacedFeature} records. The generator's feature index keeps one of a set of equal features ({@code FeatureSorter}), while
     * chunk decoration looks the biome's own instance up by identity: it is missing ("Index -1 out of bounds") and the chunk fails. Every
     * biome gets the same instance of an equal feature, as registered features are shared by reference.
     */
    static void internDirectFeatures(net.neoforged.neoforge.common.world.BiomeGenerationSettingsBuilder generation) {
        for (GenerationStep.Decoration step : GenerationStep.Decoration.values()) {
            List<Holder<PlacedFeature>> features = generation.getFeatures(step);
            for (int i = 0; i < features.size(); i++) {
                Holder<PlacedFeature> feature = features.get(i);
                if (feature.kind() != Holder.Kind.DIRECT) continue;
                try {
                    Holder<PlacedFeature> shared = DIRECT_FEATURES.computeIfAbsent(feature.value(), v -> feature);
                    if (shared != feature) features.set(i, shared);
                } catch (RuntimeException e) {
                    // a configuration whose equals/hashCode fails keeps its own instance
                }
            }
        }
    }

    /**
     * A biome whose step lists one placed feature twice ({@code [A, B, A]}, a legacy listener adding a feature the biome already holds, or two equal
     * direct features after {@link #internDirectFeatures}) is a cycle for 1.21.1's feature index, which orders features by value: every chunk's
     * decoration then fails ("Feature order cycle found"). The later repeat goes; the first keeps its place.
     */
    static int dropRepeatedFeatures(ResourceLocation biome, net.neoforged.neoforge.common.world.BiomeGenerationSettingsBuilder generation) {
        int dropped = 0;
        for (GenerationStep.Decoration step : GenerationStep.Decoration.values()) {
            List<Holder<PlacedFeature>> features = generation.getFeatures(step);
            Set<Object> seen = new java.util.HashSet<>();
            for (java.util.Iterator<Holder<PlacedFeature>> it = features.iterator(); it.hasNext(); ) {
                Holder<PlacedFeature> feature = it.next();
                Object value;
                try {
                    value = feature.value();
                    if (value instanceof PlacedFeature placed && placed.feature().isBound() && placed.feature().value() == null) {
                        // a placed feature made from a configured feature that was not there yet (a null legacy field): it can never place, and
                        // every chunk of the biome fails on it
                        it.remove();
                        dropped++;
                        if (WARNED.add("empty:" + biome + step))
                            LOG.warn("1.18.2 biome loading: {} lists a placed feature without a configured feature in step {} (placement {}); it was dropped",
                                    biome, step, placementText(placed));
                        continue;
                    }
                    if (seen.add(value)) continue;
                } catch (RuntimeException e) {
                    continue; // unbound or a configuration whose equals/hashCode fails: left as it is
                }
                it.remove();
                dropped++;
                String name = featureName(feature, (PlacedFeature) value);
                if (WARNED.add("repeat:" + name))
                    LOG.warn("1.18.2 biome loading: {} lists feature {} twice in step {}; the repeat was dropped", biome, name, step);
            }
        }
        return dropped;
    }

    /** The placement modifiers' classes of a placed feature, for the log (they name the mod that made it). */
    private static String placementText(PlacedFeature placed) {
        try {
            List<String> out = new java.util.ArrayList<>();
            for (Object m : placed.placement()) out.add(m == null ? "null" : m.getClass().getName());
            return out.toString();
        } catch (RuntimeException e) {
            return "?";
        }
    }

    /** A placed feature's registry name, else its configured feature's key or feature type, for the log; never throws (a legacy holder may be unbound). */
    private static String featureName(Holder<PlacedFeature> feature, PlacedFeature value) {
        try {
            var key = feature.unwrapKey();
            if (key.isPresent()) return key.get().location().toString();
            var configured = value.feature();
            var ck = configured.unwrapKey();
            if (ck.isPresent()) return ck.get().location().toString();
            var cf = configured.value();
            return cf == null ? "a placed feature without a configured feature" : String.valueOf(net.minecraft.core.registries.BuiltInRegistries.FEATURE.getKey(cf.feature()));
        } catch (RuntimeException e) {
            return "a direct placed feature";
        }
    }

    /** Registers the modifier's codec and puts one instance of it into the generated data pack. */
    public static void install(net.neoforged.bus.api.IEventBus layerBus) {
        org.kylebeep.legacyconnector.v1_16_5.world.BiomeStarts1165.install(layerBus);
        org.kylebeep.legacyconnector.v1_16_5.world.NamedFeatures1165.install(layerBus);
        layerBus.addListener((RegisterEvent e) -> {
            if (e.getRegistryKey().equals(NeoForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS)) {
                e.register(NeoForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, TYPE, () -> Modifier.CODEC);
            }
        });
        GeneratedPack.addContributor((PackType type, Map<String, Supplier<byte[]>> out) -> {
            if (type != PackType.SERVER_DATA) return;
            byte[] json = ("{\"type\":\"" + TYPE + "\"}").getBytes(StandardCharsets.UTF_8);
            out.put("data/legacyconnector/neoforge/biome_modifier/biome_loading_1182.json", () -> json);
        });
    }

    private static RegistryAccess access() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        return server == null ? null : server.registryAccess();
    }

    /** The registered holder of a biome, so its tags can be read (an unregistered biome: a direct holder without tags). */
    static Holder<Biome> holder(Biome biome) {
        RegistryAccess access = access();
        if (access == null) access = clientAccess();
        if (access == null) return Holder.direct(biome);
        Registry<Biome> biomes = access.registryOrThrow(Registries.BIOME);
        return biomes.wrapAsHolder(biome);
    }

    /** The holder of a biome key, or null when no world is loaded. */
    public static Holder<Biome> holder(ResourceKey<Biome> key) {
        RegistryAccess access = access();
        if (access == null) access = clientAccess();
        if (access == null) return null;
        return access.registryOrThrow(Registries.BIOME).getHolder(key).orElse(null);
    }

    /** Every registered biome key (empty when no world is loaded). */
    static Set<ResourceKey<Biome>> keys() {
        RegistryAccess access = access();
        if (access == null) access = clientAccess();
        if (access == null) return Set.of();
        return access.registryOrThrow(Registries.BIOME).registryKeySet();
    }

    private static RegistryAccess clientAccess() {
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return null;
        return ClientAccess.get();
    }

    private static final class ClientAccess {
        static RegistryAccess get() {
            var game = net.minecraft.client.Minecraft.getInstance();
            var level = game == null ? null : game.level; // mods ask while they load
            return level == null ? null : level.registryAccess();
        }
    }

    /** {@code Biome.BiomeBuilder.biomeCategory(category)}: a biome has no category any more; its tags say what it is (1.16's end source also asks for this one). */
    public static Biome.BiomeBuilder biomeCategory(Biome.BiomeBuilder builder, BiomeCategory1182 category) {
        org.kylebeep.legacyconnector.v1_16_5.world.BiomeTerrain1165.category(builder, category);
        return builder;
    }

    /**
     * {@code OverworldBiomes.biome(precipitation, category, temperature, downfall, spawns, generation, music)} of 1.18.2: the overworld's usual water and
     * fog colours, a sky colour from the temperature and the cave mood sound around the mod's own spawns and features.
     */
    public static Biome overworldBiome(Biome.Precipitation precipitation, BiomeCategory1182 category, float temperature, float downfall,
            net.minecraft.world.level.biome.MobSpawnSettings.Builder spawns, net.minecraft.world.level.biome.BiomeGenerationSettings.Builder generation,
            net.minecraft.sounds.Music music) {
        float warmth = net.minecraft.util.Mth.clamp(temperature / 3.0F, -1.0F, 1.0F);
        int sky = net.minecraft.util.Mth.hsvToRgb(0.62222224F - warmth * 0.05F, 0.5F + warmth * 0.1F, 1.0F);
        net.minecraft.world.level.biome.BiomeSpecialEffects.Builder effects = new net.minecraft.world.level.biome.BiomeSpecialEffects.Builder()
                .waterColor(4159204).waterFogColor(329011).fogColor(12638463).skyColor(sky)
                .ambientMoodSound(net.minecraft.world.level.biome.AmbientMoodSettings.LEGACY_CAVE_SETTINGS).backgroundMusic(music);
        Biome.BiomeBuilder builder = new Biome.BiomeBuilder().hasPrecipitation(precipitation != Biome.Precipitation.NONE).temperature(temperature)
                .downfall(downfall).specialEffects(effects.build()).mobSpawnSettings(spawns.build()).generationSettings(generation.build());
        return biomeCategory(builder, category).build();
    }

    static void unsupported(String what) {
        if (WARNED.add(what)) LOG.warn("1.18.2: {} has no NeoForge counterpart and is ignored", what);
    }

    static {
        // an equal feature of the next world must not get the closed world's holder
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(() -> {
            DIRECT_FEATURES.clear();
        });
    }
}
