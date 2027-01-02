package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Code that writes a chunk's blocks writes a door's halves one by one, each knowing only its own part. */
class DoorHalvesPairedTest {
    private static final BlockPos LOW = new BlockPos(0, 64, 0), HIGH = LOW.above();

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static void write(Map<BlockPos, BlockState> world, BlockPos pos, BlockState state) {
        world.put(pos, state);
        world.put(pos, DoorHalves.paired(pos, state, p -> world.getOrDefault(p, Blocks.AIR.defaultBlockState()), world::put));
    }

    @Test
    void theHalvesAgreeInEitherOrder() {
        BlockState lower = Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.WEST).setValue(DoorBlock.OPEN, true);
        BlockState upper = Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER).setValue(DoorBlock.HINGE, DoorHingeSide.RIGHT);
        BlockState whole = lower.setValue(DoorBlock.HINGE, DoorHingeSide.RIGHT);
        for (boolean lowerFirst : new boolean[] {true, false}) {
            var world = new HashMap<BlockPos, BlockState>();
            if (lowerFirst) write(world, LOW, lower);
            write(world, HIGH, upper);
            if (!lowerFirst) write(world, LOW, lower);
            assertEquals(whole, world.get(LOW));
            assertEquals(whole.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), world.get(HIGH));
        }
    }

    @Test
    void anotherDoorIsLeftAlone() {
        var world = new HashMap<BlockPos, BlockState>();
        BlockState oak = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH);
        write(world, LOW, oak);
        write(world, HIGH, Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        assertEquals(oak, world.get(LOW));
    }
}
