package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.BlockTorch;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2's exit portal of the End, by 1.12.2's algorithm. */
public class WorldGenEndPodium extends WorldGenerator {
    /** Where the podium stands: the End's origin column. */
    public static final BlockPos END_PODIUM_LOCATION = BlockPos.ORIGIN;
    public static final BlockPos END_PODIUM_CHUNK_POS = new BlockPos(END_PODIUM_LOCATION.getX() - 4 & -16, 0, END_PODIUM_LOCATION.getZ() - 4 & -16);
    private final boolean activePortal;

    public WorldGenEndPodium(boolean activePortalIn) {
        super(false);
        this.activePortal = activePortalIn;
    }

    @Override
    public boolean generate(World worldIn, Random rand, BlockPos position) {
        int px = position.getX(), py = position.getY(), pz = position.getZ();
        for (BlockPos.MutableBlockPos at : BlockPos.getAllInBoxMutable(new BlockPos(px - 4, py - 1, pz - 4), new BlockPos(px + 4, py + 32, pz + 4))) {
            double far = at.getDistance(px, at.getY(), pz);
            if (far > 3.5D) continue;
            if (at.getY() < py) setBlockAndNotifyAdequately(worldIn, at, (far <= 2.5D ? Blocks.BEDROCK : Blocks.END_STONE).getDefaultState());
            else if (at.getY() > py) setBlockAndNotifyAdequately(worldIn, at, Blocks.AIR.getDefaultState());
            else if (far > 2.5D) setBlockAndNotifyAdequately(worldIn, at, Blocks.BEDROCK.getDefaultState());
            else setBlockAndNotifyAdequately(worldIn, new BlockPos(at), (activePortal ? Blocks.END_PORTAL : Blocks.AIR).getDefaultState());
        }
        for (int i = 0; i < 4; ++i) setBlockAndNotifyAdequately(worldIn, position.up(i), Blocks.BEDROCK.getDefaultState());
        BlockPos torches = position.up(2);
        for (EnumFacing side : EnumFacing.Plane.HORIZONTAL) {
            setBlockAndNotifyAdequately(worldIn, torches.offset(side), Blocks.TORCH.getDefaultState().withProperty(BlockTorch.FACING, side));
        }
        return true;
    }
}
