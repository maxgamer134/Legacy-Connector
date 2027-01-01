package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2's cactus columns, by 1.12.2's algorithm. */
public class WorldGenCactus extends WorldGenerator {
    public WorldGenCactus() {
        super(false);
    }

    @Override
    public boolean generate(World worldIn, Random rand, BlockPos position) {
        for (int i = 0; i < 10; i++) {
            BlockPos at = position.add(rand.nextInt(8) - rand.nextInt(8), rand.nextInt(4) - rand.nextInt(4), rand.nextInt(8) - rand.nextInt(8));
            if (!worldIn.isAirBlock(at)) continue;
            int height = 1 + rand.nextInt(rand.nextInt(3) + 1);
            for (int k = 0; k < height; k++) {
                // 1.12.2 asks at the foot each time, not at the block it is about to place
                if (Blocks.CACTUS.canBlockStay(worldIn, at)) worldIn.setBlockState(at.up(k), Blocks.CACTUS.getDefaultState(), 2);
            }
        }
        return true;
    }
}
