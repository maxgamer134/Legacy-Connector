package legacyconnector.v1_7_10.net.minecraft.world.gen.layer;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.ServersideAttributeMap;
import legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraftforge.common.BiomeManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** What the layers of 1.7.10's terrain ask of a biome's number, as Forge's patched game answered. */
class BiomesCompared1710Test {
    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @Test
    void aNumberOutsideTheListIsTheOcean() {
        assertTrue(GenLayer.compareBiomesById(1000, -1));
        assertTrue(GenLayer.compareBiomesById(-1, BiomeGenBase.ocean.biomeID));
        assertFalse(GenLayer.compareBiomesById(-1, BiomeGenBase.desert.biomeID));
        assertTrue(GenLayer.isBiomeOceanic(-1));
    }

    @Test
    void aBiomeAModCallsAnOceanIsOne() {
        assertTrue(GenLayer.isBiomeOceanic(BiomeGenBase.deepOcean.biomeID));
        assertFalse(GenLayer.isBiomeOceanic(BiomeGenBase.desert.biomeID));
        BiomeManager.oceanBiomes.add(BiomeGenBase.desert);
        try {
            assertTrue(GenLayer.isBiomeOceanic(BiomeGenBase.desert.biomeID));
        } finally {
            BiomeManager.oceanBiomes.remove(BiomeGenBase.desert);
        }
    }

    @Test
    void anAttributeIsFoundInAnyCaseOfLetters() {
        var map = new ServersideAttributeMap();
        map.registerAttribute(SharedMonsterAttributes.maxHealth);
        assertNotNull(map.getAttributeInstanceByName("generic.maxHealth"));
        assertNotNull(map.getAttributeInstanceByName("GENERIC.MAXHEALTH"));
        assertNull(map.getAttributeInstanceByName("generic.other"));
    }
}
