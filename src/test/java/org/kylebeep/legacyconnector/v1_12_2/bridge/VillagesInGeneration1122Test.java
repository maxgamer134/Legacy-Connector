package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.function.Predicate;
import java.util.stream.Stream;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.village.Village;
import legacyconnector.v1_12_2.net.minecraft.village.VillageCollection;
import legacyconnector.v1_12_2.net.minecraft.village.VillageDoorInfo;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.level.LevelAccessor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;

/** Village pieces of mods ask for the nearest village while their chunk is made (Village Names): the level's points of interest are not read there. */
class VillagesInGeneration1122Test {
    private static final BlockPos BELL = new BlockPos(8, 64, 8);

    /** One bell, and how often somebody asked. */
    private static class Store extends PoiManager {
        int asked;

        Store() {
            super(null, null, null, false, null, null, null);
        }

        @Override
        public Optional<net.minecraft.core.BlockPos> findClosest(Predicate<Holder<PoiType>> type, net.minecraft.core.BlockPos pos, int distance, Occupancy status) {
            asked++;
            return Optional.of(new net.minecraft.core.BlockPos(8, 64, 8));
        }

        @Override
        public Stream<net.minecraft.core.BlockPos> findAll(Predicate<Holder<PoiType>> type, Predicate<net.minecraft.core.BlockPos> where, net.minecraft.core.BlockPos pos,
                int distance, Occupancy status) {
            asked++;
            return Stream.of(new net.minecraft.core.BlockPos(9, 64, 9));
        }
    }

    private static class Level extends ServerLevel {
        Store store;

        Level() {
            super(null, null, null, null, null, null, null, false, 0, null, false, null);
        }

        @Override
        public PoiManager getPoiManager() {
            return store;
        }

        @Override
        public long getGameTime() {
            return 100L;
        }
    }

    private Level level;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void level() throws Exception {
        var server = Allocated.of(DedicatedServer.class);
        Allocated.set(server, MinecraftServer.class, "serverThread", Thread.currentThread());
        level = Allocated.of(Level.class);
        level.store = Allocated.of(Store.class);
        Allocated.set(level, ServerLevel.class, "server", server);
        Allocated.set(level, net.minecraft.world.level.Level.class, "dimension", net.minecraft.world.level.Level.OVERWORLD);
    }

    private static World world(LevelAccessor access) {
        return new World(access) {};
    }

    private WorldGenRegion region() throws Exception {
        // a step that still runs: its centre is there and not all done, which a world view asks first
        return GenRegionForTests.empty().in(level);
    }

    private static <T> T elsewhere(Callable<T> asked) throws Exception {
        var task = new FutureTask<>(asked);
        var thread = new Thread(task, "generation");
        thread.start();
        thread.join();
        return task.get();
    }

    private static Map<?, ?> noBells(VillageCollection villages) throws Exception {
        var field = VillageCollection.class.getDeclaredField("mcc$noBells");
        field.setAccessible(true);
        return (Map<?, ?>) field.get(villages);
    }

    private static VillageCollection villages(World world) {
        var villages = new VillageCollection("villages");
        villages.setWorldsForAll(world);
        return villages;
    }

    @Test
    void theServersThreadFindsTheVillageAroundABell() {
        var village = villages(world(level)).getNearestVillage(BELL, 0);
        assertNotNull(village);
        assertEquals(BELL, village.getCenter());
        assertTrue(level.store.asked > 0);
        assertEquals(1, village.getNumVillageDoors(), "its one bed");
    }

    @Test
    void aChunkThatIsMadeHasNoVillageYet() throws Exception {
        var region = region();
        var villages = villages(world(region));
        assertNull(elsewhere(() -> villages.getNearestVillage(BELL, 0)), "a generation thread");
        for (var asked : new VillageCollection[] {villages, villages(world(level))}) {
            var previous = World.mcc$enterRegion(region);
            try {
                assertNull(asked.getNearestVillage(BELL, 0), "a chunk that the server's thread makes has the same answer");
            } finally {
                World.mcc$leaveRegion(previous);
            }
        }
        assertTrue(elsewhere(villages::getVillageList).isEmpty());
        assertEquals(0, level.store.asked);
        assertTrue(noBells(villages).isEmpty());
        java.lang.ref.Reference.reachabilityFence(region);
    }

    @Test
    void anotherThreadLeavesTheWorldsOwnVillagesAlone() throws Exception {
        var villages = villages(world(level));
        var village = villages.getNearestVillage(BELL, 0);
        int asked = level.store.asked;
        assertNull(elsewhere(() -> villages.getNearestVillage(BELL, 0)));
        assertTrue(elsewhere(villages::getVillageList).isEmpty());
        assertEquals(0, elsewhere(village::getNumVillageDoors));
        assertEquals(asked, level.store.asked);
        assertTrue(noBells(villages).isEmpty());
    }

    @Test
    void aWorldWithoutALevelKeepsItsVillagesOfDoors() throws Exception {
        var villages = new VillageCollection("villages");
        var village = new Village();
        village.addVillageDoorInfo(new VillageDoorInfo(BELL, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.NORTH, 0));
        var field = VillageCollection.class.getDeclaredField("mcc$ofDoors");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        var doors = (java.util.List<Village>) field.get(villages);
        doors.add(village);
        assertEquals(village, villages.getNearestVillage(BELL, 0));
        assertEquals(1, villages.getVillageList().size());
    }
}
