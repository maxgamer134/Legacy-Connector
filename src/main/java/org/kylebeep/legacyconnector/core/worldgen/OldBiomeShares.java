package org.kylebeep.legacyconnector.core.worldgen;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import org.kylebeep.legacyconnector.core.worldgen.OldBiomeMap.ClimateList;
import org.kylebeep.legacyconnector.core.worldgen.OldBiomeMap.Drawn;
import org.kylebeep.legacyconnector.core.worldgen.OldBiomeMap.Kind;
import org.kylebeep.legacyconnector.core.worldgen.OldBiomeMap.Relief;
import org.kylebeep.legacyconnector.core.worldgen.OldBiomeMap.Source;

/**
 * How much of its old share a mod's biome loses where {@link OldBiomeMap} lays the old map over the modern land (rivers, shores, slopes, ground that does not
 * fit it), and how much of the game's own land makes up for it: a swamp takes modern swamps first, by its weight beside the game's own swamp; the rest comes
 * from further old maps, drawn by the same layers with other seeds, of which each biome is taken in the part of the areas it needs.
 *
 * <p>What the modern land is like is measured in the world itself, so other mods' terrain counts too.
 */
final class OldBiomeShares {
    /** A place of the modern overworld. {@code land}: no ocean. */
    record Ground(Kind kind, Climate.TargetPoint climate, boolean land) {}

    @FunctionalInterface
    interface Land {
        Ground at(int x, int z);
    }

    /**
     * The part of its land the old game gave the biomes of a climate's list, hot to icy, after its own rivers, beaches and edges: 1.7.10's whole stack, counted
     * by BiomeAmounts over three seeds and 262144 blocks a side, for each 1 of what the map laid over the modern land gives them there.
     */
    static final double[] OLD = {0, 0.212, 0.293, 0.315, 0.107};

    /** The same for a biome on no list, over all climates. */
    private static final double REST = OLD[1] + OLD[2] + OLD[3] + OLD[4];

    /** More maps than this are not laid, however little of the land fits a biome. */
    static final double MOST = 4;

    /** Points a side, and quarts between them: 16 km, wider than the climates' areas, so that every point counts for itself. For the climates alone there are more. */
    private static final int POINTS = 64, CLIMATE_POINTS = 144, STEP = 4096;

    static final OldBiomeShares NONE = new OldBiomeShares();

    private final Map<ResourceKey<Biome>, Double> maps = new HashMap<>();
    private final Map<ResourceKey<Biome>, Double> swamps = new HashMap<>();
    private double most;

    private OldBiomeShares() {}

    /** How many further maps a biome is taken from, 0 when it has its share. */
    double maps(ResourceKey<Biome> biome) {
        return maps.getOrDefault(biome, 0.0);
    }

    /** The largest {@link #maps(ResourceKey)}. */
    double most() {
        return most;
    }

    /** The part of its share of the modern swamps a biome needs, 0 to 1. */
    double swamps(ResourceKey<Biome> biome) {
        return swamps.getOrDefault(biome, 0.0);
    }

    /** For the log: the further maps and the part of the swamps each biome takes. */
    @Override
    public String toString() {
        var out = new java.util.TreeMap<String, String>();
        maps.forEach((biome, n) -> out.put(biome.identifier().toString(), String.format(java.util.Locale.ROOT, "%.2f maps", n)));
        swamps.forEach((biome, n) -> out.merge(biome.identifier().toString(), String.format(java.util.Locale.ROOT, "%.2f of its swamps", n), (a, b) -> a + ", " + b));
        return out.toString();
    }

    /** {@code climates}: the old climate of a place. */
    static OldBiomeShares measure(List<Source> sources, Land land, OldBiomeMap.Cells climates, boolean ownGround) {
        List<Ground> ground = new ArrayList<>();
        for (int x = 0; x < POINTS; x++) for (int z = 0; z < POINTS; z++) {
            Ground g = land.at((x - POINTS / 2) * STEP + STEP / 2, (z - POINTS / 2) * STEP + STEP / 2);
            if (g.land) ground.add(g);
        }
        double[] now = new double[5];
        for (int x = 0; x < CLIMATE_POINTS; x++) for (int z = 0; z < CLIMATE_POINTS; z++) {
            now[climates.climate((x - CLIMATE_POINTS / 2) * STEP, (z - CLIMATE_POINTS / 2) * STEP)] += 1.0 / (CLIMATE_POINTS * CLIMATE_POINTS);
        }
        return ground.isEmpty() ? NONE : of(sources, ground, now, ownGround);
    }

    /** One biome in the count. {@code drawn}: the part of the land the map gives it, 0 for one that is on no list. */
    private record Row(Drawn biome, double drawn, double wanted, List<ClimateList> lists) {}

