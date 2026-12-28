package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.worldgen.BiomeVariants.Kind;
import org.kylebeep.legacyconnector.core.worldgen.BiomeVariants.Variant;

class BiomeVariantsTest {
    private static final ResourceKey<Biome> WOOD = key("wood");
    private static final ResourceKey<Biome> HILLS = key("wood_hills");
    private static final ResourceKey<Biome> PEAKS = key("wood_peaks");
    private static final ResourceKey<Biome> CLEARING = key("wood_clearing");
    private static final ResourceKey<Biome> EDGE = key("wood_edge");
    private static final ResourceKey<Biome> SHORE = key("wood_shore");
    private static final ResourceKey<Biome> HILL_SHORE = key("hill_shore");
    private static final ResourceKey<Biome> STREAM = key("wood_stream");
    private static final ResourceKey<Biome> ISLANDS = key("islands");
    private static final ResourceKey<Biome> GONE = key("not_in_this_world");
    private static final long FLAT = 1000;
    private static final long HILLY = -5000;

    private static ResourceKey<Biome> key(String name) {
        return ResourceKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath("test", name));
    }

    private static class Layers implements BiomeVariants.Source {
        List<Variant> inside = List.of(new Variant(HILLS, 0.1, true), new Variant(PEAKS, 0.3, true), new Variant(CLEARING, 0.2, false), new Variant(GONE, 0.4, true));

        @Override
        public boolean hooked() {
            return true;
        }

        @Override
        public List<Variant> inside(ResourceKey<Biome> biome) {
            return biome.equals(WOOD) ? inside : biome.equals(Biomes.WARM_OCEAN) ? List.of(new Variant(ISLANDS, 1 / 9.0, true)) : List.of();
        }

        @Override
        public List<Variant> beside(ResourceKey<Biome> biome, ResourceKey<Biome> n, ResourceKey<Biome> e, ResourceKey<Biome> s, ResourceKey<Biome> w) {
            boolean sea = List.of(n, e, s, w).stream().anyMatch(k -> k.equals(Biomes.OCEAN) || k.equals(Biomes.WARM_OCEAN));
            if (sea) return biome.equals(WOOD) ? List.of(new Variant(SHORE, 1, false)) : biome.equals(HILLS) ? List.of(new Variant(HILL_SHORE, 1, false)) : List.of();
            return biome.equals(WOOD) && List.of(n, e, s, w).contains(Biomes.DESERT) ? List.of(new Variant(EDGE, 1, false)) : List.of();
        }

        @Override
        public boolean submerged(ResourceKey<Biome> biome) {
            return biome.identifier().getPath().contains("ocean");
        }

        @Override
        public List<Variant> river(ResourceKey<Biome> biome) {
            return biome.equals(WOOD) ? List.of(new Variant(STREAM, 1, false)) : List.of();
        }
    }

    private static final Set<ResourceKey<Biome>> PARENTS = new LinkedHashSet<>(List.of(WOOD, Biomes.DESERT, Biomes.PLAINS, Biomes.OCEAN, Biomes.WARM_OCEAN,
            Biomes.BEACH, Biomes.RIVER, Biomes.MUSHROOM_FIELDS));

    private static BiomeVariants.Rules rules(Layers layers) {
        return new BiomeVariants.Rules(layers, PARENTS, layers::submerged, k -> !k.equals(GONE), 7);
    }

    /** Land by position: wood west of x = 0, {@code east} from there on; the ground everywhere as {@code erosion} says. */
    private static ResourceKey<Biome> at(BiomeVariants.Rules rules, ResourceKey<Biome> own, Kind kind, ResourceKey<Biome> east, long erosion, int x, int z) {
        BiomeVariants.Land land = (c, lx, lz) -> lx < 0 ? WOOD : east;
        BiomeVariants.Climates climates = new BiomeVariants.Climates() {
            @Override
            public Climate.TargetPoint surface(int cx, int cz) {
                return new Climate.TargetPoint(0, 0, 0, erosion, 0, 0);
            }

            @Override
            public Kind kind(ResourceKey<Biome> biome) {
                return biome.equals(Biomes.BEACH) ? Kind.SHORE : biome.equals(Biomes.RIVER) ? Kind.RIVER : Kind.LAND;
            }
        };
        return rules.at(own, kind, climates.surface(x, z), x, z, land, climates);
    }

    private static Map<ResourceKey<Biome>, Double> shares(BiomeVariants.Rules rules, ResourceKey<Biome> own, Kind kind, ResourceKey<Biome> east, long erosion, int from) {
        Map<ResourceKey<Biome>, Double> shares = new HashMap<>();
        for (int i = 0; i < 200; i++) for (int k = 0; k < 200; k++)
            shares.merge(at(rules, own, kind, east, erosion, from + i * 24, k * 24), 1 / 40000.0, Double::sum);
        return shares;
    }

    @Test
    void everyRaisedVariantSharesTheHillyGroundByItsWeight() {
        var shares = shares(rules(new Layers()), WOOD, Kind.LAND, WOOD, HILLY, -100000);
        assertEquals(Set.of(HILLS, PEAKS), shares.keySet());
        assertEquals(0.25, shares.get(HILLS), 0.02);
        assertEquals(0.75, shares.get(PEAKS), 0.02);
    }

    @Test
    void theOthersTakePatchesAsOftenAsTheLayerMadeThem() {
        var shares = shares(rules(new Layers()), WOOD, Kind.LAND, WOOD, FLAT, -100000);
        assertEquals(Set.of(WOOD, CLEARING), shares.keySet());
        assertEquals(0.2, shares.get(CLEARING), 0.02);
    }

    @Test
    void aVariantOfTheWholeInsideTakesTheHillsOnly() {
        var layers = new Layers();
        layers.inside = List.of(new Variant(CLEARING, 1, false));
        assertEquals(Set.of(CLEARING), shares(rules(layers), WOOD, Kind.LAND, WOOD, HILLY, -100000).keySet());
        assertEquals(Set.of(WOOD), shares(rules(layers), WOOD, Kind.LAND, WOOD, FLAT, -100000).keySet());
    }

    @Test
    void anEdgeAndAShoreAreAsWideAsAPixel() {
        var layers = new Layers();
        layers.inside = List.of();
        var rules = rules(layers);
        assertEquals(EDGE, at(rules, WOOD, Kind.LAND, Biomes.DESERT, FLAT, -4, 0));
        assertEquals(WOOD, at(rules, WOOD, Kind.LAND, Biomes.DESERT, FLAT, -5, 0));
        assertEquals(WOOD, at(rules, WOOD, Kind.LAND, Biomes.PLAINS, FLAT, -1, 0));
        assertEquals(SHORE, at(rules, WOOD, Kind.LAND, Biomes.WARM_OCEAN, FLAT, -1, 0));
        // a beach or a river beside it is no neighbour the layer saw
        assertEquals(WOOD, at(rules, WOOD, Kind.LAND, Biomes.BEACH, FLAT, -1, 0));
        assertEquals(WOOD, at(rules, WOOD, Kind.LAND, Biomes.RIVER, FLAT, -1, 0));
    }

    @Test
    void beachesAndRiversFollowTheLandTheyBelongTo() {
        var rules = rules(new Layers());
        var beach = shares(rules, Biomes.BEACH, Kind.SHORE, WOOD, FLAT, -100000);
        assertTrue(beach.get(SHORE) > 0.7 && beach.containsKey(Biomes.BEACH), beach.toString()); // a clearing's beach is the game's
        assertEquals(STREAM, shares(rules, Biomes.RIVER, Kind.RIVER, WOOD, FLAT, -100000).entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey());
        assertEquals(Set.of(Biomes.BEACH), shares(rules, Biomes.BEACH, Kind.SHORE, Biomes.PLAINS, FLAT, 1000).keySet());
        assertEquals(Set.of(Biomes.RIVER), shares(rules, Biomes.RIVER, Kind.RIVER, Biomes.PLAINS, FLAT, 1000).keySet());
    }

    @Test
    void anIslandOfAnOceanTakesTheOnlyLandOutThere() {
        var rules = rules(new Layers());
        var warm = shares(rules, Biomes.MUSHROOM_FIELDS, Kind.ISLAND, Biomes.WARM_OCEAN, FLAT, 1000);
        assertEquals(Set.of(Biomes.MUSHROOM_FIELDS, ISLANDS), warm.keySet());
        assertEquals(1 / 3.0, warm.get(ISLANDS), 0.1);
        assertEquals(Set.of(Biomes.MUSHROOM_FIELDS), shares(rules, Biomes.MUSHROOM_FIELDS, Kind.ISLAND, Biomes.OCEAN, FLAT, 1000).keySet());
        assertEquals(Biomes.WARM_OCEAN, at(rules, Biomes.WARM_OCEAN, Kind.LAND, Biomes.WARM_OCEAN, FLAT, 1000, 0));
    }

    @Test
    void theWorldListsEveryVariantItCanGet() {
        assertEquals(Set.of(HILLS, PEAKS, CLEARING, EDGE, SHORE, HILL_SHORE, STREAM, ISLANDS), rules(new Layers()).all);
    }
}
