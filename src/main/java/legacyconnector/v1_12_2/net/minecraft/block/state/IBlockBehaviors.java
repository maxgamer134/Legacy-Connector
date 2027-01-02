package legacyconnector.v1_12_2.net.minecraft.block.state;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** What a block state does when its block is told something. */
public interface IBlockBehaviors {
    boolean onBlockEventReceived(World world, BlockPos pos, int id, int param);

    void neighborChanged(World world, BlockPos pos, Block block, BlockPos fromPos);
}
