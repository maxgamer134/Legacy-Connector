package org.kylebeep.legacyconnector.v1_7_10.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.HolderSet;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;
import org.kylebeep.legacyconnector.core.worldgen.OwnLandForTests;

/** The population of land that a mod makes calls the world generators of old mods of other versions, in the overworld, the Nether and the End. */
class OtherGenerators1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.entities();
        OwnLandForTests.register();
    }

    private static List<String> runs(java.nio.file.Path saves, int dimension, boolean worldGenerators) throws Exception {
        try (var access = LevelStorageSource.createDefault(saves).createAccess("a" + dimension)) {
            var level = BlocksLevel.of(Map.of()).withWorldData().withServer();
            Allocated.set(level.getServer(), net.minecraft.server.MinecraftServer.class, "storageSource", access);
            Allocated.set(level, net.minecraft.world.level.Level.class, "dimension", net.minecraft.world.level.Level.NETHER);
            legacyconnector.v1_7_10.cpw.mods.fml.common.IWorldGenerator older = (random, x, z, world, land, provider) -> { };
            legacyconnector.v1_12_2.net.minecraftforge.fml.common.IWorldGenerator newer = (random, x, z, world, land, provider) -> { };
            Map<String, Object> generators = new LinkedHashMap<>();
            generators.put("of_1.7.10", older);
            generators.put("of_1.12.2", newer);
            generators.put("of_neither", new Object());
            List<String> runs = new ArrayList<>();
            OwnLandForTests.listing(level, generators, runs::add);
            var land = new LegacyChunkGenerator(dimension, new LegacyBiomeSource(dimension, HolderSet.direct(List.of(OwnLandForTests.biome()))));
            Allocated.set(land, LegacyChunkGenerator.class, "failed", true); // no mod is there: only the generators around its population are asked
            land.populate(level, GenRegionForTests.empty().getChunk(3, -2), worldGenerators);
            return runs;
        }
    }

    @Test
    void theOthersComeOncePerChunk(@TempDir java.nio.file.Path saves) throws Exception {
        for (int dimension : new int[] {-1, 0, 1}) {
            assertEquals(List.of("of_1.12.2 3,-2", "of_neither 3,-2"), runs(saves, dimension, true), "dimension " + dimension);
        }
        assertEquals(List.of(), runs(saves, 7, true), "a further dimension of the mod's");
    }

    /** The game's own features step makes a 1.7.10 mod's End and has run all generators, of every version, before the mod's population. */
    @Test
    void theEndOfAModHasThemFromTheGamesOwnStep(@TempDir java.nio.file.Path saves) throws Exception {
        assertEquals(List.of(), runs(saves, 1, false));
    }
}
