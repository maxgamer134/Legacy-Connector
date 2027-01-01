package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.BlockVine;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2's vines: up a column to y=128, in each air block on the first side the old block takes; at a solid block the column moves sideways. */
public class WorldGenVines extends WorldGenerator {
    public WorldGenVines() {
        super(false);
    }

    @Override
    public boolean generate(World worldIn, Random rand, BlockPos position) {
        EnumFacing[] sides = {EnumFacing.NORTH, EnumFacing.EAST, EnumFacing.SOUTH, EnumFacing.WEST};
        for (BlockPos p = position; p.getY() < 128; p = p.up()) {
            if (!worldIn.isAirBlock(p)) {
                p = p.add(rand.nextInt(4) - rand.nextInt(4), 0, rand.nextInt(4) - rand.nextInt(4));
                continue;
            }
            for (EnumFacing side : sides) {
                if (!Blocks.VINE.canPlaceBlockOnSide(worldIn, p, side)) continue;
                // on the side that was asked for, though the wall it was asked about is the one opposite: so does 1.12.2
                worldIn.setBlockState(p, Blocks.VINE.getDefaultState().withProperty(BlockVine.NORTH, side == EnumFacing.NORTH).withProperty(BlockVine.EAST, side == EnumFacing.EAST)
                        .withProperty(BlockVine.SOUTH, side == EnumFacing.SOUTH).withProperty(BlockVine.WEST, side == EnumFacing.WEST), 2);
                break;
            }
        }
        return true;
    }
}
