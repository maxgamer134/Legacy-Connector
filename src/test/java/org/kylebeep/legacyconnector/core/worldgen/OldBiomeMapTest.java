package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.LegacyConfig;
import org.kylebeep.legacyconnector.core.worldgen.OldBiomeMap.Drawn;
import org.kylebeep.legacyconnector.core.worldgen.OldBiomeMap.Kind;
import org.kylebeep.legacyconnector.core.worldgen.OldBiomeMap.Relief;

/** Where a mod's biome of the old biome map may stand in the modern overworld. */
class OldBiomeMapTest {
    private static final ResourceKey<Biome> HILLS = key("hills"), CITY = key("city"), MARSH = key("marsh"), PEAKS = key("peaks"), STREAM = key("stream");
    /** By id: a place's id is its x. */
    private static final OldBiomeMap.Source SOURCE = new OldBiomeMap.Source() {
        @Override
        public String version() {
            return "test";
        }

        @Override
        public int cell() {
            return 256;
        }

        @Override
        public List<Drawn> biomes() {
            return List.of(new Drawn(1, HILLS, Relief.ROLLING, STREAM), new Drawn(2, CITY, Relief.FLAT, null, STREAM), new Drawn(3, PEAKS, Relief.HIGH, null),
                    new Drawn(5, MARSH, Relief.LOW, null));
        }

        @Override
        public List<OldBiomeMap.ClimateList> lists() {
            return List.of(new OldBiomeMap.ClimateList(OldBiomeMap.WARM, 60, 10, java.util.Map.of(5, 6, 1, 10)));
        }

        @Override
        public OldBiomeMap.Layers open(long seed, OldBiomeMap.Cells cells) {
            return (x, z, w, d) -> {
                int[] out = new int[w * d + 5]; // pooled arrays are longer than asked for
                for (int i = 0; i < w * d; i++) out[i] = x + i % w;
                return out;
            };
        }
    };

