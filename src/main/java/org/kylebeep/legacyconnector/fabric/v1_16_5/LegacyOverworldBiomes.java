package org.kylebeep.legacyconnector.fabric.v1_16_5;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import org.kylebeep.legacyconnector.core.worldgen.BiomePlacement;
import org.kylebeep.legacyconnector.core.worldgen.BiomeVariants;

/**
 * Fabric API 1.16.5's {@code OverworldBiomes}: what a mod puts into 1.16's biome layers. The continental biomes are placed as every legacy biome of the
 * overworld ({@link BiomePlacement}: TerraBlender regions, or the layer's own placement), the hills, shores, edges, rivers and variants as
 * {@link BiomeVariants}, as for a Forge 1.16 mod.
 *
 * <p>Fabric's continental weight counts against one entry of the climate's vanilla list (weight 1), Forge's vanilla entries weigh 10.
 */
public final class LegacyOverworldBiomes {
    private LegacyOverworldBiomes() {}

    /** 1.16's hills layer turned about a third of a biome into its hills. */
    private static final double HILLS = 1.0 / 3.0;
    private static final int FORGE_WEIGHT = 10;

    private record Pick(ResourceKey<Biome> biome, double weight) {}

    private static final List<BiomePlacement.Entry> CONTINENTAL = new ArrayList<>();
    private static final Map<ResourceKey<Biome>, List<Pick>> HILLS_OF = new LinkedHashMap<>();
    private static final Map<ResourceKey<Biome>, List<Pick>> SHORES_OF = new LinkedHashMap<>();
    private static final Map<ResourceKey<Biome>, List<Pick>> EDGES_OF = new LinkedHashMap<>();
    private static final Map<ResourceKey<Biome>, List<BiomeVariants.Variant>> VARIANTS_OF = new LinkedHashMap<>();
    private static final Map<ResourceKey<Biome>, ResourceKey<Biome>> RIVER_OF = new LinkedHashMap<>();
    private static boolean placing;
    private static boolean varying;

    public static synchronized void addContinentalBiome(ResourceKey<Biome> biome, LegacyOverworldClimate climate, double weight) {
        if (biome == null || climate == null || !(weight > 0)) return;
        ResourceKey<Biome> analog = switch (climate) {
            case SNOWY -> Biomes.SNOWY_PLAINS;
            case COOL -> Biomes.TAIGA;
            case TEMPERATE -> Biomes.PLAINS;
            case DRY -> Biomes.DESERT;
        };
        CONTINENTAL.add(new BiomePlacement.Entry(biome, analog, (int) Math.max(1, Math.min(1000, Math.round(weight * FORGE_WEIGHT)))));
        if (!placing) {
            placing = true;
            BiomePlacement.setEntries(LegacyOverworldBiomes::continental);
        }
    }

    public static void addHillsBiome(ResourceKey<Biome> primary, ResourceKey<Biome> hills, double weight) {
        add(HILLS_OF, primary, hills, weight);
    }

    public static void addShoreBiome(ResourceKey<Biome> primary, ResourceKey<Biome> shore, double weight) {
        add(SHORES_OF, primary, shore, weight);
    }

    public static void addEdgeBiome(ResourceKey<Biome> primary, ResourceKey<Biome> edge, double weight) {
        add(EDGES_OF, primary, edge, weight);
    }

    /** The climates say where 1.16 replaced the biome; a biome's place in 1.21 is its climate already, so they are not asked again. */
    public static synchronized void addBiomeVariant(ResourceKey<Biome> replaced, ResourceKey<Biome> variant, double chance,
            LegacyOverworldClimate... climates) {
        if (replaced == null || variant == null || !(chance > 0)) return;
        VARIANTS_OF.computeIfAbsent(replaced, k -> new ArrayList<>()).add(new BiomeVariants.Variant(variant, Math.min(1, chance), false));
        vary();
    }

    public static synchronized void setRiverBiome(ResourceKey<Biome> primary, ResourceKey<Biome> river) {
        if (primary == null || river == null) return;
        RIVER_OF.put(primary, river);
        vary();
    }

    private static synchronized void add(Map<ResourceKey<Biome>, List<Pick>> into, ResourceKey<Biome> primary, ResourceKey<Biome> other, double weight) {
        if (primary == null || other == null || !(weight > 0)) return;
        into.computeIfAbsent(primary, k -> new ArrayList<>()).add(new Pick(other, weight));
        vary();
    }

    private static void vary() {
        if (!varying) {
            varying = true;
            BiomeVariants.setSource(new Source());
        }
    }

    static synchronized List<BiomePlacement.Entry> continental() {
        return List.copyOf(CONTINENTAL);
    }

    /** The picks as shares of {@code total} chance, by weight; {@code vanilla}: the weight of what vanilla has there itself. */
    private static List<BiomeVariants.Variant> shares(List<Pick> picks, double total, double vanilla, boolean raised) {
        if (picks == null) return List.of();
        double sum = vanilla;
        for (Pick p : picks) sum += p.weight;
        List<BiomeVariants.Variant> out = new ArrayList<>(picks.size());
        for (Pick p : picks) out.add(new BiomeVariants.Variant(p.biome, total * p.weight / sum, raised));
        return out;
    }

    static final class Source implements BiomeVariants.Source {
        @Override
        public boolean hooked() {
            return true;
        }

        @Override
        public List<BiomeVariants.Variant> inside(ResourceKey<Biome> biome) {
            synchronized (LegacyOverworldBiomes.class) {
                // a vanilla biome has hills of its own, of weight 1 beside the mods'
                double vanilla = biome.identifier().getNamespace().equals("minecraft") ? 1 : 0;
                List<BiomeVariants.Variant> out = new ArrayList<>(VARIANTS_OF.getOrDefault(biome, List.of()));
                out.addAll(shares(HILLS_OF.get(biome), HILLS, vanilla, true));
                return out;
            }
        }

        @Override
        public List<BiomeVariants.Variant> beside(ResourceKey<Biome> biome, ResourceKey<Biome> north, ResourceKey<Biome> east, ResourceKey<Biome> south,
                ResourceKey<Biome> west) {
            synchronized (LegacyOverworldBiomes.class) {
                if (ocean(north) || ocean(east) || ocean(south) || ocean(west)) return shares(SHORES_OF.get(biome), 1, 0, false);
                boolean edge = !biome.equals(north) || !biome.equals(east) || !biome.equals(south) || !biome.equals(west);
                return edge ? shares(EDGES_OF.get(biome), 1, 0, false) : List.of();
            }
        }

        private static boolean ocean(ResourceKey<Biome> biome) {
            return biome.identifier().getPath().endsWith("ocean");
        }

        @Override
        public boolean submerged(ResourceKey<Biome> biome) {
            return false;
        }

        @Override
        public List<BiomeVariants.Variant> river(ResourceKey<Biome> biome) {
            synchronized (LegacyOverworldBiomes.class) {
                ResourceKey<Biome> river = RIVER_OF.get(biome);
                return river == null ? List.of() : List.of(new BiomeVariants.Variant(river, 1, false));
            }
        }
    }
}
