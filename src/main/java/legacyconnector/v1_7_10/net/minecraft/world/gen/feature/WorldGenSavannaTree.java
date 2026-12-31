package legacyconnector.v1_7_10.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylebeep.legacyconnector.core.worldgen.OldForkedTrees;

/** The forked acacia of savannas, by 1.7.10's algorithm. */
public class WorldGenSavannaTree extends WorldGenAbstractTree {
    public WorldGenSavannaTree(boolean notify) {
        super(notify);
    }

    @Override
    public boolean generate(World world, Random random, int x, int y, int z) {
        int top = world.mcc$buildTop();
        return OldForkedTrees.acacia(new ForkedSite(this, world, 0), random, x, y, z, false, world.mcc$buildBottom(), top, top);
    }
}
