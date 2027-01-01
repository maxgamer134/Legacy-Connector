package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2's gateway of the End, by 1.12.2's algorithm. */
public class WorldGenEndGateway extends WorldGenerator {
    public WorldGenEndGateway() {
        super(false);
    }

    @Override
    public boolean generate(World worldIn, Random rand, BlockPos position) {
        for (BlockPos.MutableBlockPos at : BlockPos.getAllInBoxMutable(position.add(-1, -2, -1), position.add(1, 2, 1))) {
            boolean x = at.getX() == position.getX(), y = at.getY() == position.getY(), z = at.getZ() == position.getZ();
            boolean end = Math.abs(at.getY() - position.getY()) == 2;
            if (x && y && z) setBlockAndNotifyAdequately(worldIn, new BlockPos(at), Blocks.END_GATEWAY.getDefaultState());
            else if (y) setBlockAndNotifyAdequately(worldIn, at, Blocks.AIR.getDefaultState());
            else if (end && x && z) setBlockAndNotifyAdequately(worldIn, at, Blocks.BEDROCK.getDefaultState());
            else if (!x && !z || end) setBlockAndNotifyAdequately(worldIn, at, Blocks.AIR.getDefaultState());
            else setBlockAndNotifyAdequately(worldIn, at, Blocks.BEDROCK.getDefaultState());
        }
        return true;
    }
}
