package legacyconnector.v1_7_10.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylebeep.legacyconnector.core.worldgen.OldForestTrees;

/** 1.7.10's cone-shaped spruce: the same shape from the same random numbers. */
public class WorldGenTaiga2 extends WorldGenAbstractTree {
    public WorldGenTaiga2(boolean notify) {
        super(notify);
    }

    @Override
    public boolean generate(World world, Random random, int x, int y, int z) {
        return OldForestTrees.spruce(TreeSite.replacing(this, world, 1), random, x, y, z, 256);
    }
}
