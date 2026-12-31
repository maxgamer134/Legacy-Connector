package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.concurrent.atomic.AtomicReferenceArray;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.ChunkInTheMaking;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.WorldStateReset;

/** What the generator said is remembered for one level, up to a fixed number of cells, and forgotten when the world is left. */
class GeneratorBiomeCacheTest {
    private static final int TOP = 319 >> 2;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static ResourceKey<Biome> at(ChunkInTheMaking chunks, int x, int y, int z) {
        return GeneratorBiomeCache.biome(chunks.level, x, y, z).unwrapKey().orElseThrow();
    }

    private static Object field(String name) throws ReflectiveOperationException {
        var f = GeneratorBiomeCache.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(null);
    }

    @Test
    void eachLevelHasItsOwnAnswers() throws Exception {
        var one = ChunkInTheMaking.of(Biomes.OCEAN);
        var two = ChunkInTheMaking.of(Biomes.OCEAN);
        one.layers(Biomes.PLAINS, Biomes.DESERT);
        two.layers(Biomes.JUNGLE, Biomes.SWAMP);
        for (int i = 0; i < 2; i++) {
            assertEquals(Biomes.PLAINS, at(one, -5, TOP, 7));
            assertEquals(Biomes.JUNGLE, at(two, -5, TOP, 7));
            assertEquals(Biomes.DESERT, at(one, -5, 0, 7));
            assertEquals(Biomes.SWAMP, at(two, -5, 0, 7));
        }
    }

    @Test
    void leavingTheWorldForgetsThem() throws Exception {
        var chunks = ChunkInTheMaking.of(Biomes.OCEAN);
        var land = chunks.layers(Biomes.PLAINS, Biomes.DESERT);
        at(chunks, 1, TOP, 1);
        at(chunks, 1, TOP, 1);
        assertEquals(1, land.asked.get());
        assertTrue(((Map<?, ?>) field("TABLES")).containsKey(chunks.level));
        WorldStateReset.serverStopped();
        assertEquals(Map.of(), field("TABLES"));
        assertNull(field("last"));
        chunks.layers(Biomes.JUNGLE, Biomes.SWAMP); // another seed
        assertEquals(Biomes.JUNGLE, at(chunks, 1, TOP, 1));
    }

    @Test
    void theNumberOfCellsIsFixed() throws Exception {
        var chunks = ChunkInTheMaking.of(Biomes.OCEAN);
        chunks.layers(Biomes.PLAINS, Biomes.DESERT);
        for (int x = 0; x < 400; x++) for (int z = 0; z < 400; z++) assertEquals(Biomes.PLAINS, at(chunks, x, TOP, z));
        assertEquals(1 << 16, ((AtomicReferenceArray<?>) ((Map<?, ?>) field("TABLES")).get(chunks.level)).length());
    }
}
