package legacyconnector.v1_12_2.net.minecraft.dispenser;

import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;

/** The dispenser (or dropper) that is dispensing: its centre, position, state and tile entity. */
public interface IBlockSource extends ILocatableSource {
    @Override
    double getX();

    @Override
    double getY();

    @Override
    double getZ();

    BlockPos getBlockPos();

    /** Not abstract: Minecraft 1.9 added it, so a block source of a 1.8.9 jar has none. */
    default IBlockState getBlockState() {
        return getWorld().getBlockState(getBlockPos());
    }

    <T extends TileEntity> T getBlockTileEntity();

    /** Minecraft 1.9 to 1.10: the metadata of the dispenser's block. */
    default int getBlockMetadata() {
        IBlockState state = getBlockState();
        return state.getBlock().getMetaFromState(state);
    }
}