    private static ResourceKey<Biome> key(String name) {
        return ResourceKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath("test", name));
    }

    private static Climate.TargetPoint climate(float temperature, float continentalness, float erosion) {
        return Climate.target(temperature, 0, continentalness, erosion, 0, 0);
    }

    private static final Climate.TargetPoint FLAT = climate(0, 0.2F, 0.3F), SLOPING = climate(0, 0.2F, -0.5F);

    private static ResourceKey<Biome> choose(Kind kind, Climate.TargetPoint climate, int x) {
        return OldBiomeMap.choose(List.of(new OldBiomeMap.Laid(SOURCE, 1, (cx, cz) -> OldBiomeMap.WARM)), kind, climate, x, 5, false);
    }

    @Test
    void aHighBiomeWithItsOwnGroundTakesTheSummit() {
        var cliffs = new Drawn(3, PEAKS, Relief.HIGH, null, null, 1, 0.5F);
        var plain = new Drawn(1, HILLS, Relief.ROLLING, null, null, 0.1F, 0.2F);
        assertFalse(OldBiomeMap.stands(cliffs, Kind.PEAK, SLOPING, false), "the game's land stays, a summit does too");
        assertTrue(OldBiomeMap.stands(cliffs, Kind.PEAK, SLOPING, true));
        assertFalse(OldBiomeMap.stands(plain, Kind.PEAK, SLOPING, true));
        assertFalse(OldBiomeMap.stands(plain, Kind.SLOPE, SLOPING, true));
        assertTrue(OldBiomeMap.stands(new Drawn(2, CITY, Relief.FLAT, null, null, 0.1F, 0.05F), Kind.LAND, SLOPING, true), "it makes its own flat land");
        assertFalse(OldBiomeMap.stands(new Drawn(2, CITY, Relief.FLAT, null), Kind.LAND, SLOPING, true), "no numbers, no ground");
    }

    /** Two worlds of one server: one with the old biomes' ground, one whose land is a data pack's own. Each goes by its own rule, whichever was made last. */
    @Test
    void eachWorldHasItsOwnRule() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.entities();
        var sampler = new Climate.Sampler(zero(), zero(), zero(), zero(), zero(), zero(), List.of());
        var cliffs = new OldBiomeMap.Source() {
            @Override
            public String version() {
                return "cliffs";
            }

            @Override
            public int cell() {
                return 256;
            }

            @Override
            public List<Drawn> biomes() {
                return List.of(new Drawn(3, PEAKS, Relief.HIGH, null, null, 1, 0.5F));
            }

            @Override
            public OldBiomeMap.Layers open(long seed, OldBiomeMap.Cells cells) {
                return (x, z, w, d) -> {
                    int[] out = new int[w * d];
                    java.util.Arrays.fill(out, 3);
                    return out;
                };
            }
        };
        var with = new OldBiomeMap.Overlay(List.of(cliffs), 1, 1, sampler, OldBiomeShares.NONE, true);
        var without = new OldBiomeMap.Overlay(List.of(cliffs), 1, 1, sampler, OldBiomeShares.NONE, false);
        assertEquals(PEAKS, with.at(Kind.PEAK, true, 5, 5, () -> SLOPING));
        assertNull(without.at(Kind.PEAK, true, 5, 5, () -> SLOPING));
        assertEquals(PEAKS, without.at(Kind.SLOPE, true, 5, 5, () -> SLOPING));
    }

    @Test
    void theMapsBiomeStandsOnLand() {
        assertEquals(HILLS, choose(Kind.LAND, FLAT, 1));
        assertEquals(HILLS, choose(Kind.LAND, SLOPING, 1));
        assertNull(choose(Kind.LAND, FLAT, 4), "one of the game's own: the modern biome stays");
        assertNull(choose(Kind.STAYS, FLAT, 1), "water, shores, peaks and caves");
    }

    @Test
    void aShoreStaysUnlessTheModHasOneOfItsOwn() {
        assertEquals(STREAM, choose(Kind.SHORE, SLOPING, 2));
        assertNull(choose(Kind.SHORE, FLAT, 1));
    }

    @Test
    void onlyABiomeWithAnotherShoreHasOneBesideTheSea() {
        var drawn = List.of(new Drawn(1, HILLS, Relief.ROLLING, null, null), new Drawn(2, CITY, Relief.FLAT, null, CITY), new Drawn(3, PEAKS, Relief.HIGH, null, STREAM));
        var source = new OldBiomeMap.Source() {
            @Override
            public String version() {
                return "shores";
            }

            @Override
            public int cell() {
                return 256;
            }

            @Override
            public List<Drawn> biomes() {
                return drawn;
            }

            @Override
            public OldBiomeMap.Layers open(long seed, OldBiomeMap.Cells cells) {
                throw new AssertionError();
            }
        };
        assertEquals(java.util.Map.of(PEAKS, STREAM), OldBiomeMap.shores(List.of(source), k -> true));
        assertEquals(java.util.Map.of(), OldBiomeMap.shores(List.of(source), k -> false), "a shore the world does not have");
    }

    @Test
    void aRiverStaysUnlessTheModHasOneOfItsOwn() {
        assertEquals(STREAM, choose(Kind.RIVER, FLAT, 1));
        assertNull(choose(Kind.RIVER, FLAT, 2));
    }

    @Test
    void theGroundFitsTheBiome() {
        assertEquals(CITY, choose(Kind.LAND, FLAT, 2));
        assertNull(choose(Kind.LAND, SLOPING, 2), "a flat biome is not cut into a hill (#339)");
        assertNull(choose(Kind.LAND, climate(0, 0, 0.3F), 2), "a city needs dry land");
        assertNull(choose(Kind.LAND, climate(0, 0.2F, -0.1F), 2), "not flat enough for a city");
        for (var land : List.of(FLAT, SLOPING, climate(0, 0, 0.3F), climate(0, -0.15F, 0.3F), climate(0, 0.5F, -0.1F))) {
            assertEquals(MARSH, choose(Kind.LAND, land, 5), "the old layers put a swamp anywhere");
        }
        assertNull(choose(Kind.SLOPE, SLOPING, 5));
        assertEquals(PEAKS, choose(Kind.SLOPE, SLOPING, 3));
        assertNull(choose(Kind.SLOPE, SLOPING, 1));
    }

    private static OldBiomeShares shares(OldBiomeShares.Ground... ground) {
        return OldBiomeShares.of(List.of(SOURCE), List.of(ground), false);
    }

    private static OldBiomeShares.Ground ground(Kind kind, Climate.TargetPoint climate) {
        return new OldBiomeShares.Ground(kind, climate, true);
    }

    @Test
    void aBiomeThatHasItsShareTakesNoMore() {
        assertEquals(0, shares(ground(Kind.LAND, FLAT)).most());
    }

    /** Half the land is slope: the hills stand on half of their share and are taken from further maps, the peaks have all of theirs. */
    @Test
    void whatTheGroundTakesIsMadeUpFor() {
        var shares = shares(ground(Kind.LAND, FLAT), ground(Kind.SLOPE, SLOPING));
        assertEquals(0, shares.maps(PEAKS));
        assertEquals(0, shares.maps(HILLS), "warm land is a third of the old world and all of this one: half of it is enough");
        var mixed = shares(ground(Kind.LAND, FLAT), ground(Kind.SLOPE, SLOPING), ground(Kind.SLOPE, SLOPING), ground(Kind.LAND, climate(-0.4F, 0.2F, 0.3F)), ground(Kind.SLOPE, climate(-0.4F, 0.2F, -0.5F)),
                ground(Kind.SLOPE, climate(-0.4F, 0.2F, -0.5F)), ground(Kind.SLOPE, climate(0.9F, 0.2F, -0.5F)), ground(Kind.SLOPE, climate(0.9F, 0.2F, -0.5F)));
        // 3 of 8 warm, 2 of 8 of the land to stand on
        assertEquals((OldBiomeShares.OLD[OldBiomeMap.WARM] / 0.375 - 0.25) / (0.25 * (1 - 0.375 * 16 / 76)), mixed.maps(HILLS), 1e-6);
    }

    /** Only the game's own land is given away beyond the first map, and a place of the first map stays what it is. */
    @Test
    void furtherMapsTakeTheGamesLand() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.entities();
        var sampler = new Climate.Sampler(zero(), zero(), zero(), zero(), zero(), zero(), List.of());
        var few = shares(ground(Kind.LAND, FLAT), ground(Kind.SLOPE, SLOPING), ground(Kind.SLOPE, SLOPING), ground(Kind.LAND, climate(-0.4F, 0.2F, 0.3F)), ground(Kind.SLOPE, climate(-0.4F, 0.2F, -0.5F)),
                ground(Kind.SLOPE, climate(-0.4F, 0.2F, -0.5F)), ground(Kind.SLOPE, climate(0.9F, 0.2F, -0.5F)), ground(Kind.SLOPE, climate(0.9F, 0.2F, -0.5F)));
        var second = new OldBiomeMap.Source() {
            @Override
            public String version() {
                return "second";
            }

            @Override
            public int cell() {
                return 256;
            }

            @Override
            public List<Drawn> biomes() {
                return SOURCE.biomes();
            }

            @Override
            public OldBiomeMap.Layers open(long seed, OldBiomeMap.Cells cells) {
                return (x, z, w, d) -> {
                    int[] out = new int[w * d];
                    java.util.Arrays.fill(out, seed == 1 ? 9 : 1); // the first map has the game's own everywhere
                    return out;
                };
            }
        };
        var maps = new OldBiomeMap.Overlay(List.of(second), 1, 1, sampler, few, false);
        int hills = 0, places = 0;
        for (int x = 0; x < 200000; x += 2048) for (int z = 0; z < 200000; z += 2048) {
            var got = maps.at(Kind.LAND, true, x, z, () -> FLAT);
            if (got == HILLS) hills++;
            places++;
            assertNull(maps.at(Kind.LAND, false, x, z, () -> FLAT), "another mod's land stays");
        }
        assertEquals(1, hills / (double) places, 0.001, "needs more than one further map");
        assertNull(new OldBiomeMap.Overlay(List.of(second), 1, 1, sampler, OldBiomeShares.NONE, false).at(Kind.LAND, true, 5, 5, () -> FLAT));
    }

    private static net.minecraft.world.level.levelgen.DensityFunction zero() {
        return net.minecraft.world.level.levelgen.DensityFunctions.zero();
    }

    @Test
    void aMapKeepsNoMoreTilesThanItMay() {
        var map = new OldBiomeMap.Laid(SOURCE, 1, (x, z) -> OldBiomeMap.WARM, 4);
        var before = map.at(3, 5);
        for (int i = 0; i < 40; i++) {
            map.at(i * OldBiomeMap.Laid.TILE, 0);
            assertTrue(map.tiles() <= 4);
        }
        assertEquals(before, map.at(3, 5));
    }

    @Test
    void theClimateMayDifferByOneStep() {
        assertEquals(HILLS, choose(Kind.LAND, climate(-0.3F, 0.2F, 0.3F), 1));
        assertEquals(HILLS, choose(Kind.LAND, climate(0.8F, 0.2F, 0.3F), 1));
        assertNull(choose(Kind.LAND, climate(-0.8F, 0.2F, 0.3F), 1), "warm land's biome in the snow");
    }

    @Test
    void theLandHasTheOldClimates() {
        assertEquals(OldBiomeMap.ICY, OldBiomeMap.climate(-4801));
        assertEquals(OldBiomeMap.COOL, OldBiomeMap.climate(-4800));
        assertEquals(OldBiomeMap.COOL, OldBiomeMap.climate(-501), "forest and plains were on the cool list");
        assertEquals(OldBiomeMap.WARM, OldBiomeMap.climate(-500));
        assertEquals(OldBiomeMap.WARM, OldBiomeMap.climate(3099));
        assertEquals(OldBiomeMap.HOT, OldBiomeMap.climate(3100));
    }

    @Test
    void onlyWhatTheMapDoesNotPlaceIsPlacedByClimate() {
        var land = new BiomePlacement.Entry(HILLS, Biomes.FOREST, 10);
        var ocean = new BiomePlacement.Entry(HILLS, Biomes.OCEAN, 1);
        var other = new BiomePlacement.Entry(key("other"), Biomes.FOREST, 10);
        OldBiomeMap.add(SOURCE);
        try {
            assertEquals(List.of(ocean, other), OldBiomeMap.uncovered(List.of(land, ocean, other)));
        } finally {
            OldBiomeMap.remove(SOURCE);
        }
    }

    @Test
    void aFailingMapLeavesTheModernBiomes() {
        var broken = new OldBiomeMap.Source() {
            @Override
            public String version() {
                return "broken";
            }

            @Override
            public int cell() {
                return 256;
            }

            @Override
            public List<Drawn> biomes() {
                return SOURCE.biomes();
            }

            @Override
            public OldBiomeMap.Layers open(long seed, OldBiomeMap.Cells cells) {
                return (x, z, w, d) -> {
                    throw new IllegalStateException("a mod's layer");
                };
            }
        };
        var map = new OldBiomeMap.Laid(broken, 1, (x, z) -> OldBiomeMap.WARM);
        assertNull(map.at(1, 5));
        assertNull(map.at(900, 5));
    }

    /** A world from before the old biomes' ground goes on with the biome map it has: summits stay, a swamp lies on low land, the game's swamps are plain land. */
    @Test
    void aWorldFromBeforeKeepsItsMap() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.entities();
        var sampler = new Climate.Sampler(zero(), zero(), zero(), zero(), zero(), zero(), List.of());
        var before = OldBiomeMap.Overlay.before(List.of(SOURCE), 1, 1, sampler);
        var now = new OldBiomeMap.Overlay(List.of(SOURCE), 1, 1, sampler, OldBiomeShares.NONE, true);
        assertEquals(MARSH, before.at(Kind.LAND, true, 5, 5, () -> FLAT));
        assertEquals(MARSH, before.at(Kind.SWAMP, true, 5, 5, () -> FLAT));
        assertNull(before.at(Kind.LAND, true, 5, 5, () -> SLOPING));
        assertEquals(MARSH, now.at(Kind.LAND, true, 5, 5, () -> SLOPING));
        assertNull(before.at(Kind.LAND, true, 5, 5, () -> climate(0, -0.15F, 0.3F)), "the coast");
        assertEquals(MARSH, before.at(Kind.LAND, true, 5, 5, () -> climate(0, 0, -0.1F)), "low land that rises a little");
        assertNull(before.at(Kind.LAND, true, 5, 5, () -> climate(0, 0.4F, -0.1F)), "hills far inland");
        assertNull(before.at(Kind.PEAK, true, 3, 5, () -> SLOPING));
        assertEquals(PEAKS, before.at(Kind.SLOPE, true, 3, 5, () -> SLOPING));
        assertNull(before.at(Kind.SLOPE, true, 1, 5, () -> SLOPING));
        assertNull(before.at(Kind.LAND, true, 2, 5, () -> SLOPING));
        assertEquals(STREAM, before.at(Kind.RIVER, true, 1, 5, () -> FLAT));
        assertEquals(STREAM, before.at(Kind.SHORE, true, 2, 5, () -> FLAT));
        for (int x = 0; x < 9; x++) assertNull(before.at(Kind.SWAMP, true, 7, x, () -> FLAT), "no further maps and no swamps by weight");
    }

    /** Where the old map names only the game's own biomes, every place keeps its biome, in a new world and in one from before. */
    @Test
    void aWorldWithNoOldBiomeStaysTheGames() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.entities();
        var sampler = new Climate.Sampler(zero(), zero(), zero(), zero(), zero(), zero(), List.of());
        var none = new OldBiomeMap.Source() {
            @Override
            public String version() {
                return "test";
            }

            @Override
            public int cell() {
                return 256;
            }

            @Override
            public List<Drawn> biomes() {
                return List.of();
            }

            @Override
            public OldBiomeMap.Layers open(long seed, OldBiomeMap.Cells cells) {
                return SOURCE.open(seed, cells);
            }
        };
        for (var setting : LegacyConfig.OldBiomeGround.values()) for (boolean begun : new boolean[] {true, false}) {
            var maps = OldBiomeMap.oldLand(setting, begun) ? new OldBiomeMap.Overlay(List.of(none), 1, 1, sampler, OldBiomeShares.NONE, true)
                    : OldBiomeMap.Overlay.before(List.of(none), 1, 1, sampler);
            for (Kind kind : Kind.values()) for (int x = 0; x < 9; x++) assertNull(maps.at(kind, true, x, 5, () -> FLAT), setting + " " + kind);
        }
    }

    @Test
    void theSettingSaysInWhichWorlds() {
        for (var setting : LegacyConfig.OldBiomeGround.values()) {
            assertEquals(setting != LegacyConfig.OldBiomeGround.OFF, OldBiomeMap.oldLand(setting, true), setting + ", created with it");
            assertEquals(setting == LegacyConfig.OldBiomeGround.ALL, OldBiomeMap.oldLand(setting, false), setting + ", from before");
        }
    }
}
