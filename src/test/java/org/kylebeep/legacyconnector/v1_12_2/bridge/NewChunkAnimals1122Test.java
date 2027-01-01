package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Biomes;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.DifficultyInstance;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.WorldEntitySpawner;
import legacyconnector.v1_12_2.net.minecraft.world.biome.Biome;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.world.level.LevelAccessor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.Landed1122;

/** {@code performWorldGenSpawning} with a mod's biome: its list and its chance at that moment, as 1.12.2 asked them. */
class NewChunkAnimals1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.living();
    }

    @BeforeEach
    void nobody() {
        Landed1122.Bear.GOT.clear();
    }

    private static final class Meadows extends World {
        final Biome biome;
        final BlocksLevel level;
        final List<Entity> spawned = new ArrayList<>();
        /** Nobody can stand here. */
        boolean bare;

        Meadows(Biome biome) throws ReflectiveOperationException {
            super((LevelAccessor) null);
            this.biome = biome;
            level = BlocksLevel.of(Map.of()).withWorldData().withServer()
                    .dark(VanillaRegistries.createLookup().lookupOrThrow(Registries.BIOME).getOrThrow(net.minecraft.world.level.biome.Biomes.THE_VOID)); // which has no animals
        }

        @Override
        public LevelAccessor mcc$access() {
            return level;
        }

        @Override
        public Biome getBiome(BlockPos pos) {
            return biome;
        }

        @Override
        public IBlockState getBlockState(BlockPos pos) {
            return (pos.getY() < 64 ? bare ? Blocks.BEDROCK : Blocks.STONE : Blocks.AIR).getDefaultState();
        }

        @Override
        public BlockPos getTopSolidOrLiquidBlock(BlockPos pos) {
            return new BlockPos(pos.getX(), 64, pos.getZ());
        }

        @Override
        public DifficultyInstance getDifficultyForLocation(BlockPos pos) {
            return null;
        }

        @Override
        public int getSeaLevel() {
            return 63;
        }

        @Override
        public boolean spawnEntity(Entity entity) {
            return spawned.add(entity);
        }
    }

    @Test
    void theListOfTheMomentIsUsed() throws Exception {
        var biome = new Landed1122.Meadow();
        var world = new Meadows(biome);
        WorldEntitySpawner.performWorldGenSpawning(world, biome, 40, -24, 16, 16, new Random(7));
        assertEquals(4, world.spawned.size(), "one group of four, on stone and in the dark");
        assertEquals(2, biome.chances, "asked before each group");
        for (Entity bear : world.spawned) {
            assertSame(Landed1122.Bear.class, bear.getClass());
            double x = Entity.mcc$get$posX(bear), z = Entity.mcc$get$posZ(bear);
            assertTrue(x > 40 && x < 56 && z > -24 && z < -8, "within the named area: " + x + "," + z);
            assertEquals(64.0, Entity.mcc$get$posY(bear), 1.0E-6);
        }
        assertEquals(4, Landed1122.Bear.GOT.size());
        assertNull(Landed1122.Bear.GOT.get(0));
        assertNotNull(Landed1122.Bear.GOT.get(1), "the group's data goes from one to the next");
        assertSame(Landed1122.Bear.GOT.get(1), Landed1122.Bear.GOT.get(3));
    }

    /** Where each one goes is drawn as in 1.12.2: worked out here with the same numbers, as the original's code reads. */
    @Test
    void theNumbersAreDrawnInTheOldOrder() throws Exception {
        var biome = new Landed1122.Meadow();
        var world = new Meadows(biome);
        WorldEntitySpawner.performWorldGenSpawning(world, biome, 40, -24, 16, 16, new Random(99));
        var same = new Random(99);
        same.nextFloat(); // whether there is a group
        int count = 4 + same.nextInt(1);
        int x = 40 + same.nextInt(16), z = -24 + same.nextInt(16), fromX = x, fromZ = z;
        assertEquals(count, world.spawned.size());
        for (int i = 0; i < count; i++) {
            assertEquals(x + 0.5, Entity.mcc$get$posX(world.spawned.get(i)), 1.0E-6);
            assertEquals(z + 0.5, Entity.mcc$get$posZ(world.spawned.get(i)), 1.0E-6);
            same.nextFloat(); // where it looks
            x += same.nextInt(5) - same.nextInt(5);
            z += same.nextInt(5) - same.nextInt(5);
            while (x < 40 || x >= 56 || z < -24 || z >= -8) {
                x = fromX + same.nextInt(5) - same.nextInt(5);
                z = fromZ + same.nextInt(5) - same.nextInt(5);
            }
        }
    }

    @Test
    void nobodyStandsWhereTheOldRuleForbidsIt() throws Exception {
        var biome = new Landed1122.Meadow();
        var world = new Meadows(biome);
        world.bare = true;
        WorldEntitySpawner.performWorldGenSpawning(world, biome, 40, -24, 16, 16, new Random(7));
        assertEquals(List.of(), world.spawned);
        biome.today.clear();
        biome.chances = 0;
        WorldEntitySpawner.performWorldGenSpawning(world, biome, 40, -24, 16, 16, new Random(7));
        assertEquals(0, biome.chances, "an empty list ends it");
    }

    @Test
    void theGamesBiomesKeepTheGamesPass() {
        assertFalse(NewChunkAnimals1122.own(Biomes.PLAINS));
        assertFalse(NewChunkAnimals1122.own(null));
        assertTrue(NewChunkAnimals1122.own(new Landed1122.Meadow()));
    }
}
