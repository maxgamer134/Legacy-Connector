package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2's melon patch: 64 tries on grass. */
public class WorldGenMelon extends WorldGenerator {
    public WorldGenMelon() {
        super(false);
    }

    @Override
    public boolean generate(World worldIn, Random rand, BlockPos position) {
        for (int i = 0; i < 64; ++i) {
            BlockPos p = position.add(rand.nextInt(8) - rand.nextInt(8), rand.nextInt(4) - rand.nextInt(4), rand.nextInt(8) - rand.nextInt(8));
            if (Blocks.MELON_BLOCK.canPlaceBlockAt(worldIn, p) && worldIn.getBlockState(p.down()).getBlock() == Blocks.GRASS) {
                worldIn.setBlockState(p, Blocks.MELON_BLOCK.getDefaultState(), 2);
            }
        }
        return true;
    }
}
