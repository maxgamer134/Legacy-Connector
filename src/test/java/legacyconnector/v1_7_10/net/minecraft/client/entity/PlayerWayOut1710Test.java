package legacyconnector.v1_7_10.net.minecraft.client.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

/** 1.7.10's EntityPlayerSP.func_145771_j: which way a client player in full blocks is pushed. */
class PlayerWayOut1710Test {
    private static final BlockPos AT = new BlockPos(0, 64, 0);

    @Test
    void roomInThePlaceItselfMeansNoPush() {
        assertNull(EntityPlayerSP.mcc$wayOut(Set.of(AT)::contains, AT, 0.1, 0.5, 2));
        assertNull(EntityPlayerSP.mcc$wayOut(p -> false, AT, 0.1, 0.5, 2));
    }

    @Test
    void theNearestSideWithRoomIsTaken() {
        var full = Set.of(AT, AT.above());
        assertEquals(Direction.WEST, EntityPlayerSP.mcc$wayOut(full::contains, AT, 0.2, 0.5, 2));
        assertEquals(Direction.EAST, EntityPlayerSP.mcc$wayOut(full::contains, AT, 0.8, 0.5, 2));
        assertEquals(Direction.SOUTH, EntityPlayerSP.mcc$wayOut(full::contains, AT, 0.6, 0.9, 2));
    }

    @Test
    void aSideMustBeOpenOverTheWholeHeight() {
        var full = Set.of(AT, AT.above(), AT.west(), AT.east().above(), AT.north(), AT.north().above(), AT.south(), AT.south().above());
        assertNull(EntityPlayerSP.mcc$wayOut(full::contains, AT, 0.9, 0.5, 2));
        var south = Set.of(AT, AT.above(), AT.west(), AT.east(), AT.north());
        assertEquals(Direction.SOUTH, EntityPlayerSP.mcc$wayOut(south::contains, AT, 0.1, 0.5, 2));
        assertNull(EntityPlayerSP.mcc$wayOut(p -> true, AT, 0.5, 0.5, 2));
    }
}
