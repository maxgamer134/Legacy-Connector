package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2's second glowstone cluster, by 1.12.2's algorithm. */
public class WorldGenGlowStone2 extends WorldGenerator {
    public WorldGenGlowStone2() {
        super(false);
    }

    @Override
    public boolean generate(World worldIn, Random rand, BlockPos position) {
        if (!worldIn.isAirBlock(position) || worldIn.getBlockState(position.up()).getBlock() != Blocks.NETHERRACK) return false;
        worldIn.setBlockState(position, Blocks.GLOWSTONE.getDefaultState(), 2);
        for (int i = 0; i < 1500; ++i) {
            BlockPos at = position.add(rand.nextInt(8) - rand.nextInt(8), -rand.nextInt(12), rand.nextInt(8) - rand.nextInt(8));
            if (!worldIn.isAirBlock(at)) continue;
            int beside = 0;
            for (EnumFacing side : EnumFacing.values()) {
                if (worldIn.getBlockState(at.offset(side)).getBlock() == Blocks.GLOWSTONE) ++beside;
                if (beside > 1) break;
            }
            if (beside == 1) worldIn.setBlockState(at, Blocks.GLOWSTONE.getDefaultState(), 2);
        }
        return true;
    }
}
