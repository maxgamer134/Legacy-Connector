package org.kylebeep.legacyconnector.v1_18_2.world;

import java.util.List;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.carver.ConfiguredWorldCarver;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.neoforged.neoforge.common.world.BiomeGenerationSettingsBuilder;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * Forge 1.16.5 to 1.18.2's {@code BiomeGenerationSettingsBuilder} (what {@code BiomeLoadingEvent.getGeneration()} answers). In Forge it extended the
 * game's {@code BiomeGenerationSettings.Builder}, so mods hand it to their own methods typed with the game's builder and to vanilla's
 * {@code BiomeDefaultFeatures.addXxx(Builder)}. NeoForge's builder of the same name extends only the plain builder, a sibling of {@code Builder}: the
 * jar's code would not verify ("BiomeGenerationSettingsBuilder is not assignable to BiomeGenerationSettings$Builder"). The Forge class is renamed to
 * this one ({@code forge-classes.tsv} of stage B), which IS a game {@code Builder}: everything it receives goes to the biome modifier's builder, and
 * features named by key (vanilla's default features) are looked up in the running world, as vanilla's own builder would.
 */
public class GenerationSettingsBuilder1182 extends BiomeGenerationSettings.Builder {
    private final BiomeGenerationSettings.PlainBuilder target;

    /** The builder of a biome being modified. */
    public GenerationSettingsBuilder1182(BiomeGenerationSettings.PlainBuilder target) {
        super(worldLookup(Registries.PLACED_FEATURE), worldLookup(Registries.CONFIGURED_CARVER));
        this.target = target;
    }

    /** Forge's {@code new BiomeGenerationSettingsBuilder(settings)}: a builder holding a copy of the settings. */
    public GenerationSettingsBuilder1182(BiomeGenerationSettings original) {
        this(new BiomeGenerationSettingsBuilder(original));
        org.kylebeep.legacyconnector.v1_16_5.world.BiomeTerrain1165.copied(this, original);
    }

    /** The builder additions go to (the biome modifier's own); {@code builder} itself when it is no stand-in. */
    public static Object unwrap(Object builder) {
        return builder instanceof GenerationSettingsBuilder1182 b ? b.target : builder;
    }

    @Override
    public BiomeGenerationSettings.PlainBuilder addFeature(GenerationStep.Decoration step, Holder<PlacedFeature> feature) {
        target.addFeature(step, feature);
        return this;
    }

    @Override
    public BiomeGenerationSettings.PlainBuilder addFeature(int step, Holder<PlacedFeature> feature) {
        target.addFeature(step, feature);
        return this;
    }

    @Override
    public BiomeGenerationSettings.PlainBuilder addCarver(GenerationStep.Carving step, Holder<ConfiguredWorldCarver<?>> carver) {
        target.addCarver(step, carver);
        return this;
    }

    /** 1.16's {@code addCarver(step, configuredCarver)} (a value; a holder since 1.18): the carver as a direct holder. */
    public BiomeGenerationSettings.Builder addCarver(GenerationStep.Carving step, ConfiguredWorldCarver<?> carver) {
        target.addCarver(step, Holder.direct(carver));
        return this;
    }

    @Override
    public BiomeGenerationSettings build() {
        return target.build();
    }

    /**
     * Forge 36's {@code getSurfaceBuilder()} (1.16): the surface builder given to this builder, else the loading biome's own (1.16's surface builders:
     * {@code BiomeTerrain1165}).
     */
    public Optional<java.util.function.Supplier<org.kylebeep.legacyconnector.v1_16_5.migrate.ConfiguredSurfaceBuilder1165>> getSurfaceBuilder() {
        org.kylebeep.legacyconnector.v1_16_5.migrate.ConfiguredSurfaceBuilder1165 surface =
                org.kylebeep.legacyconnector.v1_16_5.world.BiomeTerrain1165.pendingSurface(this);
        return surface == null ? Optional.empty() : Optional.of(() -> surface);
    }

    /** 1.16's {@code surfaceBuilder(() -> configured)} on the loading biome's builder: the biome's 1.16 surface builder from now on. */
    public BiomeGenerationSettings.Builder surfaceBuilder(java.util.function.Supplier<?> surface) {
        org.kylebeep.legacyconnector.v1_16_5.world.BiomeTerrain1165.surfaceBuilder(this, surface);
        return this;
    }

    /** Forge's live feature list of a step (additions and removals change the biome). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public List<Holder<PlacedFeature>> getFeatures(GenerationStep.Decoration step) {
        if (target instanceof BiomeGenerationSettingsBuilder forge) return (List) new FeatureList(forge.getFeatures(step), false);
        throw new UnsupportedOperationException("getFeatures of a plain generation builder");
    }

    /**
     * 1.16/1.17 Forge's {@code getFeatures(step)} (stage A2 row): the same live list, whose entries read as {@code Supplier<ConfiguredFeature>}s
     * ({@link FeatureEntry1182}), so {@code removeIf(s -> s.get() == Features.X)} finds them; 1.18.2 code gets the biome's own holders.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static List<Object> legacyFeatures(GenerationSettingsBuilder1182 builder, GenerationStep.Decoration step) {
        if (builder.target instanceof BiomeGenerationSettingsBuilder forge) return new FeatureList(forge.getFeatures(step), true);
        throw new UnsupportedOperationException("getFeatures of a plain generation builder");
    }

    /**
     * Forge's live feature list of a step, taking what older mods add to it: 1.16/1.17's list held {@code Supplier<ConfiguredFeature>}s
     * ({@code getFeatures(step).add(() -> feature)}), which become placed features as {@code addFeature} makes them (a decorated feature keeps its
     * placement, the biome check follows).
     */
    static final class FeatureList extends java.util.AbstractList<Object> implements java.util.RandomAccess {
        private final List<Holder<PlacedFeature>> list;
        /** Entries read as suppliers of the configured feature (1.16/1.17 code), else as the biome's holders (1.18.2 code). */
        private final boolean suppliers;

        FeatureList(List<Holder<PlacedFeature>> list, boolean suppliers) {
            this.list = list;
            this.suppliers = suppliers;
        }

        private Object entry(Holder<PlacedFeature> h) {
            return h == null || !suppliers ? h : new FeatureEntry1182(h);
        }

        @SuppressWarnings("unchecked")
        static Holder<PlacedFeature> holder(Object o) {
            o = FeatureEntry1182.unwrap(o);
            Object v = o instanceof Holder<?> ? o : o instanceof java.util.function.Supplier<?> s ? s.get() : o;
            if (v instanceof Holder<?> h) return (Holder<PlacedFeature>) h;
            if (v instanceof PlacedFeature p) return Holder.direct(p);
            if (v instanceof net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?> c) {
                return org.kylebeep.legacyconnector.v1_17_1.world.Features1171.placed(c);
            }
            throw new ClassCastException("not a feature: " + (v == null ? "null" : v.getClass().getName()));
        }

        @Override
        public Object get(int i) {
            return entry(list.get(i));
        }

        @Override
        public Object remove(int i) {
            return entry(list.remove(i));
        }

        @Override
        public int size() {
            return list.size();
        }

        @Override
        public Object set(int i, Object e) {
            return entry(list.set(i, holder(e)));
        }

        @Override
        public void add(int i, Object e) {
            list.add(i, holder(e));
        }

    }

    /** Forge's live carver list of a step. */
    public List<Holder<ConfiguredWorldCarver<?>>> getCarvers(GenerationStep.Carving step) {
        if (target instanceof BiomeGenerationSettingsBuilder forge) return forge.getCarvers(step);
        throw new UnsupportedOperationException("getCarvers of a plain generation builder");
    }

    /**
     * Holders by key from the world being loaded (biome modifiers run while the server starts, with its registries complete); nothing before a
     * server exists, so a key lookup fails as vanilla's would for an unknown key.
     */
    static <T> HolderGetter<T> worldLookup(ResourceKey<? extends Registry<? extends T>> registry) {
        return new HolderGetter<>() {
            @Override
            public Optional<Holder.Reference<T>> get(ResourceKey<T> key) {
                HolderGetter<T> world = world();
                return world == null ? Optional.empty() : world.get(key);
            }

            @Override
            public Optional<HolderSet.Named<T>> get(TagKey<T> tag) {
                HolderGetter<T> world = world();
                return world == null ? Optional.empty() : world.get(tag);
            }

            @SuppressWarnings({"unchecked", "rawtypes"})
            private HolderGetter<T> world() {
                var server = ServerLifecycleHooks.getCurrentServer();
                if (server == null) return null;
                return (HolderGetter<T>) server.registryAccess().lookup((ResourceKey) registry).orElse(null);
            }
        };
    }
}
