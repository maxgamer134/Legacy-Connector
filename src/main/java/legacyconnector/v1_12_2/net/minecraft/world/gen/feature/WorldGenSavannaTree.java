package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.kylebeep.legacyconnector.core.worldgen.OldForkedTrees;

/** 1.12.2's acacia, by 1.12.2's algorithm. */
public class WorldGenSavannaTree extends WorldGenAbstractTree {
    public WorldGenSavannaTree(boolean notify) {
        super(notify);
    }

    @Override
    public boolean generate(World worldIn, Random rand, BlockPos position) {
        return OldForkedTrees.acacia(new ForkedSite(this, worldIn, false), rand, position.getX(), position.getY(), position.getZ(), true,
                worldIn.mcc$buildBottom(), worldIn.mcc$buildTop(), worldIn.getHeight());
    }
}
