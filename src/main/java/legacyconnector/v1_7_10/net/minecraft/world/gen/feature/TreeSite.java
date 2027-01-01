package legacyconnector.v1_7_10.net.minecraft.world.gen.feature;

import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylebeep.legacyconnector.core.worldgen.OldSmallTree;

/** The place of an old tree, asked through the generator's own methods (not a legacy class). */
class TreeSite implements OldSmallTree.Site, OldSmallTree.Vines {
    private final WorldGenAbstractTree tree;
    private final World world;
    private final int wood, leaves;

    TreeSite(WorldGenAbstractTree tree, World world, int woodMeta, int leavesMeta) {
        this.tree = tree;
        this.world = world;
        this.wood = woodMeta;
        this.leaves = leavesMeta;
    }

    /** For the trees that ask a block whether leaves may replace it (canBeReplacedByLeaves). */
    static TreeSite replacing(WorldGenAbstractTree tree, World world, int meta) {
        return new TreeSite(tree, world, meta, meta) {
            @Override
            public boolean takesLeaves(int x, int y, int z) {
                return world.getBlock(x, y, z).canBeReplacedByLeaves(world, x, y, z);
            }
        };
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
    public void grew(int x, int y, int z) {
        LegacyFeatures.plantGrew(world, x, y, z, x, y + 1, z);
    }

    @Override
    public boolean takesLeaves(int x, int y, int z) {
        return LegacyFeatures.airOrLeaves(world, x, y, z);
    }

    @Override
    public boolean takesWood(int x, int y, int z) {
        return LegacyFeatures.airOrLeaves(world, x, y, z);
    }

    @Override
    public void leaves(int x, int y, int z) {
        tree.setBlockAndNotifyAdequately(world, x, y, z, Blocks.leaves, leaves);
    }

    @Override
    public void wood(int x, int y, int z) {
        tree.setBlockAndNotifyAdequately(world, x, y, z, Blocks.log, wood);
    }

    @Override
    public boolean isAir(int x, int y, int z) {
        return world.isAirBlock(x, y, z);
    }

    @Override
    public boolean isLeaves(int x, int y, int z) {
        var block = world.getBlock(x, y, z);
        return block != null && block.isLeaves(world, x, y, z);
    }

    @Override
    public void vine(int x, int y, int z, int meta) {
        tree.setBlockAndNotifyAdequately(world, x, y, z, Blocks.vine, meta);
    }

    @Override
    public void cocoa(int x, int y, int z, int meta) {
        tree.setBlockAndNotifyAdequately(world, x, y, z, Blocks.cocoa, meta);
    }

    @Override
    public int[] cocoaSides() {
        return new int[] {0, 1, 2, 3}; // south, west, north, east
    }
}
