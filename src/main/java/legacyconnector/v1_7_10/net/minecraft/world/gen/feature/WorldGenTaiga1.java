package legacyconnector.v1_7_10.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylebeep.legacyconnector.core.worldgen.OldForestTrees;

/** 1.7.10's pine (a bare trunk with a small crown): the same shape from the same random numbers. */
public class WorldGenTaiga1 extends WorldGenAbstractTree {
    public WorldGenTaiga1() {
        super(false);
    }

    @Override
    public boolean generate(World world, Random random, int x, int y, int z) {
        return OldForestTrees.pine(TreeSite.replacing(this, world, 1), random, x, y, z);
    }
}
