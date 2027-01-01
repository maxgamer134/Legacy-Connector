package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.kylebeep.legacyconnector.core.worldgen.OldForkedTrees;

/** 1.12.2's dark oak, by 1.12.2's algorithm. */
public class WorldGenCanopyTree extends WorldGenAbstractTree {
    public WorldGenCanopyTree(boolean notify) {
        super(notify);
    }

    @Override
    public boolean generate(World worldIn, Random rand, BlockPos position) {
        return OldForkedTrees.darkOak(new ForkedSite(this, worldIn, true), rand, position.getX(), position.getY(), position.getZ(), true,
                worldIn.mcc$buildBottom(), worldIn.mcc$buildTop(), worldIn.getHeight());
    }
}
