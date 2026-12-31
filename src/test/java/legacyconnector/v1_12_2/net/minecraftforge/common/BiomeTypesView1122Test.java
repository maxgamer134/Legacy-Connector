package legacyconnector.v1_12_2.net.minecraftforge.common;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.world.biome.Biome;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class BiomeTypesView1122Test {
    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    /** {@code getTypes} answers the biome's own {@code typesUn}, also for a biome that has no type yet. */
    @Test
    void theTypesOfABiomeWithoutAnyAreLive() {
        Biome biome = new Biome(new Biome.BiomeProperties("view test"));
        var types = BiomeDictionary.getTypes(biome);
        assertTrue(types.isEmpty());
        assertFalse(BiomeDictionary.hasType(biome)); // it has no name yet, so nothing is guessed
        BiomeDictionary.addTypes(biome, BiomeDictionary.Type.HOT);
        assertTrue(types.contains(BiomeDictionary.Type.HOT));
        assertSame(types, BiomeDictionary.getTypes(biome));
        assertTrue(BiomeDictionary.hasType(biome));
        assertThrows(UnsupportedOperationException.class, () -> types.add(BiomeDictionary.Type.COLD));
    }

    /** Forge guesses the types of a biome nobody typed when it is asked; one asked before it had its name is guessed afterwards. */
    @Test
    void aBiomeAskedBeforeItHasItsNameIsGuessedLater() {
        Biome biome = new Biome(new Biome.BiomeProperties("guess test").setBaseHeight(1.0F).setHeightVariation(1.6F));
        var types = BiomeDictionary.getTypes(biome);
        assertTrue(types.isEmpty());
        biome.setRegistryName("viewtest", "guessed");
        assertTrue(BiomeDictionary.hasType(biome, BiomeDictionary.Type.MOUNTAIN));
        assertTrue(types.contains(BiomeDictionary.Type.MOUNTAIN));
    }
}
