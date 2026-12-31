package legacyconnector.v1_12_2.net.minecraft.entity;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** EntityHanging.onValidSurface of 1.12.2: isSideSolid on the facing side, or a solid material, or a diode. */
class HangingSupport1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static boolean holds(Block block) {
        return EntityHanging.mcc$holds(block.getDefaultState(), null, BlockPos.ORIGIN, EnumFacing.NORTH);
    }

    private static Block circuit(boolean side) {
        return new Block(Material.CIRCUITS) {
            @Override
            public boolean isSideSolid(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing facing) {
                return side && facing == EnumFacing.NORTH;
            }
        };
    }

    @Test
    void theBlockIsAsked() {
        assertTrue(holds(circuit(true)));
        assertFalse(holds(circuit(false)));
    }

    @Test
    void aSolidMaterialHoldsWhateverTheSide() {
        assertTrue(holds(new Block(Material.ROCK) {
            @Override
            public boolean isSideSolid(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing facing) {
                return false;
            }
        }));
    }
}
