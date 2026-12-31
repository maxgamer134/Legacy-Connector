package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.kylebeep.legacyconnector.core.worldgen.OldForkedTrees;

/** The place of an old acacia or dark oak, asked through the generator's own methods (not a legacy class). */
class ForkedSite implements OldForkedTrees.Site {
    private final WorldGenAbstractTree tree;
    private final World world;
    private final IBlockState log, leaves;
    /** The dark oak asks {@code canGrowInto} before every log; the acacia does not. */
    private final boolean checked;

    ForkedSite(WorldGenAbstractTree tree, World world, boolean darkOak) {
        this.tree = tree;
        this.world = world;
        this.checked = darkOak;
        int meta = darkOak ? 1 : 0;
        this.log = Blocks.LOG2.getStateFromMeta(meta);
        this.leaves = Blocks.LEAVES2.getStateFromMeta(meta);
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
    public void grew(int x, int y, int z, int trunkX, int trunkZ) {
        tree.mcc$plantGrows(world, new BlockPos(x, y, z), new BlockPos(trunkX, y + 1, trunkZ));
    }

    @Override
    public boolean air(int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        IBlockState state = world.getBlockState(pos);
        return state.getBlock().isAir(state, world, pos);
    }

    @Override
    public boolean airOrLeaves(int x, int y, int z) {
        return tree.mcc$airOrLeaves(world, new BlockPos(x, y, z));
    }

    @Override
    public void log(int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        if (checked && !tree.canGrowInto(world.getBlockState(pos).getBlock())) return;
        tree.setBlockAndNotifyAdequately(world, pos, log);
    }

    @Override
    public void leaves(int x, int y, int z) {
        tree.setBlockAndNotifyAdequately(world, new BlockPos(x, y, z), leaves);
    }
}
