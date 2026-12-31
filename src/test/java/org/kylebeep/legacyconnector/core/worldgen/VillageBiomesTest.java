package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyBiomes;

/** Villages start in the biomes of the old list of village biomes, not in every biome that looks like one with villages. */
class VillageBiomesTest {
    private static final List<String> OLD = List.of("minecraft:plains", "minecraft:desert", "minecraft:savanna");
    private static final String TAG = "data/minecraft/tags/worldgen/biome/has_structure/village_";

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static Map<String, String> read(Map<String, Supplier<byte[]>> out) {
        Map<String, String> text = new TreeMap<>();
        out.forEach((k, v) -> text.put(k, new String(v.get(), StandardCharsets.UTF_8)));
        return text;
    }

    @Test
    void aBiomeHasVillagesWhenItsModListsIt() {
        Map<String, Supplier<byte[]>> out = new HashMap<>();
        var templates = Map.of("a:fields", "minecraft:plains", "a:moor", "minecraft:swamp", "a:dunes", "minecraft:desert", "a:tundra", "minecraft:snowy_plains");
        VillageBiomes.contribute(out, templates, List.of("minecraft:plains", "minecraft:desert", "minecraft:savanna", "a:moor", "a:tundra", "b:elsewhere"), OLD);
        assertEquals(Map.of(TAG + "plains.json", "{\"replace\":false,\"values\":[{\"id\":\"a:moor\",\"required\":false}]}", TAG + "snowy.json", "{\"replace\":false,\"values\":[{\"id\":\"a:tundra\",\"required\":false}]}"), read(out));
    }

    @Test
    void theGamesOwnBiomesFollowWhatModsAddAndRemove() {
        Map<String, Supplier<byte[]>> out = new HashMap<>();
        VillageBiomes.contribute(out, Map.of(), List.of("minecraft:plains", "minecraft:savanna", "minecraft:forest", "minecraft:snowy_taiga", "minecraft:taiga"), OLD);
        assertEquals(Map.of(TAG + "plains.json", "{\"replace\":false,\"values\":[\"minecraft:forest\"]}", TAG + "snowy.json",
                "{\"replace\":false,\"values\":[\"minecraft:snowy_taiga\"]}", TAG + "desert.json", "{\"replace\":false,\"values\":[],\"remove\":[\"minecraft:desert\"]}"), read(out));
        out.clear();
        VillageBiomes.contribute(out, Map.of(), OLD, OLD);
        assertTrue(out.isEmpty(), "nothing without a mod's change");
    }

    /** The old generators of the Nether and the End built no villages, whatever was on the list. */
    @Test
    void noVillagesInTheNetherOrTheEnd() {
        Map<String, Supplier<byte[]>> out = new HashMap<>();
        VillageBiomes.contribute(out, Map.of(), List.of("minecraft:plains", "minecraft:desert", "minecraft:savanna", "minecraft:nether_wastes", "minecraft:the_end",
                "minecraft:the_void"), OLD);
        assertEquals(Map.of(), read(out));
    }

    /** The lists the mods changed are the ones read when the pack is built. */
    @Test
    void theListsOfBothVersionsAreRead() {
        String plains = TAG + "plains.json", forest = "{\"replace\":false,\"values\":[\"minecraft:forest\"]}";
        Map<String, Supplier<byte[]>> out = new HashMap<>();
        var old = legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.forest;
        legacyconnector.v1_7_10.net.minecraftforge.common.BiomeManager.addVillageBiome(old, true);
        try {
            LegacyBiomes.contribute(out);
            assertEquals(forest, read(out).get(plains));
        } finally {
            legacyconnector.v1_7_10.net.minecraftforge.common.BiomeManager.removeVillageBiome(old);
        }
        out.clear();
        LegacyBiomes.contribute(out);
        assertFalse(out.containsKey(plains));
        var biome = legacyconnector.v1_12_2.net.minecraft.init.Biomes.FOREST;
        legacyconnector.v1_12_2.net.minecraftforge.common.BiomeManager.addVillageBiome(biome, true);
        try {
            org.kylebeep.legacyconnector.v1_12_2.bridge.LegacyBiomes1122.contribute(out);
            assertEquals(forest, read(out).get(plains));
        } finally {
            legacyconnector.v1_12_2.net.minecraftforge.common.BiomeManager.removeVillageBiome(biome);
        }
    }

    @Test
    void likenessAloneGivesNoVillages() {
        Map<String, Supplier<byte[]>> out = new HashMap<>();
        LegacyBiomes.contributeTags(out, Map.of("a:fields", "minecraft:plains"));
        assertTrue(out.containsKey("data/minecraft/tags/worldgen/biome/has_structure/mineshaft.json"), "the other tags of the plains stay");
        assertFalse(out.keySet().stream().anyMatch(k -> k.contains("village_")), "no village tag");
    }

    @Test
    void forgesListOf1122HasTheGamesFourAndWhatAModAdds() {
        var biome = legacyconnector.v1_12_2.net.minecraft.init.Biomes.SWAMPLAND;
        try {
            legacyconnector.v1_12_2.net.minecraftforge.common.BiomeManager.addVillageBiome(biome, false); // the flag did nothing in Forge
            var now = legacyconnector.v1_12_2.net.minecraft.world.gen.structure.MapGenVillage.VILLAGE_SPAWN_BIOMES;
            assertEquals(5, now.size());
            assertTrue(now.contains(biome) && now.contains(legacyconnector.v1_12_2.net.minecraft.init.Biomes.TAIGA));
        } finally {
            legacyconnector.v1_12_2.net.minecraftforge.common.BiomeManager.removeVillageBiome(biome);
        }
        assertEquals(4, legacyconnector.v1_12_2.net.minecraft.world.gen.structure.MapGenVillage.VILLAGE_SPAWN_BIOMES.size());
    }
}
