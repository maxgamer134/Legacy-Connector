package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.kylebeep.legacyconnector.core.worldgen.OldSmallTree;

/** The place of an old tree, asked through the generator's own methods (not a legacy class). */
class TreeSite implements OldSmallTree.Site, OldSmallTree.Vines {
    final WorldGenAbstractTree tree;
    final World world;
    private final IBlockState wood, leaves;

    TreeSite(WorldGenAbstractTree tree, World world, IBlockState wood, IBlockState leaves) {
        this.tree = tree;
        this.world = world;
        this.wood = wood;
        this.leaves = leaves;
    }

    @Override
    public boolean room(int x, int y, int z) {
        return tree.isReplaceable(world, new BlockPos(x, y, z));
    }

    @Override
    public boolean soil(int x, int y, int z) {
        return tree.mcc$canSustain(world, new BlockPos(x, y, z));
    }

    @Override
    public void grew(int x, int y, int z) {
        tree.mcc$plantGrows(world, new BlockPos(x, y, z), new BlockPos(x, y + 1, z));
    }

    @Override
    public boolean takesLeaves(int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        IBlockState state = world.getBlockState(pos);
        return state.getBlock().canBeReplacedByLeaves(state, world, pos);
    }

    @Override
    public boolean takesWood(int x, int y, int z) {
        return tree.mcc$airOrLeaves(world, new BlockPos(x, y, z));
    }

    @Override
    public void leaves(int x, int y, int z) {
        tree.setBlockAndNotifyAdequately(world, new BlockPos(x, y, z), leaves);
    }

    @Override
    public void wood(int x, int y, int z) {
        tree.setBlockAndNotifyAdequately(world, new BlockPos(x, y, z), wood);
    }

    @Override
    public boolean isAir(int x, int y, int z) {
        return world.isAirBlock(new BlockPos(x, y, z));
    }

    @Override
    public boolean isLeaves(int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        IBlockState state = world.getBlockState(pos);
        return state.getBlock().isLeaves(state, world, pos);
    }

    @Override
    public void vine(int x, int y, int z, int meta) {
        tree.setBlockAndNotifyAdequately(world, new BlockPos(x, y, z), Blocks.VINE.getStateFromMeta(meta));
    }

    @Override
    public void cocoa(int x, int y, int z, int meta) {
        tree.setBlockAndNotifyAdequately(world, new BlockPos(x, y, z), Blocks.COCOA.getStateFromMeta(meta));
    }

    @Override
    public int[] cocoaSides() {
        return new int[] {2, 3, 0, 1}; // EnumFacing.Plane.HORIZONTAL: north, east, south, west
    }
}
