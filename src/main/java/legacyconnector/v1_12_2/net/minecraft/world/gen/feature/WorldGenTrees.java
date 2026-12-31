package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import org.kylebeep.legacyconnector.core.worldgen.OldSmallTree;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/**
 * 1.12.2's small tree (the same shape from the same random numbers), with the mod's own wood and leaves when given; the default
 * is an oak. Trees made with vines also get the vines and cocoa of 1.12.2.
 */
public class WorldGenTrees extends WorldGenAbstractTree {
    private final int minTreeHeight;
    private final boolean vinesGrow;
    private final IBlockState metaWood;
    private final IBlockState metaLeaves;

    public WorldGenTrees(boolean notify) {
        this(notify, 4, null, null, false);
    }

    public WorldGenTrees(boolean notify, int minTreeHeightIn, IBlockState woodMeta, IBlockState leavesMeta, boolean growVines) {
        super(notify);
        this.minTreeHeight = minTreeHeightIn;
        this.metaWood = woodMeta;
        this.metaLeaves = leavesMeta;
        this.vinesGrow = growVines;
    }

    private boolean openForLeaves(World world, BlockPos pos) {
        if (mcc$airOrLeaves(world, pos)) return true;
        var b = mcc$modernAt(world, pos).getBlock();
        if (b instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block) {
            return world.getBlockState(pos).getMaterial() == legacyconnector.v1_12_2.net.minecraft.block.material.Material.VINE;
        }
        // the blocks of 1.12.2's material "vine"
        return b instanceof net.minecraft.world.level.block.VineBlock || b instanceof net.minecraft.world.level.block.TallGrassBlock
                || b instanceof net.minecraft.world.level.block.DeadBushBlock || b instanceof net.minecraft.world.level.block.DoublePlantBlock;
    }

    @Override
    public boolean generate(World worldIn, Random rand, BlockPos position) {
        int height = rand.nextInt(3) + minTreeHeight;
        IBlockState wood = metaWood != null ? metaWood : Blocks.LOG.getStateFromMeta(0), leaf = metaLeaves != null ? metaLeaves : Blocks.LEAVES.getStateFromMeta(0);
        TreeSite site = new TreeSite(this, worldIn, wood, leaf) {
            @Override
            public boolean takesLeaves(int x, int y, int z) {
                return openForLeaves(worldIn, new BlockPos(x, y, z));
            }

            @Override
            public boolean takesWood(int x, int y, int z) {
                return openForLeaves(worldIn, new BlockPos(x, y, z));
            }
        };
        return OldSmallTree.generate(site, vinesGrow ? site : null, rand, position.getX(), position.getY(), position.getZ(), height, worldIn.getHeight());
    }
}
