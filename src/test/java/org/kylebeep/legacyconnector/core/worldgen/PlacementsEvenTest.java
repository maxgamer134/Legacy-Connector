package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;
import org.junit.jupiter.api.Test;

/** Legacy biomes with TerraBlender (regions) and without it (our own areas): the same biomes, on the same kinds of land, and none of them much rarer without. */
class PlacementsEvenTest {
    private static final List<ResourceKey<Biome>> ANALOGS = List.of(Biomes.PLAINS, Biomes.FOREST, Biomes.DESERT, Biomes.TAIGA, Biomes.JUNGLE, Biomes.SAVANNA);
    /** Enough for the biomes that get much land; a share of a tenth scatters by 4 % of itself, so one that looks too small is measured again with {@link #MANY}. */
    private static final int DRAWS = 6000;
    private static final int MANY = 300_000;

    private static ResourceKey<Biome> key(String name) {
        return ResourceKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath("test", name));
    }

    /** Flat, hilly and other ground for every analog. */
    private static List<Pair<Climate.ParameterPoint, ResourceKey<Biome>>> base() {
        List<Pair<Climate.ParameterPoint, ResourceKey<Biome>>> out = new ArrayList<>();
        Climate.Parameter any = new Climate.Parameter(-10000, 10000), inland = new Climate.Parameter(300, 10000);
        long[][] ground = {{500, 10000}, {-7800, -2225}, {-2200, 450}};
        for (int i = 0; i < ANALOGS.size(); i++) {
            Climate.Parameter humidity = new Climate.Parameter(i * 1000, i * 1000 + 999);
            for (long[] g : ground) out.add(Pair.of(new Climate.ParameterPoint(any, humidity, inland, new Climate.Parameter(g[0], g[1]), any, any, 0), ANALOGS.get(i)));
        }
        return out;
    }

    /** Which share of each point every legacy biome has, by "point biome". */
    private static Map<String, Double> withRegions(List<Pair<Climate.ParameterPoint, ResourceKey<Biome>>> base, List<BiomePlacement.Entry> entries, double frequency) {
        int[] weights = BiomePlacement.regionWeights(entries, frequency);
        int total = BiomePlacement.VANILLA_REGION_WEIGHT;
        for (int w : weights) total += w;
        Map<String, Double> shares = new HashMap<>();
        for (int r = 0; r < weights.length; r++) {
            var region = BiomePlacement.region(base, entries, r, weights.length, k -> k, k -> k, frequency);
            for (int p = 0; p < region.size(); p++) {
                ResourceKey<Biome> biome = region.get(p).getSecond();
                if (biome != base.get(p).getSecond()) shares.merge(p + " " + biome.identifier().getPath(), weights[r] / (double) total, Double::sum);
            }
        }
        return shares;
    }

    private static Map<String, Double> withOurAreas(List<Pair<Climate.ParameterPoint, ResourceKey<Biome>>> base, List<BiomePlacement.Entry> entries, double frequency, int draws) {
        var layout = new LegacyBiomeLayout<ResourceKey<Biome>>(base, entries, k -> k, frequency);
        Map<String, Double> shares = new HashMap<>();
        for (int p = 0; p < base.size(); p++) {
            Climate.ParameterPoint point = base.get(p).getFirst();
            var contest = layout.at(new Climate.TargetPoint(0, middle(point.humidity()), 5000, middle(point.erosion()), 0, 0));
            for (int area = 0; area < draws; area++) {
                ResourceKey<Biome> biome = contest.winner(BiomeAreas.mix(area));
                if (biome != null) shares.merge(p + " " + biome.identifier().getPath(), 1.0 / draws, Double::sum);
            }
        }
        return shares;
    }

    private static long middle(Climate.Parameter range) {
        return (range.min() + range.max()) / 2;
    }

    private static Map<String, Double> perBiome(Map<String, Double> shares) {
        Map<String, Double> out = new HashMap<>();
        shares.forEach((k, v) -> out.merge(k.substring(k.indexOf(' ') + 1), v, Double::sum));
        return out;
    }

    private static List<BiomePlacement.Entry> pack(Random random, int biomes) {
        List<BiomePlacement.Entry> entries = new ArrayList<>();
        for (int i = 0; i < biomes; i++) {
            entries.add(new BiomePlacement.Entry(key("b" + i), ANALOGS.get(random.nextInt(ANALOGS.size())), 10, random.nextInt(5) == 0));
        }
        return entries;
    }

    @Test
    void theSameBiomesOnTheSameGround() {
        var random = new Random(1);
        for (int biomes = 1; biomes <= 40; biomes++) {
            var entries = pack(random, biomes);
            Set<String> regions = new TreeSet<>(withRegions(base(), entries, 1).keySet());
            Set<String> ours = new TreeSet<>(withOurAreas(base(), entries, 1, DRAWS).keySet());
            if (BiomePlacement.regionCount(entries) < BiomePlacement.MAX_REGIONS) assertEquals(regions, ours, biomes + " biomes");
            else assertTrue(ours.containsAll(regions), biomes + " biomes");
        }
    }

    @Test
    void noBiomeIsMuchRarerWithoutTerraBlender() {
        var random = new Random(2);
        StringBuilder worse = new StringBuilder();
        for (double frequency : new double[] {0.5, 1, 2}) {
            for (int biomes = 1; biomes <= 40; biomes++) {
                for (int t = 0; t < 5; t++) {
                    var entries = pack(random, biomes);
                    var regions = perBiome(withRegions(base(), entries, frequency));
                    var ours = perBiome(withOurAreas(base(), entries, frequency, DRAWS));
                    if (regions.entrySet().stream().anyMatch(e -> ours.getOrDefault(e.getKey(), 0.0) < 0.9 * e.getValue())) {
                        ours.clear();
                        ours.putAll(perBiome(withOurAreas(base(), entries, frequency, MANY)));
                    }
                    for (var e : regions.entrySet()) {
                        double here = ours.getOrDefault(e.getKey(), 0.0);
                        if (here < 0.9 * e.getValue()) worse.append(String.format("%n%d biomes, frequency %.1f: %s %.3f, with TerraBlender %.3f", biomes, frequency, e.getKey(), here, e.getValue()));
                    }
                }
            }
        }
        assertEquals("", worse.toString());
    }
}