    static OldBiomeShares of(List<Source> sources, List<Ground> ground, boolean ownGround) {
        double[] now = new double[5];
        for (Ground g : ground) now[OldBiomeMap.climate(g.climate.temperature())] += 1.0 / ground.size();
        return of(sources, ground, now, ownGround);
    }

    /** {@code now}: the part of each climate, by its number. */
    private static OldBiomeShares of(List<Source> sources, List<Ground> ground, double[] now, boolean ownGround) {
        var out = new OldBiomeShares();
        List<Row> all = new ArrayList<>();
        List<Row> before = new ArrayList<>();
        Map<Row, Double> stands = new HashMap<>();
        for (Source source : sources) {
            List<ClimateList> lists = source.lists();
            List<Row> own = new ArrayList<>();
            for (Drawn d : source.biomes()) {
                double drawn = 0, old = 0;
                for (ClimateList list : lists) {
                    double part = list.mods().getOrDefault(d.id(), 0) / (double) Math.max(1, list.all());
                    drawn += now[list.climate()] * part;
                    old += OLD[list.climate()] * part;
                }
                own.add(new Row(d, drawn, drawn > 0 ? old / drawn : REST, lists));
            }
            for (Row r : own) stands.put(r, both(r, null, ground, ownGround) * free(r, before, ground, ownGround)); // an earlier version's map goes first
            all.addAll(own);
            before.addAll(own);
        }
        for (Row r : all) {
            double has = stands.get(r), needs = r.wanted - has;
            if (needs <= 0 || has <= 0) continue;
            double free = free(r, all, ground, ownGround);
            if (r.biome.relief() == Relief.LOW && r.drawn > 0) {
                double gain = swampPart(r, sources, ground) * free / r.drawn;
                if (gain > 0) {
                    double part = Math.min(1, needs / gain);
                    out.swamps.put(r.biome.biome(), part);
                    needs -= part * gain;
                }
            }
            double maps = Math.min(MOST, needs / (has * Math.max(0.05, free)));
            if (maps < 0.01) continue;
            out.maps.put(r.biome.biome(), maps);
            out.most = Math.max(out.most, maps);
        }
        return out;
    }

    /** The part of the land where a biome can stand, and another one too. */
    private static double both(Row a, Row b, List<Ground> ground, boolean ownGround) {
        int n = 0;
        for (Ground g : ground) if (OldBiomeMap.stands(a.biome, g.kind, g.climate, ownGround) && (b == null || OldBiomeMap.stands(b.biome, g.kind, g.climate, ownGround))) n++;
        return n / (double) ground.size();
    }

    /** The part of a biome's ground that these leave free. */
    private static double free(Row r, List<Row> taken, List<Ground> ground, boolean ownGround) {
        double mine = both(r, null, ground, ownGround), free = 1;
        if (mine == 0) return 0;
        Map<String, Double> known = new HashMap<>();
        for (Row t : taken) {
            if (t.drawn == 0) continue;
            String like = t.biome.relief() + " " + t.biome.biome().equals(t.biome.river()) + t.biome.biome().equals(t.biome.shore());
            Double part = known.get(like);
            if (part == null) known.put(like, part = both(r, t, ground, ownGround) / mine);
            free -= t.drawn * part;
        }
        return Math.max(0, free);
    }

    /** The part of the land that is modern swamp and a biome's by its weight. */
    private static double swampPart(Row r, List<Source> sources, List<Ground> ground) {
        double sum = 0;
        for (Ground g : ground) {
            if (g.kind != Kind.SWAMP) continue;
            ClimateList list = swampList(swampLists(r.lists, source(r, sources)), OldBiomeMap.climate(g.climate.temperature()));
            if (list != null) sum += list.mods().getOrDefault(r.biome.id(), 0) / (double) list.all();
        }
        return sum / ground.size();
    }

    private static List<Drawn> source(Row r, List<Source> sources) {
        for (Source s : sources) if (s.biomes().contains(r.biome)) return s.biomes();
        return List.of(r.biome);
    }

    /** The lists with a mod's swamp beside the game's: the swamps alone, with the weight of the game's as {@code game}. */
    static List<ClimateList> swampLists(List<ClimateList> lists, List<Drawn> biomes) {
        List<ClimateList> out = new ArrayList<>();
        for (ClimateList list : lists) {
            Map<Integer, Integer> mods = new java.util.TreeMap<>();
            for (Drawn d : biomes) if (d.relief() == Relief.LOW && list.mods().containsKey(d.id())) mods.put(d.id(), list.mods().get(d.id()));
            if (list.swamp() > 0 && !mods.isEmpty()) out.add(new ClimateList(list.climate(), list.swamp(), list.swamp(), mods));
        }
        return out;
    }

    /** The list a modern swamp of a climate goes by: the climate's own or one next to it. */
    static ClimateList swampList(List<ClimateList> lists, int climate) {
        for (ClimateList list : lists) if (Math.abs(climate - list.climate()) <= 1) return list;
        return null;
    }
}
