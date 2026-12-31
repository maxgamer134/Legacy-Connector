package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.Lifecycle;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.world.gen.IChunkGenerator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.worldgen.OwnLand;
import org.kylebeep.legacyconnector.core.worldgen.OwnLandForTests;
import org.kylebeep.legacyconnector.v1_12_2.dimension.LegacyBiomeSource1122;
import org.kylebeep.legacyconnector.v1_12_2.dimension.LegacyChunkGenerator1122;

/** A mod's Nether stands beside the game's in a world that had one: the game's land keeps its mobs, the mod's gets the structures of the modern game but the fortress. */
class ReplacedNetherLand1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.entities();
        OwnLandForTests.register();
    }

    private static LegacyChunkGenerator1122 generator(int dimension, Holder<Biome> biome) {
        return new LegacyChunkGenerator1122(dimension, new LegacyBiomeSource1122(dimension, HolderSet.direct(List.of(biome))));
    }

    /** A mod's generator that names no mob at all. */
    private static LegacyChunkGenerator1122 empty() throws ReflectiveOperationException {
        var generator = generator(-1, OwnLandForTests.biome());
        Allocated.set(generator, LegacyChunkGenerator1122.class, "legacy", Proxy.newProxyInstance(IChunkGenerator.class.getClassLoader(), new Class<?>[] {IChunkGenerator.class},
                (self, method, args) -> method.getName().equals("hashCode") ? (Object) 1 : null));
        return generator;
    }

    @Test
    void theGamesLandKeepsItsMobs() throws Exception {
        var level = OwnLandForTests.nether(empty());
        var asked = OwnLandForTests.blazes(level);
        ProviderSpawns1122.ofTheGenerator(asked);
        assertEquals(1, asked.getSpawnerDataList().size(), "the blazes of an old fortress");
        assertSame(EntityType.BLAZE, asked.getSpawnerDataList().get(0).type);
    }

    @Test
    void theModsLandHasTheModsMobs() throws Exception {
        var level = OwnLandForTests.nether(empty());
        OwnLand.made(level.getChunkSource().getChunkNow(0, 0), -1);
        var asked = OwnLandForTests.blazes(level);
        ProviderSpawns1122.ofTheGenerator(asked);
        assertTrue(asked.getSpawnerDataList().isEmpty(), "the mod names none");
    }

    /** No other dimension has land of the game beside the mod's. */
    @Test
    void anotherDimensionNeedsNoMark() throws Exception {
        var level = OwnLandForTests.nether(empty());
        Allocated.set(level, net.minecraft.world.level.Level.class, "dimension", net.minecraft.world.level.Level.END);
        assertFalse(OwnLand.isTheGames(level, BlockPos.ZERO));
    }

    @Test
    void aNewChunkIsMarked() throws Exception {
        for (int dimension : new int[] {-1, 7}) {
            var generator = generator(dimension, OwnLandForTests.biome());
            Allocated.set(generator, LegacyChunkGenerator1122.class, "failed", true); // no mod is there: the land stays empty
            var chunk = OwnLandForTests.ready(Allocated.of(ProtoChunk.class));
            Allocated.set(chunk, net.minecraft.world.level.chunk.ChunkAccess.class, "chunkPos", new net.minecraft.world.level.ChunkPos(0, 0));
            assertSame(chunk, generator.fillFromNoise(null, null, null, chunk).join());
            assertEquals(dimension == -1, OwnLandForTests.marked(chunk), "dimension " + dimension);
        }
    }

    /** A modern structure on the mod's land that names its mobs has them, as in the game. */
    @Test
    void aModernStructureOnTheModsLandHasItsMobs() throws Exception {
        var level = OwnLandForTests.nether(empty());
        OwnLand.made(level.getChunkSource().getChunkNow(0, 0), -1);
        OwnLandForTests.insideAStructure(level);
        var asked = OwnLandForTests.blazes(level);
        ProviderSpawns1122.ofTheGenerator(asked);
        assertEquals(1, asked.getSpawnerDataList().size());
        assertFalse(OwnLand.keepsItsMobs(level, new BlockPos(3, 110, 3), net.minecraft.world.entity.MobCategory.MONSTER), "above it");
    }

    /** The fortress is the mod's to build: a set that has nothing else is not planned in its Nether. The heights are those the game's Nether counts from. */
    @Test
    void theModsNetherPlansTheGamesOtherStructures() throws Exception {
        var biome = OwnLandForTests.biome();
        var spread = new RandomSpreadStructurePlacement(27, 4, RandomSpreadType.LINEAR, 30084232);
        var sets = new MappedRegistry<>(Registries.STRUCTURE_SET, Lifecycle.stable());
        sets.register(ResourceKey.create(Registries.STRUCTURE_SET, ResourceLocation.withDefaultNamespace("fortresses")),
                new StructureSet(Holder.direct(OwnLandForTests.fortress(biome)), spread), RegistrationInfo.BUILT_IN);
        sets.register(ResourceKey.create(Registries.STRUCTURE_SET, ResourceLocation.withDefaultNamespace("others")),
                new StructureSet(Holder.direct(OwnLandForTests.fossil(biome, java.util.Map.of())), spread), RegistrationInfo.BUILT_IN);
        var own = generator(7, biome);
        assertEquals(2, own.createState(sets.asLookup(), null, 1L).possibleStructureSets().size(), "a dimension of the mod's own");
        assertEquals(List.of(256, 63), List.of(own.getGenDepth(), own.getSeaLevel()));
        // the mod's biomes are not the game's: they are in no structure's list
        var nether = generator(-1, OwnLandForTests.biome()).mcc$adding(OwnLandForTests.additions(biome));
        assertEquals(1, nether.createState(sets.asLookup(), null, 1L).possibleStructureSets().size(), "the Nether");
        assertEquals(List.of(128, 32), List.of(nether.getGenDepth(), nether.getSeaLevel()));
    }

    /** Every old game ran all world generators in these three dimensions. The population runs its own version's; the others come once, in the order of the game's land. */
    @Test
    void theGeneratorsOfOtherVersionsRunAroundItsOwn() throws Exception {
        legacyconnector.v1_7_10.cpw.mods.fml.common.IWorldGenerator older = (random, x, z, world, land, provider) -> { };
        legacyconnector.v1_12_2.net.minecraftforge.fml.common.IWorldGenerator newer = (random, x, z, world, land, provider) -> { };
        var generators = new java.util.LinkedHashMap<String, Object>();
        generators.put("early", new Object());
        generators.put("of_1.7.10", older);
        generators.put("of_1.12.2", newer);
        generators.put("late", new Object());
        List<String> runs = new java.util.ArrayList<>();
        var level = OwnLandForTests.nether(empty());
        OwnLandForTests.listing(level, generators, runs::add);
        for (int dimension : new int[] {-1, 0, 1, 7}) {
            var land = generator(dimension, OwnLandForTests.biome());
            runs.clear();
            land.mcc$otherGenerators(level, 3, -2, true);
            assertEquals(dimension == 7 ? List.of() : List.of("early 3,-2", "of_1.7.10 3,-2"), runs, "before, dimension " + dimension);
            runs.clear();
            land.mcc$otherGenerators(level, 3, -2, false);
            assertEquals(dimension == 7 ? List.of() : List.of("late 3,-2"), runs, "after, dimension " + dimension);
        }
    }

    /** With none of its own version in the list there is no order to keep: all come after the population. */
    @Test
    void withoutGeneratorsOfItsOwnTheOthersComeOnce() throws Exception {
        List<String> runs = new java.util.ArrayList<>();
        var level = OwnLandForTests.nether(empty());
        OwnLandForTests.listing(level, java.util.Map.of("only", new Object()), runs::add);
        var land = generator(0, OwnLandForTests.biome());
        land.mcc$otherGenerators(level, 3, -2, true);
        assertEquals(List.of(), runs);
        land.mcc$otherGenerators(level, 3, -2, false);
        assertEquals(List.of("only 3,-2"), runs);
    }
}
