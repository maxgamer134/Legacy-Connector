package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenForest;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenTaiga;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.worldgen.LegacyBiomeFeature;
import testmod1710.Biomes1710;

/** A mod's own biome in the place of a vanilla one: the vanilla biome generates, and what the mod's biome adds comes on top. */
class ReplacedBiomes1710Test {
    private static final String MODIFIERS = "data/legacyconnector/neoforge/biome_modifier/vanilla_biome/";
    private static final Identifier FOREST = Identifier.withDefaultNamespace("forest");
    private BiomeGenBase[] before;

    @BeforeAll
    static void boot() {
        GameForTests.entities();
    }

    @BeforeEach
    void keep() {
        before = BiomeGenBase.getBiomeGenArray().clone();
    }

    @AfterEach
    void restore() {
        System.arraycopy(before, 0, BiomeGenBase.getBiomeGenArray(), 0, before.length);
    }

    /** The biome as one of a mod's, which outside a mod's loading has no owner. */
    private static <T extends BiomeGenBase> T ofMod(T biome) throws ReflectiveOperationException {
        var owner = BiomeGenBase.class.getDeclaredField("mcc$owner");
        owner.setAccessible(true);
        owner.set(biome, "testmod");
        return biome;
    }

    private static Map<String, String> files() {
        Map<String, Supplier<byte[]>> out = new HashMap<>();
        LegacyBiomes.contributeReplaced(out);
        Map<String, String> text = new HashMap<>();
        out.forEach((k, v) -> text.put(k, new String(v.get(), StandardCharsets.UTF_8)));
        return text;
    }

    @Test
    void theVanillaBiomeGetsTheModsDecorator() throws ReflectiveOperationException {
        assertFalse(LegacyBiomes.findReplaced().containsKey(FOREST));
        var mine = ofMod(new Biomes1710.AroundForest(4, BiomeGenBase.getBiome(4)));
        assertEquals(mine, LegacyBiomes.findReplaced().get(FOREST));
        var files = files();
        assertTrue(files.get(MODIFIERS + "forest.json").contains("legacyconnector:legacy_vanilla_biome"));
        assertFalse(files.containsKey(MODIFIERS + "forest_without_trees.json"), "the game's own part stays");
    }

    @Test
    void aBiomeThatIsAllTheModsBringsItsOwnTrees() throws ReflectiveOperationException {
        ofMod(new Biomes1710.Plain(4));
        String gone = files().get(MODIFIERS + "forest_without_trees.json");
        assertTrue(gone.contains("minecraft:trees_"), gone);
        assertFalse(gone.contains("mushroom"), gone);
    }

    @Test
    void grassAndFernsAreTheModsAndSeagrassIsNot() {
        for (String own : new String[] {"patch_grass_plain", "patch_tall_grass_2", "patch_large_fern", "vines"}) assertTrue(LegacyBiomes.isGrass("minecraft:" + own), own);
        for (String games : new String[] {"seagrass_normal", "seagrass_river", "kelp_cold"}) assertFalse(LegacyBiomes.isGrass("minecraft:" + games), games);
    }

    @Test
    void theGamesPartIsLeftToTheModernBiomeAndTheModsIsMade() throws ReflectiveOperationException {
        var game = BiomeGenBase.getBiome(4);
        int trees = game.theBiomeDecorator.treesPerChunk;
        game.theBiomeDecorator.treesPerChunk = 5; // without a world a tree could not be placed
        try {
            var mine = ofMod(new Biomes1710.AroundForest(4, game));
            LegacyBiomeFeature.decoratingVanilla(() -> {
                mine.decorate(null, new Random(1), 0, 0);
                return null;
            });
            // 1.7.10 made the ores twice there: in the game's pass and in the mod's
            assertEquals(20, Collections.frequency(mine.own.veins, "coal"));
        } finally {
            game.theBiomeDecorator.treesPerChunk = trees;
        }
    }

    private static Set<String> trees(BiomeGenBase biome) {
        Set<String> out = new TreeSet<>();
        for (int seed = 0; seed < 500; seed++) out.add(biome.func_150567_a(new Random(seed)).getClass().getSimpleName());
        return out;
    }

    @Test
    void everyVanillaBiomeGrowsItsOwnTrees() {
        assertEquals(Set.of("WorldGenTaiga1", "WorldGenTaiga2"), trees(BiomeGenBase.getBiome(5)));
        assertEquals(Set.of("WorldGenForest", "WorldGenTrees"), trees(BiomeGenBase.getBiome(4)));
        assertEquals(Set.of("WorldGenForest"), trees(BiomeGenBase.getBiome(27)));
        assertEquals(Set.of("WorldGenCanopyTree", "WorldGenForest", "WorldGenTrees"), trees(BiomeGenBase.getBiome(29)));
        assertEquals(Set.of("WorldGenSwamp"), trees(BiomeGenBase.getBiome(6)));
        assertEquals(Set.of("WorldGenSavannaTree", "WorldGenTrees"), trees(BiomeGenBase.getBiome(35)));
        assertEquals(Set.of("WorldGenBigTree", "WorldGenTrees"), trees(BiomeGenBase.getBiome(1)));
        // and so does a mod's biome on the game's class
        assertEquals(Set.of("WorldGenForest"), trees(new BiomeGenForest(60, 2)));
        assertEquals(Set.of("WorldGenMegaPineTree", "WorldGenTaiga1", "WorldGenTaiga2"), trees(new BiomeGenTaiga(61, 1)));
    }
}
