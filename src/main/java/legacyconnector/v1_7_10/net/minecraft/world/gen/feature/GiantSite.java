package legacyconnector.v1_7_10.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylebeep.legacyconnector.core.worldgen.OldGiantTrees;

/** The place of an old 2x2 pine or jungle tree, asked through the generator's own methods (not a legacy class). */
class GiantSite implements OldGiantTrees.LeafySite {
    private final WorldGenHugeTrees tree;
    private final World world;
    private final Random random;

    GiantSite(WorldGenHugeTrees tree, World world, Random random) {
        this.tree = tree;
        this.world = world;
        this.random = random;
    }

    @Override
    public boolean airOrLeaves(int x, int y, int z) {
        return LegacyFeatures.airOrLeaves(world, x, y, z);
    }

    @Override
    public boolean isAir(int x, int y, int z) {
        return world.isAirBlock(x, y, z);
    }

    @Override
    public void log(int x, int y, int z) {
        tree.setBlockAndNotifyAdequately(world, x, y, z, Blocks.log, tree.woodMetadata);
    }

    @Override
    public void vine(int x, int y, int z, int meta) {
        tree.setBlockAndNotifyAdequately(world, x, y, z, Blocks.vine, meta);
    }

    @Override
    public void leaf(int x, int y, int z) {
        var block = world.getBlock(x, y, z);
        if (block == null || block.canBeReplacedByLeaves(world, x, y, z)) tree.setBlockAndNotifyAdequately(world, x, y, z, Blocks.leaves, tree.leavesMetadata);
    }

    @Override
    public void disc(int x, int y, int z, int width) {
        tree.func_150535_a(world, x, y, z, width, random);
    }

    @Override
    public void clump(int x, int y, int z, int width) {
        tree.func_150534_b(world, x, y, z, width, random);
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
