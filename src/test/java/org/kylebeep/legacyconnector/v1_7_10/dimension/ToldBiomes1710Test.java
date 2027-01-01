package org.kylebeep.legacyconnector.v1_7_10.dimension;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Arrays;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.level.biome.Biomes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.Landed1710;

/** A mod's chunk manager that overrides only {@code loadBlockGeneratorData}: what it tells the generators is the land, and the world answers it. */
class ToldBiomes1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theLandHasTheBiomesTheGeneratorsAreTold() throws Exception {
        var source = ColumnBiomes1710Test.source(new Landed1710.Told());
        for (int z = -4; z < 8; z++) {
            assertEquals(Biomes.DESERT, source.getNoiseBiome(0, 0, z, null).unwrapKey().orElseThrow());
            assertEquals(Biomes.JUNGLE, source.getNoiseBiome(2, 0, z, null).unwrapKey().orElseThrow());
            assertEquals(Biomes.DESERT, source.getNoiseBiome(-3, 0, z, null).unwrapKey().orElseThrow());
        }
    }

    @Test
    void theWorldAnswersThemForEveryColumn() throws Exception {
        var manager = new Landed1710.Told();
        var source = ColumnBiomes1710Test.source(manager);
        source.getNoiseBiome(0, 0, 0, null);
        var world = ColumnBiomes1710Test.world(source, manager, ColumnBiomes1710Test.chunk(source));
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) assertSame(x < 5 ? BiomeGenBase.desert : BiomeGenBase.jungle, world.getBiomeGenForCoords(x, z), x + "," + z);
        }
        var unloaded = ColumnBiomes1710Test.world(ColumnBiomes1710Test.source(manager), manager, null);
        assertSame(BiomeGenBase.desert, unloaded.getBiomeGenForCoords(4, 7), "no chunk there");
        assertSame(BiomeGenBase.jungle, unloaded.getBiomeGenForCoords(5, 7));
    }

    /** A column the generator left unset was asked of the manager's getBiomeGenAt, whatever it tells the generators; a set one stays. */
    @Test
    void unsetColumnsAreTheManagersOwnAnswer() throws Exception {
        var manager = new Landed1710.Told();
        var source = ColumnBiomes1710Test.source(manager);
        var completed = LegacyBiomeSource.class.getDeclaredMethod("completed", int.class, int.class, int[].class, boolean.class);
        completed.setAccessible(true);
        int[] ids = new int[256];
        Arrays.fill(ids, BiomeGenBase.taiga.biomeID);
        assertSame(ids, completed.invoke(source, 0, 0, ids, true), "nothing is unset");
        ids[7] = -1;
        int[] expected = ids.clone();
        expected[7] = manager.getBiomeGenAt(7, 0).biomeID;
        assertArrayEquals(expected, (int[]) completed.invoke(source, 0, 0, ids, true));
        assertEquals(-1, ids[7], "the generator's array is its own");
    }
}
