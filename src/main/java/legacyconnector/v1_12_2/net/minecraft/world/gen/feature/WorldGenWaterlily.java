package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2's lily pads: ten tries, where the old block may be placed. */
public class WorldGenWaterlily extends WorldGenerator {
    public WorldGenWaterlily() {
        super(false);
    }

    @Override
    public boolean generate(World worldIn, Random rand, BlockPos position) {
        for (int i = 0; i < 10; ++i) {
            BlockPos p = position.add(rand.nextInt(8) - rand.nextInt(8), rand.nextInt(4) - rand.nextInt(4), rand.nextInt(8) - rand.nextInt(8));
            if (worldIn.isAirBlock(p) && Blocks.WATERLILY.canPlaceBlockAt(worldIn, p)) worldIn.setBlockState(p, Blocks.WATERLILY.getDefaultState(), 2);
        }
        return true;
    }
}
