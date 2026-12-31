package legacyconnector.v1_7_10.net.minecraft.village;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.7.10: a door that is gone leaves its village, and a village without doors is annihilated. */
class VillageBellGone1710Test {
    private static final BlockPos BELL = new BlockPos(0, 64, 0);
    private static final BlockPos BED = new BlockPos(8, 64, 0);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static Village village(VillageCollection all) {
        Village v = new Village();
        v.addVillageDoorInfo(new VillageDoorInfo(BED.getX(), BED.getY(), BED.getZ(), 0, 0, 0));
        all.mcc$byMeetingPoint.put(BELL.asLong(), v);
        return v;
    }

    @Test
    void theBedGoesAndTheBellStandsInForIt() {
        VillageCollection all = new VillageCollection("villages");
        Village v = village(all);
        all.mcc$forgetGone(p -> true, p -> true, p -> false);
        assertEquals(1, v.getNumVillageDoors());
        assertEquals(0, v.getCenter().posX);
    }

    @Test
    void theBellGoesAndSoDoesTheVillage() {
        VillageCollection all = new VillageCollection("villages");
        Village v = village(all);
        all.mcc$forgetGone(p -> true, p -> false, p -> true);
        assertTrue(v.isAnnihilated());
        assertFalse(all.mcc$byMeetingPoint.containsKey(BELL.asLong()));
    }

    @Test
    void aBedMovedOrAddedCounts() {
        VillageCollection all = new VillageCollection("villages");
        Village v = village(all);
        BlockPos moved = BED.east(), more = BED.north(3);
        all.mcc$forgetGone(p -> true, p -> true, moved::equals);
        all.mcc$addHomes(p -> true, bell -> java.util.List.of(moved));
        assertEquals(1, v.getNumVillageDoors()); // the bed, no longer the bell in its place
        assertEquals(moved.getX(), v.getCenter().posX);
        all.mcc$addHomes(p -> true, bell -> java.util.List.of(moved, more));
        all.mcc$addHomes(p -> true, bell -> java.util.List.of(moved, more));
        assertEquals(2, v.getNumVillageDoors());
        all.mcc$addHomes(p -> false, bell -> java.util.List.of(BED));
        assertEquals(2, v.getNumVillageDoors());
    }

    @Test
    void anUnloadedPlaceIsNotJudged() {
        VillageCollection all = new VillageCollection("villages");
        Village v = village(all);
        all.mcc$forgetGone(p -> false, p -> false, p -> false);
        assertEquals(1, v.getNumVillageDoors());
    }
}
