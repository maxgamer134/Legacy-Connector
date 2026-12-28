package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.datafixers.util.Pair;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;
import org.junit.jupiter.api.Test;

class LegacyBiomeLayoutTest {
    private static final ResourceKey<Biome> A = key("a");
    private static final ResourceKey<Biome> B = key("b");
    private static final long FLAT = 1000;
    private static final long HILLY = -5000;

    private static ResourceKey<Biome> key(String name) {
        return ResourceKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath("test", name));
    }

    private static Climate.Parameter range(long min, long max) {
        return new Climate.Parameter(min, max);
    }

    /** Plains where it is dry (flat and hilly ground), forest where it is wet. */
    private static LegacyBiomeLayout<ResourceKey<Biome>> layout(BiomePlacement.Entry... entries) {
        Climate.Parameter any = range(-10000, 10000);
        Climate.Parameter inland = range(300, 10000);
        List<Pair<Climate.ParameterPoint, ResourceKey<Biome>>> base = List.of(
                Pair.of(new Climate.ParameterPoint(any, range(-10000, 0), inland, range(500, 10000), any, any, 0), Biomes.PLAINS),
                Pair.of(new Climate.ParameterPoint(any, range(-10000, 0), inland, range(-7800, -2225), any, any, 0), Biomes.PLAINS),
                Pair.of(new Climate.ParameterPoint(any, range(1, 10000), inland, any, any, any, 0), Biomes.FOREST));
        return new LegacyBiomeLayout<>(base, List.of(entries), k -> k, 1.0);
    }

    private static Climate.TargetPoint climate(long humidity, long erosion) {
        return new Climate.TargetPoint(0, humidity, 5000, erosion, 0, 0);
    }

    private static final Climate.TargetPoint PLAINS = climate(-5000, FLAT);

    /** The share of the land each biome has in a plains climate, over a square of 160 000 blocks ("own" = unchanged). */
    private static Map<String, Double> shares(LegacyBiomeLayout<ResourceKey<Biome>> layout, long seed) {
        var areas = new BiomeAreas(seed);
        Map<String, Double> shares = new HashMap<>();
        for (int x = -20000; x < 20000; x += 64) {
            for (int z = -20000; z < 20000; z += 64) {
                ResourceKey<Biome> biome = layout.at(PLAINS).winner(areas.at(x, z));
                shares.merge(biome == null ? "own" : biome.identifier().getPath(), 1 / (625.0 * 625.0), Double::sum);
            }
        }
        return shares;
    }

    @Test
    void landFollowsTheWeights() {
        var one = shares(layout(new BiomePlacement.Entry(A, Biomes.PLAINS, 10)), 42);
        assertEquals(1 / 3.0, one.get("a"), 0.03, "10 against the analog's 20");
        var two = shares(layout(new BiomePlacement.Entry(A, Biomes.PLAINS, 10), new BiomePlacement.Entry(B, Biomes.PLAINS, 20)), 42);
        assertEquals(0.25, two.get("a"), 0.03, "10 of 50 would be less than its TerraBlender region has");
        assertEquals(0.4, two.get("b"), 0.03);
        assertEquals(0.35, two.get("own"), 0.03);
    }

    @Test
    void anotherBiomeOnlyChangesTheAreasItWins() {
        var before = layout(new BiomePlacement.Entry(A, Biomes.PLAINS, 10)).at(PLAINS);
        var after = layout(new BiomePlacement.Entry(A, Biomes.PLAINS, 10), new BiomePlacement.Entry(B, Biomes.PLAINS, 10)).at(PLAINS);
        var areas = new BiomeAreas(5);
        int won = 0;
        for (int x = 0; x < 100000; x += 128) {
            ResourceKey<Biome> now = after.winner(areas.at(x, 0));
            if (now == B) won++;
            else assertEquals(before.winner(areas.at(x, 0)), now);
        }
        assertNotEquals(0, won);
    }

    @Test
    void otherClimatesAreLeftAlone() {
        assertNull(layout(new BiomePlacement.Entry(A, Biomes.PLAINS, 10)).at(climate(5000, FLAT)).analog());
    }

    @Test
    void terrainDecidesAboutFlatBiomes() {
        var layout = layout(new BiomePlacement.Entry(A, Biomes.PLAINS, 1000, true), new BiomePlacement.Entry(B, Biomes.PLAINS, 1000));
        var flat = new java.util.HashSet<ResourceKey<Biome>>();
        var hilly = new java.util.HashSet<ResourceKey<Biome>>();
        var areas = new BiomeAreas(9);
        for (int x = 0; x < 100000; x += 128) {
            flat.add(layout.at(PLAINS).winner(areas.at(x, 0)));
            hilly.add(layout.at(climate(-5000, HILLY)).winner(areas.at(x, 0)));
        }
        assertTrue(flat.contains(A) && flat.contains(B), flat.toString());
        assertTrue(hilly.contains(B) && !hilly.contains(A), hilly.toString());
    }

    /** No thin bands (#357): walking in steps of 4 blocks, the area changes only every few hundred blocks on average. */
    @Test
    void areasAreWide() {
        var areas = new BiomeAreas(7);
        int changes = 0;
        int steps = 0;
        for (int row = 0; row < 50; row++) {
            for (int x = 1; x < 20000; x++, steps++) if (areas.at(x, row * 997) != areas.at(x - 1, row * 997)) changes++;
        }
        int blocks = 4 * steps / changes;
        assertTrue(blocks > 250, "average width " + blocks + " blocks");
    }

    @Test
    void theSeedDecidesTheMap() {
        assertEquals(new BiomeAreas(1).at(300, -700), new BiomeAreas(1).at(300, -700));
        assertNotEquals(new BiomeAreas(1).at(300, -700), new BiomeAreas(2).at(300, -700));
    }
}
