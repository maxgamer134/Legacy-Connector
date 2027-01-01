package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import org.kylebeep.legacyconnector.core.worldgen.OldSmallTree;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2's birch (the tall one with extra height): the same shape from the same random numbers. */
public class WorldGenBirchTree extends WorldGenAbstractTree {
    private boolean useExtraRandomHeight;

    public WorldGenBirchTree(boolean notify, boolean useExtraRandomHeightIn) {
        super(notify);
        this.useExtraRandomHeight = useExtraRandomHeightIn;
    }

    @Override
    public boolean generate(World worldIn, Random rand, BlockPos position) {
        int height = rand.nextInt(3) + 5;
        if (useExtraRandomHeight) height += rand.nextInt(7);
        return OldSmallTree.generate(new TreeSite(this, worldIn, Blocks.LOG.getStateFromMeta(2), Blocks.LEAVES.getStateFromMeta(2)) {
            /** Air only: 1.12.2 asks isAir twice here, where 1.7.10 asked isAir and isLeaves. */
            @Override
            public boolean takesLeaves(int x, int y, int z) {
                BlockPos pos = new BlockPos(x, y, z);
                IBlockState state = worldIn.getBlockState(pos);
                return state.getBlock().isAir(state, worldIn, pos);
            }
        }, null, rand, position.getX(), position.getY(), position.getZ(), height, worldIn.getHeight());
    }
}
