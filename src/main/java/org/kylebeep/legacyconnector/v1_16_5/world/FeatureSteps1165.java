package org.kylebeep.legacyconnector.v1_16_5.world;

import com.google.common.collect.MapMaker;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import org.kylebeep.legacyconnector.core.worldgen.DistinctPlacement;
import org.kylebeep.legacyconnector.v1_17_1.world.Features1171;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 1.16's and 1.17's {@code BiomeGenerationSettings.features} field: per decoration step a list of configured feature suppliers, which mods read, replaced and
 * added to through an accessor when a server starts (Oh The Biomes You'll Go gives every biome its ores and plants that way). 1.18 made it a list of placed
 * feature sets. The list answered here is live and mutable: what a mod adds, removes or replaces is written to the settings at once, a configured feature as
 * the placed feature a biome gets for it. The features that were there keep their placed feature. {@code hasFeature} and the flowers follow, which 1.21.1
 * reads once and keeps.
 */
public final class FeatureSteps1165 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Worldgen");
    private static final Map<BiomeGenerationSettings, Steps> LIVE = new MapMaker().weakKeys().makeMap();
    private static final java.util.concurrent.atomic.AtomicInteger ADDED = new java.util.concurrent.atomic.AtomicInteger();

    private FeatureSteps1165() {
    }

    /** 1.16 {@code settings.features}. */
    public static List<List<Supplier<ConfiguredFeature<?, ?>>>> get(BiomeGenerationSettings settings) {
        Steps live = LIVE.get(settings);
        if (live == null || live.written != settings.features) {
            live = new Steps(settings);
            for (HolderSet<PlacedFeature> set : settings.features) {
                Steps.Step step = live.new Step();
                for (Holder<PlacedFeature> feature : set) step.entries.add(new Present(feature));
                live.steps.add(step);
            }
            live.written = settings.features;
            LIVE.put(settings, live);
        }
        return live;
    }

    /** 1.16 {@code settings.features = features}. */
    public static void set(BiomeGenerationSettings settings, List<? extends List<? extends Supplier<ConfiguredFeature<?, ?>>>> features) {
        if (features == null || features == LIVE.get(settings)) return;
        Steps live = new Steps(settings);
        for (List<? extends Supplier<ConfiguredFeature<?, ?>>> from : features) {
            Steps.Step step = live.new Step();
            if (from != null) step.entries.addAll(from);
            live.steps.add(step);
        }
        live.write();
        LIVE.put(settings, live);
    }

    /** A feature the settings hold: the 1.16 configured feature for a mod that reads it, the same placed feature when it is written back. */
    private record Present(Holder<PlacedFeature> placed) implements Supplier<ConfiguredFeature<?, ?>> {
        @Override
        public ConfiguredFeature<?, ?> get() {
            return GenerationSettings1165.legacyFeature(placed.value());
        }
    }

    /**
     * The placed feature of an entry a mod added, one of its own per biome and entry ({@link DistinctPlacement}): 1.21.1 puts the features of all biomes into
     * one order, which fails for two biomes that list the same two features differently, for a feature listed twice and for equal copies. 1.16 had no such order.
     */
    private static Holder<PlacedFeature> placed(Supplier<ConfiguredFeature<?, ?>> supplier) {
        if (supplier instanceof Present present) return present.placed();
        try {
            PlacedFeature made = Features1171.placed(supplier.get()).value();
            List<PlacementModifier> placement = new ArrayList<>(made.placement());
            placement.add(new DistinctPlacement("added/" + ADDED.incrementAndGet()));
            return Holder.direct(new PlacedFeature(made.feature(), List.copyOf(placement)));
        } catch (RuntimeException | LinkageError e) {
            // the server is being made: one feature that cannot be placed is left out, the world still loads
            LOG.warn("A feature a mod adds to a biome cannot be placed and is left out: {}", e.toString());
            return null;
        }
    }

    private static final class Steps extends AbstractList<List<Supplier<ConfiguredFeature<?, ?>>>> {
        /** Weakly held by the map only through this value: the settings outlive it or go with it. */
        private final java.lang.ref.WeakReference<BiomeGenerationSettings> settings;
        private final List<Step> steps = new ArrayList<>();
        private List<HolderSet<PlacedFeature>> written;

        Steps(BiomeGenerationSettings settings) {
            this.settings = new java.lang.ref.WeakReference<>(settings);
        }

        void write() {
            BiomeGenerationSettings target = settings.get();
            if (target == null) return;
            List<HolderSet<PlacedFeature>> sets = new ArrayList<>();
            for (Step step : steps) sets.add(step.set());
            // the game's own constructor derives the flowers and the feature set from the list
            BiomeGenerationSettings fresh = new BiomeGenerationSettings(Map.of(), List.copyOf(sets));
            target.features = written = fresh.features;
            target.boneMealFeatures = fresh.boneMealFeatures;
            target.featureSet = fresh.featureSet;
        }

        @Override
        public List<Supplier<ConfiguredFeature<?, ?>>> get(int index) {
            return steps.get(index);
        }

        @Override
        public int size() {
            return steps.size();
        }

        @Override
        public void add(int index, List<Supplier<ConfiguredFeature<?, ?>>> from) {
            Step step = new Step();
            step.entries.addAll(from);
            steps.add(index, step);
            write();
        }

        @Override
        public List<Supplier<ConfiguredFeature<?, ?>>> set(int index, List<Supplier<ConfiguredFeature<?, ?>>> from) {
            Step old = steps.get(index);
            if (old == from) return old;
            Step step = new Step();
            step.entries.addAll(from);
            steps.set(index, step);
            write();
            return old;
        }

        @Override
        public List<Supplier<ConfiguredFeature<?, ?>>> remove(int index) {
            Step old = steps.remove(index);
            write();
            return old;
        }

        private final class Step extends AbstractList<Supplier<ConfiguredFeature<?, ?>>> {
            private final List<Supplier<ConfiguredFeature<?, ?>>> entries = new ArrayList<>();
            private final Map<Supplier<ConfiguredFeature<?, ?>>, Holder<PlacedFeature>> made = new java.util.IdentityHashMap<>();
            private HolderSet<PlacedFeature> set;

            HolderSet<PlacedFeature> set() {
                if (set == null) {
                    List<Holder<PlacedFeature>> holders = new ArrayList<>();
                    for (Supplier<ConfiguredFeature<?, ?>> entry : entries) {
                        if (entry == null) continue;
                        // kept over later changes of the step
                        Holder<PlacedFeature> holder = entry instanceof Present present ? present.placed() : made.computeIfAbsent(entry, FeatureSteps1165::placed);
                        if (holder != null && !holders.contains(holder)) holders.add(holder);
                    }
                    set = HolderSet.direct(holders);
                }
                return set;
            }

            private void changed() {
                set = null;
                write();
            }

            @Override
            public Supplier<ConfiguredFeature<?, ?>> get(int index) {
                return entries.get(index);
            }

            @Override
            public int size() {
                return entries.size();
            }

            @Override
            public void add(int index, Supplier<ConfiguredFeature<?, ?>> feature) {
                entries.add(index, feature);
                changed();
            }

            @Override
            public boolean addAll(java.util.Collection<? extends Supplier<ConfiguredFeature<?, ?>>> features) {
                boolean any = entries.addAll(features);
                if (any) changed();
                return any;
            }

            @Override
            public Supplier<ConfiguredFeature<?, ?>> set(int index, Supplier<ConfiguredFeature<?, ?>> feature) {
                Supplier<ConfiguredFeature<?, ?>> old = entries.set(index, feature);
                changed();
                return old;
            }

            @Override
            public Supplier<ConfiguredFeature<?, ?>> remove(int index) {
                Supplier<ConfiguredFeature<?, ?>> old = entries.remove(index);
                changed();
                return old;
            }

            @Override
            public void clear() {
                if (entries.isEmpty()) return;
                entries.clear();
                changed();
            }
        }
    }
}
