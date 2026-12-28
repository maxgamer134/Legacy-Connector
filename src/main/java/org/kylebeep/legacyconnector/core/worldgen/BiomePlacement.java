package org.kylebeep.legacyconnector.core.worldgen;

import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.kylebeep.legacyconnector.v1_16_5.world.OverworldSurface1165;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Which legacy mod biomes belong in the overworld, and where: each is modelled on a vanilla land biome (its "analog", chosen by the legacy family from
 * the legacy climate and type tags) and shares that biome's climate.
 *
 * <p>When TerraBlender is installed the biomes are TerraBlender regions ({@link #region}), which share the world with other mods' regions. Without it, or
 * when no region could be registered, {@link OwnBiomePlacement} places them. Never both. The land biomes of versions with a layered biome map (1.7.10 and
 * 1.12.2 families) are placed by that map instead, with and without TerraBlender ({@link OldBiomeMap}).
 */
public final class BiomePlacement {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Biomes");

    /** A legacy biome, the vanilla biome whose climate points it shares and its legacy generation weight (> 0). Its variants: {@link BiomeVariants}. */
    public record Entry(ResourceKey<Biome> biome, ResourceKey<Biome> analog, int weight, boolean flat) {
        public Entry(ResourceKey<Biome> biome, ResourceKey<Biome> analog, int weight) {
            this(biome, analog, weight, false);
        }
    }

    /** Erosion of vanilla's hilly bands 1 and 2 (-0.78 to -0.2225, quantised): rolling hills to steep slopes, below the peaks of band 0. */
    public static final long HILL_EROSION_MIN = -7800L;
    public static final long HILL_EROSION_MAX = -2225L;

    /**
     * A legacy biome with (almost) no relief (root height near sea level, height variation <= 0.1) only takes the analog's points where
     * the modern terrain is flat as well: erosion from 0.05 up (vanilla's erosion bands 4-6, where the terrain spline gives rolling
     * to flat ground). The terrain of 1.21 comes from the climate point, not from the biome, so this is how a legacy biome's own
     * height is honoured; elsewhere the analog keeps the point. Without it a flat "city" biome sat on windswept analog hills and
     * its generator's buildings sank into the mountains (#339).
     */
    public static final long FLAT_EROSION_MIN = 500L; // 0.05 * 10000 (Climate.Parameter quantisation)

    /** Continentalness from 0.03 up (vanilla's mid-inland and far-inland bands): above the sea, not coast, near-inland or ocean floor (a flat city under water, #339). */
    public static final long FLAT_CONTINENTALNESS_MIN = 300L;

    static boolean flatTerrain(Climate.ParameterPoint p) {
        return p.erosion().min() >= FLAT_EROSION_MIN && p.continentalness().min() >= FLAT_CONTINENTALNESS_MIN;
    }

    private static final java.util.List<Supplier<List<Entry>>> suppliers = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static boolean terraBlenderRegistered;

    private BiomePlacement() {}

    /** Installed by a legacy family once its biomes and their weights are known (after postInit). */
    public static synchronized void setEntries(Supplier<List<Entry>> supplier) {
        if (!suppliers.contains(supplier)) suppliers.add(supplier); // each legacy version adds its own source; entries() concatenates them
    }

    /** For tests: takes a source out again. */
    static synchronized void removeEntries(Supplier<List<Entry>> supplier) {
        suppliers.remove(supplier);
    }

    /** The legacy biomes to place in the overworld by climate, without those {@link OldBiomeMap} places (empty when there are none or they cannot be read). */
    public static List<Entry> entries() {
        List<Entry> all = new ArrayList<>();
        for (Supplier<List<Entry>> supplier : suppliers) {
            try {
                List<Entry> list = supplier.get();
                if (list != null) all.addAll(list);
            } catch (RuntimeException | LinkageError e) { // only this legacy version's biomes are missing
                LOG.warn("Legacy biome placement data could not be read: {}", e.toString());
            }
        }
        return OldBiomeMap.uncovered(all);
    }

    private static boolean commonSetupDone;

    /**
     * TerraBlender's regions may only be registered from common setup (enqueued work): touching {@code terrablender.api.Regions}
     * earlier runs its static setup before TerraBlender's config is loaded, which fails and breaks the class for every mod (the
     * legacy biomes registered it right after legacy loading, during the registry events, and VanillaBackport crashed in ATM10).
     */
    public static void onCommonSetup(net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            synchronized (BiomePlacement.class) {
                commonSetupDone = true;
            }
            registerTerraBlender();
            NeoForge.EVENT_BUS.addListener((ServerAboutToStartEvent e) -> {
                OwnBiomePlacement.bind(e.getServer());
                OldBiomeMap.bind(e.getServer());
            });
            NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> {
                OwnBiomePlacement.clear();
                OldBiomeMap.clear();
                BiomeVariants.clear();
            });
            // last: TerraBlender and the lines above have placed the biomes these are variants of
            NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (ServerAboutToStartEvent e) -> BiomeVariants.bind(e.getServer()));
            if (org.kylebeep.legacyconnector.core.NativeMods.isLoaded("terrablender")) {
                try {
                    // looked up by name, as the region: 1.16 biomes' own surface builders in the overworld
                    Class.forName("org.kylebeep.legacyconnector.compat.terrablender.LegacySurfaceRules", true, BiomePlacement.class.getClassLoader())
                            .getMethod("register").invoke(null);
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    LOG.warn("1.16 surface builders could not join the overworld's surface rules: {}", e.toString());
                }
            } else {
                OverworldSurface1165.enable();
            }
        });
    }

    /** Registers the TerraBlender regions when TerraBlender is installed. */
    public static synchronized void registerTerraBlender() {
        if (terraBlenderRegistered || !commonSetupDone || !org.kylebeep.legacyconnector.core.NativeMods.isLoaded("terrablender")) return;
        List<Entry> list = entries();
        if (list.isEmpty() || org.kylebeep.legacyconnector.core.LegacyConfig.legacyBiomeFrequency() <= 0) return;
        int[] weights = regionWeights(list, org.kylebeep.legacyconnector.core.LegacyConfig.legacyBiomeFrequency());
        try {
            // The bridge class is looked up by name so a failure to link TerraBlender's API is caught here instead of failing the mod.
            Class<?> region = Class.forName("org.kylebeep.legacyconnector.compat.terrablender.LegacyRegion", true,
                    BiomePlacement.class.getClassLoader());
            for (int i = 0; i < weights.length; i++) {
                region.getMethod("register", int.class, int.class, int.class).invoke(null, i, weights.length, weights[i]);
                terraBlenderRegistered = true;
            }
            LOG.info("Legacy biomes: TerraBlender region registered (total weight {}, {} biome(s) over {} region(s))",
                    java.util.Arrays.stream(weights).sum(), list.size(), weights.length);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.error("TerraBlender regions could not be registered{}", terraBlenderRegistered ? "; some legacy biomes will not generate" : "; Legacy Connector places the legacy biomes itself", e);
        }
    }

    public static boolean hasTerraBlenderRegion() {
        return terraBlenderRegistered;
    }

    /** The vanilla overworld climate layout (parameter points to biome keys), independent of any registry. */
    public static List<Pair<Climate.ParameterPoint, ResourceKey<Biome>>> vanillaOverworld() {
        return MultiNoiseBiomeSourceParameterList.knownPresets().get(MultiNoiseBiomeSourceParameterList.Preset.OVERWORLD).values();
    }

    /**
     * Weight the vanilla analog keeps in each of its parameter points: a vanilla biome is in two of Forge 1.7.10's
     * {@code BiomeManager} climate lists with weight 10 each, so a legacy biome of weight 10 takes a third of its analog's points.
     */
    public static final int ANALOG_WEIGHT = 20;

    /**
     * The weight of each region the legacy biomes need, against 10 for TerraBlender's vanilla region: legacy biomes of total weight
     * 30 take as much land as it. At most 12 in total, unless there are more regions than that (each weighs at least 1).
     */
    static int[] regionWeights(List<Entry> entries, double frequency) {
        int total = 0;
        for (Entry e : entries) total += e.weight();
        int[] weights = new int[regionCount(entries)];
        int weight = Math.max(weights.length, Math.max(1, Math.min(12, Math.round((float) (total / 3.0F * frequency)))));
        for (int i = 0; i < weights.length; i++) weights[i] = weight / weights.length + (i < weight % weights.length ? 1 : 0);
        return weights;
    }

    /** The entries whose biomes are in {@code registry}. */
    static List<Entry> entries(Registry<Biome> registry) {
        return entries().stream()
                .filter(e -> registry.containsKey(e.biome()) && registry.containsKey(e.analog())).toList();
    }

    /** Region {@code index} of {@code count}: the vanilla overworld's climate layout with the legacy biomes this world knows in it. */
    public static List<Pair<Climate.ParameterPoint, ResourceKey<Biome>>> overworldRegion(Registry<Biome> registry, int index, int count) {
        return region(vanillaOverworld(), entries(registry), index, count, k -> k, k -> k, org.kylebeep.legacyconnector.core.LegacyConfig.legacyBiomeFrequency());
    }

    /** The most TerraBlender regions the legacy biomes are spread over (each holds a copy of the climate layout). */
    public static final int MAX_REGIONS = 16;

    /** How many TerraBlender regions the legacy biomes need: one per biome of the most crowded analog. */
    public static int regionCount(List<Entry> entries) {
        Map<ResourceKey<Biome>, Integer> sizes = new HashMap<>();
        int max = 1;
        for (Entry e : entries) max = Math.max(max, sizes.merge(e.analog(), 1, Integer::sum));
        return Math.min(MAX_REGIONS, max);
    }

    /**
     * {@code base} as one of {@code count} regions: all points of an analog go to ONE biome in it, so a legacy biome fills a whole
     * area instead of a slice of a climate interval (slices of the humidity axis show in the world as thin contour bands next to
     * each other). Over the regions each biome of an analog gets a number of regions in proportion to its weight (at least one);
     * the analog takes its own share ({@code ANALOG_WEIGHT}) of the regions that are left. With more biomes than regions a
     * region shares the analog's points among several biomes by erosion band.
     */
    public static <T> List<Pair<Climate.ParameterPoint, T>> region(List<Pair<Climate.ParameterPoint, T>> base, List<Entry> entries,
            int index, int count, Function<T, ResourceKey<Biome>> keyOf, Function<ResourceKey<Biome>, T> valueOf, double frequency) {
        if (frequency <= 0 || entries.isEmpty()) return base;
        Map<ResourceKey<Biome>, List<ResourceKey<Biome>>> chosen = chosen(entries, index, count, frequency);
        java.util.Set<ResourceKey<Biome>> flatBiomes = new java.util.HashSet<>();
        for (Entry e : entries) if (e.flat()) flatBiomes.add(e.biome());
        Map<ResourceKey<Biome>, T> values = new HashMap<>();
        List<Pair<Climate.ParameterPoint, T>> out = new ArrayList<>(base.size());
        for (Pair<Climate.ParameterPoint, T> pair : base) {
            ResourceKey<Biome> key = keyOf.apply(pair.getSecond());
            List<ResourceKey<Biome>> here = key == null ? null : chosen.get(key);
            if (here == null || here.isEmpty()) {
                out.add(pair);
                continue;
            }
            Climate.Parameter erosion = pair.getFirst().erosion();
            int band = Math.floorMod(Long.hashCode(erosion.min() * 31 + erosion.max()), here.size());
            ResourceKey<Biome> pick = here.get(band);
            if (flatBiomes.contains(pick) && !flatTerrain(pair.getFirst())) { // relief here: a flat legacy biome stays out
                out.add(pair);
                continue;
            }
            out.add(Pair.of(pair.getFirst(), values.computeIfAbsent(pick, valueOf)));
        }
        return out;
    }

    /** The biomes that take each analog's points in region {@code index} of {@code count} (an empty list: the analog keeps them). */
    private static Map<ResourceKey<Biome>, List<ResourceKey<Biome>>> chosen(List<Entry> entries, int index, int count, double frequency) {
        Map<ResourceKey<Biome>, List<Entry>> byAnalog = new LinkedHashMap<>();
        entries.stream().sorted(Comparator.comparing(e -> e.biome().identifier()))
                .forEach(e -> byAnalog.computeIfAbsent(e.analog(), k -> new ArrayList<>()).add(e));
        Map<ResourceKey<Biome>, List<ResourceKey<Biome>>> chosen = new HashMap<>();
        int turn = 0; // analogs start at different regions, so one region is not "everyone's first biome"
        for (var group : byAnalog.entrySet()) {
            List<Entry> list = group.getValue();
            List<ResourceKey<Biome>> here = new ArrayList<>();
            if (list.size() > count) {
                for (int i = index; i < list.size(); i += count) here.add(list.get(i).biome());
            } else {
                ResourceKey<Biome> biome = slots(list, count, frequency).get((index + turn) % count);
                if (biome != null) here.add(biome); // null: the analog keeps its points in this region
            }
            chosen.put(group.getKey(), here);
            turn++;
        }
        return chosen;
    }

    /** The weight of TerraBlender's vanilla overworld region unless its config says otherwise. */
    static final int VANILLA_REGION_WEIGHT = 10;

    /** By analog, the share of its land each legacy biome has when TerraBlender places the biomes: without TerraBlender none gets less. */
    static Map<ResourceKey<Biome>, Map<ResourceKey<Biome>, Double>> regionShares(List<Entry> entries, double frequency) {
        int[] weights = regionWeights(entries, frequency);
        double total = VANILLA_REGION_WEIGHT + java.util.Arrays.stream(weights).sum();
        Map<ResourceKey<Biome>, Map<ResourceKey<Biome>, Double>> shares = new HashMap<>();
        for (int i = 0; i < weights.length; i++) {
            double land = weights[i] / total;
            chosen(entries, i, weights.length, frequency).forEach((analog, here) -> {
                for (ResourceKey<Biome> biome : here) shares.computeIfAbsent(analog, k -> new HashMap<>()).merge(biome, land / here.size(), Double::sum);
            });
        }
        return shares;
    }

    /** {@code count} region slots of one analog ({@code null} = the analog itself): every legacy biome at least one, the rest by weight. */
    private static List<ResourceKey<Biome>> slots(List<Entry> list, int count, double frequency) {
        double[] weight = new double[list.size() + 1];
        int[] got = new int[list.size() + 1];
        weight[list.size()] = ANALOG_WEIGHT;
        for (int i = 0; i < list.size(); i++) {
            weight[i] = Math.max(1, list.get(i).weight()) * frequency;
            got[i] = 1;
        }
        for (int left = count - list.size(); left > 0; left--) {
            int best = 0;
            for (int i = 1; i < weight.length; i++) {
                if (weight[i] / (got[i] + 1) > weight[best] / (got[best] + 1)) best = i;
            }
            got[best]++;
        }
        // interleaved, so one biome's regions are spread over the indices
        List<ResourceKey<Biome>> slots = new ArrayList<>(count);
        for (int round = 0; slots.size() < count; round++) {
            for (int i = 0; i < got.length && slots.size() < count; i++) {
                if (got[i] > round) slots.add(i == list.size() ? null : list.get(i).biome());
            }
        }
        return slots;
    }
}
