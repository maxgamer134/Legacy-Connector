package legacyconnector.v1_12_2.net.minecraft.util.math;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** 1.12's pooled position: given back by {@code release}; writing to it afterwards takes it back (with an error in the log). */
class PooledBlockPosRelease1122Test {
    private static Object released(BlockPos.PooledMutableBlockPos pos) throws ReflectiveOperationException {
        var field = BlockPos.PooledMutableBlockPos.class.getDeclaredField("released");
        field.setAccessible(true);
        return field.get(pos);
    }

    @Test
    void releaseMarksThePositionAsGivenBack() throws Exception {
        var pos = BlockPos.PooledMutableBlockPos.retain(1, 2, 3);
        assertEquals(false, released(pos));
        pos.release();
        assertEquals(true, released(pos));
        assertEquals(1, pos.getX());

        pos.setPos(4, 5, 6);
        assertEquals(false, released(pos));
        assertEquals(5, pos.getY());
    }
}
