package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2's ice spike, by 1.12.2's algorithm. */
public class WorldGenIceSpike extends WorldGenerator {
    public WorldGenIceSpike() {
        super(false);
    }

    /** Ice where air, dirt, snow, ice (and, for the foot, the spike's own ice) stands. */
    private boolean ice(World world, BlockPos at, boolean foot) {
        IBlockState state = world.getBlockState(at);
        Block block = state.getBlock();
        if (!block.isAir(state, world, at) && block != Blocks.DIRT && block != Blocks.SNOW && block != Blocks.ICE && !(foot && block == Blocks.PACKED_ICE)) return false;
        setBlockAndNotifyAdequately(world, at, Blocks.PACKED_ICE.getDefaultState());
        return true;
    }

    @Override
    public boolean generate(World worldIn, Random rand, BlockPos position) {
        while (worldIn.isAirBlock(position) && position.getY() > 2) position = position.down();
        if (worldIn.getBlockState(position).getBlock() != Blocks.SNOW) return false;
        position = position.up(rand.nextInt(4));
        int height = rand.nextInt(4) + 7;
        int width = height / 4 + rand.nextInt(2);
        if (width > 1 && rand.nextInt(60) == 0) position = position.up(10 + rand.nextInt(30));
        for (int y = 0; y < height; ++y) {
            float f = (1.0F - (float) y / (float) height) * (float) width;
            int r = MathHelper.ceil(f);
            for (int x = -r; x <= r; ++x) {
                float fx = (float) MathHelper.abs(x) - 0.25F;
                for (int z = -r; z <= r; ++z) {
                    float fz = (float) MathHelper.abs(z) - 0.25F;
                    if ((x != 0 || z != 0) && fx * fx + fz * fz > f * f) continue;
                    if ((x == -r || x == r || z == -r || z == r) && rand.nextFloat() > 0.75F) continue;
                    ice(worldIn, position.add(x, y, z), false);
                    if (y != 0 && r > 1) ice(worldIn, position.add(x, -y, z), false);
                }
            }
        }
        int spread = Math.max(0, Math.min(1, width - 1));
        for (int x = -spread; x <= spread; ++x) {
            for (int z = -spread; z <= spread; ++z) {
                BlockPos at = position.add(x, -1, z);
                int run = Math.abs(x) == 1 && Math.abs(z) == 1 ? rand.nextInt(5) : 50;
                while (at.getY() > 50 && ice(worldIn, at, true)) {
                    at = at.down();
                    if (--run <= 0) {
                        at = at.down(rand.nextInt(5) + 1);
                        run = rand.nextInt(5);
                    }
                }
            }
        }
        return true;
    }
}
