package legacyconnector.v1_12_2.net.minecraft.world.gen.structure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.init.Biomes;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.biome.Biome;
import legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeProvider;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import testmod1122.Cavern1122;

/** 1.12.2's mineshafts, strongholds and temples, for a mod's dimension or generator; the numbers were read from the original's bytecode. */
class Mineshaft1122Test {
    @BeforeAll
    static void game() {
        org.kylebeep.legacyconnector.GameForTests.entities();
    }

    private static Cavern1122 of(Biome biome) {
        return new Cavern1122(42L, biome, Blocks.AIR.getDefaultState());
    }

    private static class Shafts extends MapGenMineshaft {
        Shafts(long seed, World world) {
            this.rand = new Random(seed);
            this.world = world;
        }
    }

    private static class Holds extends MapGenStronghold {
        Holds(World world) {
            this.world = world;
        }

        /** No save to read here. */
        @Override
        public void initializeStructureData(World world) {}
    }

    private static class Temples extends MapGenScatteredFeature {
        Temples(Biome biome) {
            this.world = of(biome);
        }

        int count() {
            int found = 0;
            for (int x = -64; x < 64; x++) for (int z = -64; z < 64; z++) if (canSpawnStructureAtCoords(x, z)) found++;
            return found;
        }
    }

    @Test
    void fourInAThousandChunksAndNoneInTheMiddle() {
        Shafts far = new Shafts(1, of(Biomes.PLAINS));
        int found = 0;
        for (int i = 0; i < 50000; i++) if (far.canSpawnStructureAtCoords(500, i)) found++;
        assertTrue(found > 140 && found < 260, "" + found);
        for (int i = 0; i < 5000; i++) assertFalse(far.canSpawnStructureAtCoords(0, 0));
    }

    @Test
    void itStartsWithTheRoomAndStaysNearIt() {
        Set<Class<?>> kinds = new HashSet<>();
        for (long seed = 0; seed < 12; seed++) {
            StructureStart start = new Shafts(seed, of(Biomes.PLAINS)).getStructureStart(100, -100);
            List<StructureComponent> pieces = start.getComponents();
            var room = assertInstanceOf(StructureMineshaftPieces.Room.class, pieces.get(0));
            assertEquals(1602, room.getBoundingBox().minX);
            assertEquals(-1598, room.getBoundingBox().minZ);
            for (int i = 0; i < pieces.size(); i++) {
                kinds.add(pieces.get(i).getClass());
                assertTrue(pieces.get(i).getComponentType() <= 9);
                for (int j = 0; j < i; j++) assertFalse(pieces.get(i).getBoundingBox().intersectsWith(pieces.get(j).getBoundingBox()), "pieces " + i + " and " + j);
            }
        }
        assertEquals(4, kinds.size());
    }

    /** An ordinary shaft lies below the sea; one of the mesa has its middle a little above it. */
    @Test
    void theMesaHasItsOwnKind() {
        var plain = (StructureMineshaftStart) new Shafts(5, of(Biomes.PLAINS)).getStructureStart(100, 100);
        assertSame(MapGenMineshaft.Type.NORMAL, plain.getType());
        assertTrue(plain.getBoundingBox().maxY < 63);
        var mesa = (StructureMineshaftStart) new Shafts(5, of(Biomes.MESA)).getStructureStart(100, 100);
        assertSame(MapGenMineshaft.Type.MESA, mesa.getType());
        var box = mesa.getBoundingBox();
        assertEquals(63 + 5 + box.getYSize() / 2, box.maxY);
    }

    @Test
    void itIsSavedAndReadBack() {
        sameAfterReading(new Shafts(3, of(Biomes.PLAINS)).getStructureStart(100, 100), "Mineshaft");
        sameAfterReading(new Temples(Biomes.DESERT).getStructureStart(3, 3), "Temple");
    }

