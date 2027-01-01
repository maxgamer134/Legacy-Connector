package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.kylebeep.legacyconnector.core.worldgen.OldForestTrees;

/** 1.12.2's spruce: the same shape from the same random numbers. */
public class WorldGenTaiga2 extends WorldGenAbstractTree {
    public WorldGenTaiga2(boolean notify) {
        super(notify);
    }

    @Override
    public boolean generate(World worldIn, Random rand, BlockPos position) {
        return OldForestTrees.spruce(new TreeSite(this, worldIn, Blocks.LOG.getStateFromMeta(1), Blocks.LEAVES.getStateFromMeta(1)), rand, position.getX(), position.getY(), position.getZ(), worldIn.getHeight());
    }
}
