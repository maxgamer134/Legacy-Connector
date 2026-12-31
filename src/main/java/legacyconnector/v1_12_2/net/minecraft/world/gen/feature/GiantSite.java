package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.kylebeep.legacyconnector.core.worldgen.OldGiantTrees;

/** The place of an old 2x2 pine or jungle tree, asked through the generator's own methods (not a legacy class). */
class GiantSite implements OldGiantTrees.Site {
    private final WorldGenHugeTrees tree;
    private final World world;

    GiantSite(WorldGenHugeTrees tree, World world) {
        this.tree = tree;
        this.world = world;
    }

    @Override
    public boolean airOrLeaves(int x, int y, int z) {
        return tree.mcc$airOrLeaves(world, new BlockPos(x, y, z));
    }

    @Override
    public boolean isAir(int x, int y, int z) {
        return world.isAirBlock(new BlockPos(x, y, z));
    }

    @Override
    public void log(int x, int y, int z) {
        tree.setBlockAndNotifyAdequately(world, new BlockPos(x, y, z), tree.woodMetadata);
    }

    @Override
    public void vine(int x, int y, int z, int meta) {
        tree.setBlockAndNotifyAdequately(world, new BlockPos(x, y, z), Blocks.VINE.getStateFromMeta(meta));
    }

    @Override
    public void disc(int x, int y, int z, int width) {
        tree.growLeavesLayerStrict(world, new BlockPos(x, y, z), width);
    }

    @Override
    public void clump(int x, int y, int z, int width) {
        tree.growLeavesLayer(world, new BlockPos(x, y, z), width);
    }

    @Override
    public float sin(float angle) {
        return MathHelper.sin(angle);
    }

    @Override
    public float cos(float angle) {
        return MathHelper.cos(angle);
    }
}
