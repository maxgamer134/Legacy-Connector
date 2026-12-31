package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureType;
import legacyconnector.v1_12_2.net.minecraft.init.Biomes;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.world.biome.Biome;
import legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeBeach;
import legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeDecorator;
import legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeDesert;
import legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeForest;
import legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeHills;
import legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeJungle;
import legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeMesa;
import legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeMushroomIsland;
import legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeRiver;
import legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeSavanna;
import legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeStoneBeach;
import legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeTaiga;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * The game's own biomes as 1.12.2 made them (read in {@code Biome.registerBiomes} and the classes' constructors): mods ask for the class, the height, the
 * ground and the decorator's numbers to decide where their own things grow. They were plain Biome objects of one height with grass on top.
 */
class VanillaBiomeClasses1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.entities();
    }

    /** fields | class | top, filler | trees flowers grass deadBush mushrooms bigMushrooms reeds cacti lilies sand gravel. */
    private static final String[] ORIGINAL = {
        "OCEAN DEEP_OCEAN FROZEN_OCEAN|Ocean|grass 0 dirt 0|0 2 1 0 0 0 0 0 0 3 1",
        "PLAINS MUTATED_PLAINS|Plains|grass 0 dirt 0|0 4 10 0 0 0 0 0 0 3 1",
        "DESERT DESERT_HILLS MUTATED_DESERT|Desert|sand 0 sand 0|-999 2 1 2 0 0 50 10 0 3 1",
        "EXTREME_HILLS MUTATED_EXTREME_HILLS MUTATED_EXTREME_HILLS_WITH_TREES|Hills|grass 0 dirt 0|0 2 1 0 0 0 0 0 0 3 1",
        "EXTREME_HILLS_EDGE EXTREME_HILLS_WITH_TREES|Hills|grass 0 dirt 0|3 2 1 0 0 0 0 0 0 3 1",
        "FOREST FOREST_HILLS BIRCH_FOREST BIRCH_FOREST_HILLS|Forest|grass 0 dirt 0|10 2 2 0 0 0 0 0 0 3 1",
        "MUTATED_FOREST|Forest|grass 0 dirt 0|6 100 1 0 0 0 0 0 0 3 1",
        "ROOFED_FOREST MUTATED_ROOFED_FOREST|Forest|grass 0 dirt 0|-999 2 2 0 0 0 0 0 0 3 1",
        "MUTATED_BIRCH_FOREST MUTATED_BIRCH_FOREST_HILLS|ForestMutated|grass 0 dirt 0|10 2 2 0 0 0 0 0 0 3 1",
        "TAIGA TAIGA_HILLS COLD_TAIGA COLD_TAIGA_HILLS MUTATED_TAIGA MUTATED_TAIGA_COLD|Taiga|grass 0 dirt 0|10 2 1 0 1 0 0 0 0 3 1",
        "REDWOOD_TAIGA REDWOOD_TAIGA_HILLS MUTATED_REDWOOD_TAIGA MUTATED_REDWOOD_TAIGA_HILLS|Taiga|grass 0 dirt 0|10 2 7 1 3 0 0 0 0 3 1",
        "SWAMPLAND MUTATED_SWAMPLAND|Swamp|grass 0 dirt 0|2 1 5 1 8 0 10 0 4 0 0",
        "RIVER FROZEN_RIVER|River|grass 0 dirt 0|0 2 1 0 0 0 0 0 0 3 1",
        "HELL|Hell|grass 0 dirt 0|0 2 1 0 0 0 0 0 0 3 1",
        "SKY|End|dirt 0 dirt 0|0 2 1 0 0 0 0 0 0 3 1",
        "ICE_PLAINS ICE_MOUNTAINS|Snow|grass 0 dirt 0|0 2 1 0 0 0 0 0 0 3 1",
        "MUTATED_ICE_FLATS|Snow|snow 0 dirt 0|0 2 1 0 0 0 0 0 0 3 1",
        "MUSHROOM_ISLAND MUSHROOM_ISLAND_SHORE|MushroomIsland|mycelium 0 dirt 0|-100 -100 -100 0 1 1 0 0 0 3 1",
        "BEACH COLD_BEACH|Beach|sand 0 sand 0|-999 2 1 0 0 0 0 0 0 3 1",
        "STONE_BEACH|StoneBeach|stone 0 stone 0|-999 2 1 0 0 0 0 0 0 3 1",
        "JUNGLE JUNGLE_HILLS MUTATED_JUNGLE|Jungle|grass 0 dirt 0|50 4 25 0 0 0 0 0 0 3 1",
        "JUNGLE_EDGE MUTATED_JUNGLE_EDGE|Jungle|grass 0 dirt 0|2 4 25 0 0 0 0 0 0 3 1",
        "SAVANNA SAVANNA_PLATEAU|Savanna|grass 0 dirt 0|1 4 20 0 0 0 0 0 0 3 1",
        "MUTATED_SAVANNA MUTATED_SAVANNA_ROCK|SavannaMutated|grass 0 dirt 0|2 2 5 0 0 0 0 0 0 3 1",
        "MESA MESA_CLEAR_ROCK MUTATED_MESA MUTATED_MESA_CLEAR_ROCK|Mesa|sand 1 stained_hardened_clay 0|-999 0 1 20 0 0 3 5 0 3 1",
        "MESA_ROCK MUTATED_MESA_ROCK|Mesa|sand 1 stained_hardened_clay 0|5 0 1 20 0 0 3 5 0 3 1",
    };

    private static Biome biome(String field) throws Exception {
        return (Biome) Biomes.class.getField(field).get(null);
    }

    @Test
    void everyBiomeIsWhatTheGameMadeIt() throws Exception {
        List<String> wrong = new ArrayList<>();
        int seen = 0;
        for (String line : ORIGINAL) {
            String wanted = line.substring(line.indexOf('|') + 1);
            for (String field : line.substring(0, line.indexOf('|')).split(" ")) {
                seen++;
                String is = describe(biome(field));
                if (!is.equals(wanted)) wrong.add(field + "\n  is  " + is + "\n  was " + wanted);
            }
        }
        assertEquals(List.of(), wrong);
        assertEquals(61, seen, "all but the void");
    }

    private static String describe(Biome b) {
        String cls = b.getClass().getSimpleName().substring("Biome".length());
        BiomeDecorator d = b.decorator;
        return cls + "|" + name(b.topBlock) + " " + name(b.fillerBlock) + "|" + d.treesPerChunk + " " + d.flowersPerChunk + " " + d.grassPerChunk + " " + d.deadBushPerChunk + " "
                + d.mushroomsPerChunk + " " + d.bigMushroomsPerChunk + " " + d.reedsPerChunk + " " + d.cactiPerChunk + " " + d.waterlilyPerChunk + " " + d.sandPatchesPerChunk + " "
                + d.gravelPatchesPerChunk;
    }

    private static String name(IBlockState state) {
        return state.getBlock().getRegistryName().getPath() + " " + state.getBlock().getMetaFromState(state);
    }

    @Test
    void theHeightsAreTheOriginals() {
        height(Biomes.OCEAN, -1.0F, 0.1F);
        height(Biomes.FOREST, 0.1F, 0.2F);
        height(Biomes.EXTREME_HILLS, 1.0F, 0.5F);
        height(Biomes.EXTREME_HILLS_EDGE, 0.8F, 0.3F);
        height(Biomes.SWAMPLAND, -0.2F, 0.1F);
        height(Biomes.STONE_BEACH, 0.1F, 0.8F);
        height(Biomes.SAVANNA_PLATEAU, 1.5F, 0.025F);
        height(Biomes.MUTATED_SAVANNA, 0.3625F, 1.225F);
    }

    private static void height(Biome b, float base, float variation) {
        assertEquals(base, b.getBaseHeight(), 0F, b.getBiomeName());
        assertEquals(variation, b.getHeightVariation(), 0F, b.getBiomeName());
    }

    @Test
    void kindsAndVariants() {
        assertSame(Biomes.OCEAN, Biomes.DEFAULT);
        assertSame(BiomeForest.class, Biomes.MUTATED_BIRCH_FOREST.getBiomeClass());
        assertSame(BiomeSavanna.class, Biomes.MUTATED_SAVANNA.getBiomeClass());
        assertSame(Biomes.MUTATED_PLAINS, Biome.getMutationForBiome(Biomes.PLAINS));
        assertSame(Biomes.MUTATED_SAVANNA_ROCK, Biome.getMutationForBiome(Biomes.SAVANNA_PLATEAU), "its registry name is savanna_rock");
        assertNull(Biome.getMutationForBiome(Biomes.OCEAN));
        assertTrue(Biomes.MUTATED_MESA.isMutation());
    }

    /** A mod's biome of one of the game's classes gets that class's mobs with the usual ones; the game's own take theirs from today's biomes. */
    @Test
    void aModsBiomeHasTheMobsOfItsClass() {
        class Pines extends BiomeTaiga {
            Pines() {
                super(Type.MEGA, new BiomeProperties("Pines"));
            }
        }
        class Woods extends BiomeJungle {
            Woods() {
                super(false, new BiomeProperties("Woods"));
            }
        }
        var pines = mobs(new Pines(), EnumCreatureType.CREATURE);
        assertTrue(pines.contains("EntityWolf 8 4 4") && pines.contains("EntityRabbit 4 2 3") && pines.contains("EntitySheep 12 4 4"), pines.toString());
        assertTrue(mobs(new Woods(), EnumCreatureType.MONSTER).contains("EntityOcelot 2 1 1"));
        var llamas = mobs(Biomes.EXTREME_HILLS, EnumCreatureType.CREATURE);
        assertEquals(llamas.stream().distinct().toList(), llamas, "no kind twice");
    }

    private static List<String> mobs(Biome b, legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureType type) {
        List<String> out = new ArrayList<>();
        for (Biome.SpawnListEntry e : b.getSpawnableList(type)) out.add(e.entityClass.getSimpleName() + " " + e.itemWeight + " " + e.minGroupCount + " " + e.maxGroupCount);
        return out;
    }

    @Test
    void treesOfTheirKind() {
        Random rand = new Random(5);
        List<String> spruces = new ArrayList<>();
        for (int i = 0; i < 200; i++) spruces.add(Biomes.TAIGA.getRandomTreeFeature(rand).getClass().getSimpleName());
        assertEquals(List.of("WorldGenTaiga1", "WorldGenTaiga2"), spruces.stream().distinct().sorted().toList());
        assertEquals("WorldGenSwamp", Biomes.SWAMPLAND.getRandomTreeFeature(rand).getClass().getSimpleName());
        assertTrue(Biomes.EXTREME_HILLS instanceof BiomeHills);
    }

    private static List<Biome> constants() throws IllegalAccessException {
        List<Biome> out = new ArrayList<>();
        for (var f : Biomes.class.getFields()) if (f.get(null) instanceof Biome b) out.add(b);
        assertEquals(63, out.size());
        return out;
    }

    @Test
    void namesClimateAndNumbersStay() throws Exception {
        assertEquals("minecraft:plains", Biomes.PLAINS.getRegistryName().toString());
        assertEquals("minecraft:extreme_hills", Biomes.EXTREME_HILLS.getRegistryName().toString());
        assertEquals(1, Biome.getIdForBiome(Biomes.PLAINS));
        assertEquals(37, Biome.getIdForBiome(Biomes.MESA));
        for (Biome b : constants()) {
            assertNotSame(Biome.class, b.getClass(), String.valueOf(b.getRegistryName()));
            assertNull(b.mcc$climateChange(), "no edit of a mod: " + b.getRegistryName());
        }
        assertEquals(2.0F, Biomes.DESERT.getDefaultTemperature());
    }

    /** The lists come from the modern biome; what the class's constructor adds for a mod's biome would be there twice. */
    @Test
    void noMobIsListedTwice() {
        assertEquals(1, count(Biomes.EXTREME_HILLS, EnumCreatureType.CREATURE, "EntityLlama"));
        assertEquals(1, count(Biomes.PLAINS, EnumCreatureType.CREATURE, "EntityHorse"));
        assertEquals(1, count(Biomes.JUNGLE, EnumCreatureType.CREATURE, "EntityParrot"));
        assertEquals(2, count(Biomes.JUNGLE, EnumCreatureType.CREATURE, "EntityChicken"), "the modern jungle has two entries of its own");
        assertEquals(1, count(Biomes.TAIGA, EnumCreatureType.CREATURE, "EntityWolf"));
        assertEquals(1, count(Biomes.HELL, EnumCreatureType.MONSTER, "EntityMagmaCube"));
    }

    private static long count(Biome biome, EnumCreatureType type, String mob) {
        return mobs(biome, type).stream().filter(e -> e.startsWith(mob + " ")).count();
    }

    /** The ground is of the constants in {@code Blocks}, which mods compare with, and every biome answers a tree and a grass. */
    @Test
    void groundAndGrowth() throws Exception {
        assertSame(Blocks.SAND, Biomes.DESERT.topBlock.getBlock());
        assertSame(Blocks.SAND, new BiomeDesert(new Biome.BiomeProperties("Mine")).topBlock.getBlock());
        assertSame(Blocks.GRASS, Biomes.PLAINS.topBlock.getBlock());
        assertSame(Blocks.DIRT, Biomes.PLAINS.fillerBlock.getBlock());
        for (Biome b : constants()) {
            for (int seed = 0; seed < 20; seed++) {
                assertNotNull(b.getRandomTreeFeature(new Random(seed)));
                assertNotNull(b.getRandomWorldGenForGrass(new Random(seed)));
            }
        }
    }

    /** 1.8's constructors with a number: the class names are 1.12.2's after the renames. */
    @Test
    void theOlderConstructors() {
        assertEquals(3, new BiomeHills(-1, true).decorator.treesPerChunk);
        assertEquals(2, new BiomeJungle(-1, true).decorator.treesPerChunk);
        assertEquals(7, new BiomeTaiga(-1, 2).decorator.grassPerChunk);
        assertEquals(5, new BiomeMesa(-1, false, true).decorator.treesPerChunk);
        for (Biome b : new Biome[] {new BiomeBeach(-1), new BiomeStoneBeach(-1), new BiomeRiver(-1), new BiomeMushroomIsland(-1)}) assertNotNull(b.decorator);
    }

    /** Without its poppy the plains may not leave the choice to the game, which could plant one. */
    @Test
    void aFlowerAModTookAway() throws Exception {
        var plains = Biomes.PLAINS;
        var field = Biome.class.getDeclaredField("flowers");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        var flowers = (List<Object>) field.get(plains);
        var before = List.copyOf(flowers);
        var poppy = Blocks.RED_FLOWER.getDefaultState();
        var seen = new ArrayList<IBlockState>();
        var world = new testmod1122.HostHooks1122.OneBiomeWorld() {
            @Override
            public boolean setBlockState(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, IBlockState state, int flags) {
                return seen.add(state);
            }
        };
        try {
            assertTrue(flowers.removeIf(f -> f instanceof Biome.FlowerEntry e && e.state == poppy));
            assertEquals(before.size() - 1, flowers.size());
            for (int i = 0; i < 64; i++) {
                assertTrue(plains.mcc$plantAdded(world, new Random(i), new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(0, 64, 0)), "draw " + i);
            }
            assertEquals(false, seen.contains(poppy));
        } finally {
            flowers.clear();
            flowers.addAll(before);
        }
    }

    /** Bone meal: a flower a mod added to one of the game's biomes comes by its weight, the others are left to the game. */
    @Test
    void flowersAModAdds() throws Exception {
        var plains = Biomes.PLAINS;
        assertEquals(false, plains.mcc$flowersChanged());
        var seen = new ArrayList<IBlockState>();
        var world = new testmod1122.HostHooks1122.OneBiomeWorld() {
            @Override
            public boolean setBlockState(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, IBlockState state, int flags) {
                return seen.add(state);
            }
        };
        var pos = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(0, 64, 0);
        var field = Biome.class.getDeclaredField("flowers");
        field.setAccessible(true);
        var flowers = (List<?>) field.get(plains);
        plains.addFlower(Blocks.STONE.getDefaultState(), 1000000);
        try {
            assertTrue(Vanilla1122.flowersChanged());
            assertTrue(plains.mcc$plantAdded(world, new Random(3), pos));
            assertEquals(List.of(Blocks.STONE.getDefaultState()), seen);
        } finally {
            flowers.remove(flowers.size() - 1);
        }
        assertEquals(false, plains.mcc$flowersChanged());
    }
}
