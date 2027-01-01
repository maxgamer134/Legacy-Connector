package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2's sugar cane: 20 tries at one height beside water, columns of two to four. */
public class WorldGenReed extends WorldGenerator {
    public WorldGenReed() {
        super(false);
    }

    @Override
    public boolean generate(World worldIn, Random rand, BlockPos position) {
        for (int i = 0; i < 20; ++i) {
            BlockPos at = position.add(rand.nextInt(4) - rand.nextInt(4), 0, rand.nextInt(4) - rand.nextInt(4));
            if (!worldIn.isAirBlock(at)) continue;
            boolean water = false;
            for (EnumFacing side : EnumFacing.Plane.HORIZONTAL) water |= worldIn.getBlockState(at.down().offset(side)).getMaterial() == Material.WATER;
            if (!water) continue;
            int height = 2 + rand.nextInt(rand.nextInt(3) + 1);
            for (int k = 0; k < height; ++k) {
                // 1.12.2 asks at the foot each time, not at the block it is about to place
                if (Blocks.REEDS.canBlockStay(worldIn, at)) worldIn.setBlockState(at.up(k), Blocks.REEDS.getDefaultState(), 2);
            }
        }
        return true;
    }
}