    static void sameAfterReading(StructureStart start, String name) {
        var saved = start.writeStructureComponentsToNBT(100, 100);
        assertEquals(name, saved.getString("id"));
        StructureStart read = MapGenStructureIO.getStructureStart(saved, null);
        assertNotNull(read);
        assertEquals(start.getComponents().size(), read.getComponents().size());
        for (int i = 0; i < start.getComponents().size(); i++) {
            assertEquals(start.getComponents().get(i).createStructureBaseNBT().toString(), read.getComponents().get(i).createStructureBaseNBT().toString());
        }
    }

    private static Block at(World world, int x, int y, int z) {
        return world.getBlockState(new BlockPos(x, y, z)).getBlock();
    }

    @Test
    void aCorridorHoldsUpWhatIsAboveItAndHasAFloorOverTheVoid() {
        for (boolean roof : new boolean[] {true, false}) {
            Cavern1122 world = of(Biomes.PLAINS);
            if (roof) for (int x = 0; x < 3; x++) for (int z = 0; z < 10; z++) world.setBlockState(new BlockPos(x, 33, z), Blocks.STONE.getDefaultState(), 2);
            var corridor = new StructureMineshaftPieces.Corridor(1, new Random(4), new StructureBoundingBox(0, 30, 0, 2, 32, 9), EnumFacing.SOUTH, MapGenMineshaft.Type.NORMAL);
            assertTrue(corridor.addComponentParts(world, new Random(4), new StructureBoundingBox(-16, -16, 31, 31)));
            for (int z : new int[] {2, 7}) {
                assertEquals(roof, at(world, 0, 30, z) == Blocks.OAK_FENCE);
                assertEquals(roof, at(world, 2, 31, z) == Blocks.OAK_FENCE);
                assertEquals(roof, at(world, 0, 32, z) == Blocks.PLANKS);
            }
            for (int x = 0; x < 3; x++) for (int z = 0; z < 10; z++) assertSame(Blocks.PLANKS, at(world, x, 29, z));
        }
    }

    @Test
    void oneHundredAndTwentyEightStrongholdsInRings() {
        Holds holds = new Holds(of(Biomes.PLAINS));
        int near = 0;
        for (int x = -170; x <= 170; x++) {
            for (int z = -170; z <= 170; z++) {
                if (!holds.canSpawnStructureAtCoords(x, z)) continue;
                double away = Math.sqrt(x * x + z * z);
                assertTrue(away > 80, "" + away); // 4 * 32 - 1.25 * 32, less the 7 chunks a biome may move it
                if (away < 180) near++;
            }
        }
        assertEquals(3, near);
        assertNotNull(holds.getNearestStructurePos(holds.world, new BlockPos(0, 64, 0), false));
    }

    @Test
    void oneTempleInEveryFieldOfThirtyTwoChunksOfItsBiomes() {
        assertEquals(16, new Temples(Biomes.DESERT).count());
        assertEquals(16, new Temples(Biomes.ICE_PLAINS).count());
        assertEquals(0, new Temples(Biomes.PLAINS).count());
        assertInstanceOf(ComponentScatteredFeaturePieces.SwampHut.class, new Temples(Biomes.SWAMPLAND).getStructureStart(2, 2).getComponents().get(0));
        assertInstanceOf(ComponentScatteredFeaturePieces.Igloo.class, new Temples(Biomes.COLD_TAIGA).getStructureStart(2, 2).getComponents().get(0));
    }

    /** The nearest one is asked for while chunks are made: the generator's own random keeps its place. */
    @Test
    void lookingForTheNearestLeavesTheRandomAlone() {
        Shafts shafts = new Shafts(9, of(Biomes.PLAINS));
        BlockPos found = shafts.getNearestStructurePos(shafts.world, new BlockPos(8000, 64, 8000), false);
        assertNotNull(found);
        assertEquals(8, found.getX() & 15);
        assertEquals(new Random(9).nextLong(), shafts.rand.nextLong());
    }

