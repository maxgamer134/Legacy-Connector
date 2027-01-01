package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2's small island of the End, by 1.12.2's algorithm. */
public class WorldGenEndIsland extends WorldGenerator {
    public WorldGenEndIsland() {
        super(false);
    }

    @Override
    public boolean generate(World worldIn, Random rand, BlockPos position) {
        float r = (float) (rand.nextInt(3) + 4);
        for (int y = 0; r > 0.5F; --y) {
            for (int x = MathHelper.floor(-r); x <= MathHelper.ceil(r); ++x) {
                for (int z = MathHelper.floor(-r); z <= MathHelper.ceil(r); ++z) {
                    if ((float) (x * x + z * z) <= (r + 1.0F) * (r + 1.0F)) setBlockAndNotifyAdequately(worldIn, position.add(x, y, z), Blocks.END_STONE.getDefaultState());
                }
            }
            r = (float) ((double) r - ((double) rand.nextInt(2) + 0.5D));
        }
        return true;
    }
}
