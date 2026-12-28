package org.kylebeep.legacyconnector.fabric.v1_16_5;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.worldgen.BiomePlacement;

/** Fabric API 1.16.5's biome lists as the layer's placement entries and variants. The lists are static, so each test names its own biomes. */
class LegacyOverworldBiomesTest {
    private static ResourceKey<Biome> biome(String name) {
        return ResourceKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath("test", name));
    }

    @Test
    void continentalWeightOneIsOneVanillaListEntry() {
        LegacyOverworldBiomes.addContinentalBiome(biome("orchard"), LegacyOverworldClimate.TEMPERATE, 1.0);
        BiomePlacement.Entry entry = LegacyOverworldBiomes.continental().stream().filter(e -> e.biome().equals(biome("orchard"))).findFirst().orElseThrow();
        assertEquals(Biomes.PLAINS, entry.analog());
        assertEquals(10, entry.weight());
    }

    @Test
    void hillsShoreEdgeAndRiverAreVariants() {
        ResourceKey<Biome> land = biome("grove");
        LegacyOverworldBiomes.addHillsBiome(land, biome("grove_hills"), 1);
        LegacyOverworldBiomes.addHillsBiome(land, biome("grove_peak"), 3);
        LegacyOverworldBiomes.addShoreBiome(land, biome("grove_shore"), 1);
        LegacyOverworldBiomes.addEdgeBiome(land, biome("grove_edge"), 1);
        LegacyOverworldBiomes.setRiverBiome(land, biome("grove_river"));
        var source = new LegacyOverworldBiomes.Source();

        var inside = source.inside(land);
        assertEquals(2, inside.size());
        assertTrue(inside.get(0).raised());
        assertEquals(1.0 / 3.0, inside.get(0).chance() + inside.get(1).chance(), 1e-9);
        assertEquals(3 * inside.get(0).chance(), inside.get(1).chance(), 1e-9);
        assertEquals(biome("grove_shore"), source.beside(land, Biomes.OCEAN, land, land, land).get(0).biome());
        assertEquals(biome("grove_edge"), source.beside(land, Biomes.FOREST, land, land, land).get(0).biome());
        assertTrue(source.beside(land, land, land, land, land).isEmpty());
        assertEquals(biome("grove_river"), source.river(land).get(0).biome());
    }
}
