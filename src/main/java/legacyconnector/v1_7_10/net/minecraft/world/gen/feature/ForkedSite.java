package legacyconnector.v1_7_10.net.minecraft.world.gen.feature;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylebeep.legacyconnector.core.worldgen.OldForkedTrees;

/** The place of an old acacia or dark oak, asked through the generator's own methods (not a legacy class). */
class ForkedSite implements OldForkedTrees.Site {
    private final WorldGenAbstractTree tree;
    private final World world;
    /** The metadata of {@code log2} and {@code leaves2}: 0 acacia, 1 dark oak. */
    private final int meta;

    ForkedSite(WorldGenAbstractTree tree, World world, int meta) {
        this.tree = tree;
        this.world = world;
        this.meta = meta;
    }

    @Override
    public boolean room(int x, int y, int z) {
        return tree.isReplaceable(world, x, y, z);
    }

    @Override
    public boolean soil(int x, int y, int z) {
        return LegacyFeatures.sustainsTree(world, x, y, z);
    }

    @Override
    public void grew(int x, int y, int z, int trunkX, int trunkZ) {
        LegacyFeatures.plantGrew(world, x, y, z, trunkX, y + 1, trunkZ);
    }

    @Override
    public boolean air(int x, int y, int z) {
        Block block = world.getBlock(x, y, z);
        return block == null || block.isAir(world, x, y, z);
    }

    @Override
    public boolean airOrLeaves(int x, int y, int z) {
        return LegacyFeatures.airOrLeaves(world, x, y, z);
    }

    @Override
    public void log(int x, int y, int z) {
        tree.setBlockAndNotifyAdequately(world, x, y, z, Blocks.log2, meta);
    }

    @Override
    public void leaves(int x, int y, int z) {
        tree.setBlockAndNotifyAdequately(world, x, y, z, Blocks.leaves2, meta);
    }
}