    /** A search on another thread may not take the random between the seeding of a chunk's numbers and their use. */
    @Test
    void aPassSeedsItsRandomUnderTheGeneratorsLock() {
        Holds holds = new Holds(of(Biomes.PLAINS)) {
            @Override
            public boolean canSpawnStructureAtCoords(int x, int z) {
                return false;
            }
        };
        int[] seeded = new int[2];
        holds.rand = new Random(1) {
            @Override
            public synchronized void setSeed(long seed) {
                if (seeded != null) seeded[Thread.holdsLock(holds) ? 0 : 1]++;
                super.setSeed(seed);
            }
        };
        seeded[0] = seeded[1] = 0;
        holds.generate(holds.world, 0, 0, null);
        assertEquals(1 + 17 * 17, seeded[0]);
        assertEquals(0, seeded[1]);
    }

    /** A thread that asks while another one reads the save waits for the starts instead of finding none. */
    @Test
    void whoAsksWhileTheSaveIsReadWaitsForIt() throws InterruptedException {
        Cavern1122 world = of(Biomes.DESERT);
        StructureStart start = new Temples(Biomes.DESERT).getStructureStart(3, 3);
        var box = start.getBoundingBox();
        BlockPos inside = new BlockPos(box.minX + 1, box.minY + 1, box.minZ + 1);
        class Late extends MapGenScatteredFeature {}
        Late temples = new Late();
        boolean[] found = new boolean[1];
        Thread other = new Thread(() -> found[0] = temples.isPositionInStructure(world, inside));
        other.setDaemon(true);
        var saved = new MapGenStructureData(temples.getStructureName()) {
            @Override
            public legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound getTagCompound() {
                other.start();
                long end = System.nanoTime() + 5_000_000_000L;
                while (other.getState() != Thread.State.BLOCKED && other.isAlive() && System.nanoTime() < end) Thread.onSpinWait();
                return super.getTagCompound();
            }
        };
        saved.writeInstance(start.writeStructureComponentsToNBT(3, 3), 3, 3);
        var storage = new legacyconnector.v1_12_2.net.minecraft.world.storage.MapStorage((net.minecraft.world.level.storage.SavedDataStorage) null);
        storage.setData(temples.getStructureName(), saved);
        World.mcc$set$perWorldStorage(world, storage);
        assertTrue(temples.isPositionInStructure(world, inside));
        other.join(5000);
        assertTrue(found[0]);
    }

    /** 1.12.2 reads the biomes in fours, row by row. */
    @Test
    void aPlaceOfABiomeIsLookedForRowByRow() {
        BiomeProvider corner = new BiomeProvider() {
            @Override
            public Biome getBiome(BlockPos pos) {
                return pos.getX() >= 100 || pos.getZ() >= 100 ? Biomes.DESERT : Biomes.PLAINS;
            }
        };
        assertTrue(corner.areBiomesViable(80, 80, 19, List.of(Biomes.PLAINS)));
        assertFalse(corner.areBiomesViable(80, 80, 20, List.of(Biomes.PLAINS)));
        Random never = new Random() {
            @Override
            public int nextInt(int bound) {
                return 1;
            }
        };
        assertEquals(new BlockPos(100, 0, 60), corner.findBiomePosition(80, 80, 20, List.of(Biomes.DESERT), never));
    }

    @Test
    void theGamesOwnGeneratorLeavesTheOverworldToTheModernGame() {
        var plain = new MapGenMineshaft();
        for (int i = 0; i < 1000; i++) assertFalse(plain.canSpawnStructureAtCoords(500, i));
        assertFalse(new MapGenStronghold().canSpawnStructureAtCoords(40, 0));
        assertFalse(new MapGenScatteredFeature().canSpawnStructureAtCoords(4, 4));
        assertFalse(new StructureOceanMonument().canSpawnStructureAtCoords(4, 4));
        assertFalse(new WoodlandMansion().canSpawnStructureAtCoords(4, 4));
    }
}
