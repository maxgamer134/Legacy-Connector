package legacyconnector.v1_12_2.net.minecraft.block;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What the game's redstone dust joins, from the bytecode of 1.12.2: only its own dust and repeaters are known to it, any other block is asked. */
class OwnRedstone1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static boolean joins(Block block, EnumFacing side) {
        return BlockRedstoneWire.canConnectTo(block.getDefaultState(), side, null, BlockPos.ORIGIN);
    }

    private static final class OwnWire extends BlockRedstoneWire {
        final boolean joins;

        OwnWire(boolean joins) {
            this.joins = joins;
        }

        @Override
        public boolean canConnectRedstone(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
            return joins;
        }
    }

    @Test
    void aModsWireIsAsked() {
        assertFalse(joins(new OwnWire(false), EnumFacing.NORTH));
        assertTrue(joins(new OwnWire(true), EnumFacing.NORTH));
        assertTrue(joins(Blocks.REDSTONE_WIRE, EnumFacing.NORTH));
        assertTrue(joins(Blocks.REDSTONE_WIRE, null));
    }

    private static final class OwnDiode extends BlockRedstoneRepeater {
        OwnDiode() {
            super(false);
        }

        @Override
        public boolean canConnectRedstone(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
            return side == EnumFacing.EAST;
        }
    }

    @Test
    void aRepeaterAlongItsWayAndAComparatorAllAround() {
        EnumFacing way = Blocks.UNPOWERED_REPEATER.getDefaultState().getValue(BlockHorizontal.FACING);
        assertTrue(joins(Blocks.UNPOWERED_REPEATER, way));
        assertTrue(joins(Blocks.POWERED_REPEATER, way.getOpposite()));
        assertFalse(joins(Blocks.UNPOWERED_REPEATER, way.rotateY()));
        for (EnumFacing side : EnumFacing.HORIZONTALS) assertTrue(joins(Blocks.UNPOWERED_COMPARATOR, side), side.getName());
        assertTrue(BlockRedstoneDiode.isDiode(Blocks.POWERED_COMPARATOR.getDefaultState()));
        var own = new OwnDiode();
        assertFalse(BlockRedstoneDiode.isDiode(own.getDefaultState()));
        assertTrue(joins(own, EnumFacing.EAST));
        assertFalse(joins(own, EnumFacing.NORTH));
    }
}
