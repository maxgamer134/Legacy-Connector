package org.kylebeep.legacyconnector.core.worldgen;

import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;

/**
 * Which legacy biome a place gets, from its climate and its area ({@link BiomeAreas}).
 *
 * <p>The climate decides which vanilla biome belongs there. The legacy biomes modelled on that one (its "analog") and the analog itself then compete for
 * the area, each winning as often as its weight says: with one legacy biome of weight 10 against the analog's {@link BiomePlacement#ANALOG_WEIGHT} (20),
 * the legacy biome gets a third of the areas. Every competitor draws its own number for the area, so adding a biome only changes the areas it wins.
 *
 * @param <T> what a biome is given out as (a holder in the game)
 */
final class LegacyBiomeLayout<T> {
    /** One biome competing for the areas of an analog; {@code biome} is null for the analog itself and where the terrain does not suit the biome. */
    private record Competitor<T>(T biome, long salt, double weight) {}

    /** The competitors at one kind of climate and terrain. */
    record Contest<T>(ResourceKey<Biome> analog, List<Competitor<T>> competitors) {
        /** The legacy biome that wins {@code area}, or null when the place keeps the biome it has. */
        T winner(long area) {
            T winner = null;
            double best = Double.MAX_VALUE;
            for (Competitor<T> c : competitors) {
                // the smallest of such numbers belongs to a competitor with probability weight / total weight
                double drawn = -Math.log(1 - BiomeAreas.fraction(BiomeAreas.mix(area ^ c.salt))) / c.weight;
                if (drawn < best) {
                    best = drawn;
                    winner = c.biome;
                }
            }
            return winner;
        }
    }

    private final Climate.ParameterList<Contest<T>> climates;

    /**
     * @param base the vanilla climate layout
     * @param valueOf gives a biome out as {@code T}
     * @param frequency scales the weight of the legacy biomes against their analogs
     */
    LegacyBiomeLayout(List<Pair<Climate.ParameterPoint, ResourceKey<Biome>>> base, List<BiomePlacement.Entry> entries,
            Function<ResourceKey<Biome>, T> valueOf, double frequency) {
        Map<ResourceKey<Biome>, List<BiomePlacement.Entry>> byAnalog = new LinkedHashMap<>();
        for (BiomePlacement.Entry e : entries) byAnalog.computeIfAbsent(e.analog(), k -> new ArrayList<>()).add(e);
        var regionShares = BiomePlacement.regionShares(entries, frequency);
        Contest<T> none = new Contest<>(null, List.of());
        Map<List<Object>, Contest<T>> made = new HashMap<>();
        List<Pair<Climate.ParameterPoint, Contest<T>>> out = new ArrayList<>(base.size());
        for (var pair : base) {
            ResourceKey<Biome> analog = pair.getSecond();
            List<BiomePlacement.Entry> group = byAnalog.get(analog);
            if (group == null) {
                out.add(Pair.of(pair.getFirst(), none));
                continue;
            }
            boolean flat = BiomePlacement.flatTerrain(pair.getFirst());
            Contest<T> contest = made.computeIfAbsent(List.of(analog, flat), k -> {
                List<Competitor<T>> all = new ArrayList<>();
                double weights = BiomePlacement.ANALOG_WEIGHT;
                for (BiomePlacement.Entry e : group) weights += Math.max(1, e.weight()) * frequency;
                double left = 1;
                for (BiomePlacement.Entry e : group) {
                    ResourceKey<Biome> biome = e.flat() && !flat ? null : e.biome();
                    // its share by weight, and never less than TerraBlender's regions would give it
                    double share = Math.max(Math.max(1, e.weight()) * frequency / weights, regionShares.getOrDefault(analog, Map.of()).getOrDefault(e.biome(), 0.0));
                    left -= share;
                    all.add(new Competitor<>(biome == null ? null : valueOf.apply(biome), salt(e.biome()), share));
                }
                all.add(new Competitor<>(null, salt(analog), Math.max(left, BiomePlacement.ANALOG_WEIGHT / weights / 2)));
                return new Contest<>(analog, List.copyOf(all));
            });
            out.add(Pair.of(pair.getFirst(), contest));
        }
        climates = new Climate.ParameterList<>(out);
    }

    /** The biomes competing at a climate. */
    Contest<T> at(Climate.TargetPoint climate) {
        return climates.findValue(climate);
    }

    /** A number that depends only on the biome's name. */
    private static long salt(ResourceKey<Biome> biome) {
        return BiomeAreas.mix(biome.identifier().toString().hashCode());
    }
}
