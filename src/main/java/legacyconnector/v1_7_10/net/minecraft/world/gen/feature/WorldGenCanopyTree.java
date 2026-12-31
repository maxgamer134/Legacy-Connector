package legacyconnector.v1_7_10.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylebeep.legacyconnector.core.worldgen.OldForkedTrees;

/** The 2x2 dark oak of roofed forests, by 1.7.10's algorithm. */
public class WorldGenCanopyTree extends WorldGenAbstractTree {
    public WorldGenCanopyTree(boolean notify) {
        super(notify);
    }

    @Override
    public boolean generate(World world, Random random, int x, int y, int z) {
        int top = world.mcc$buildTop();
        return OldForkedTrees.darkOak(new ForkedSite(this, world, 1), random, x, y, z, false, world.mcc$buildBottom(), top, top);
    }
}
