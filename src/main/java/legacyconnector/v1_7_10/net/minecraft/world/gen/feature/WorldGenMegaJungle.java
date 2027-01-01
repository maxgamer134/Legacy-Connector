package legacyconnector.v1_7_10.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylebeep.legacyconnector.core.worldgen.OldGiantTrees;

/** The 2x2 jungle tree: a vine-covered trunk with side branches ending in leaf clumps and a crown of leaf discs. */
public class WorldGenMegaJungle extends WorldGenHugeTrees {
    public WorldGenMegaJungle(boolean notify, int baseHeight, int extraHeight, int woodMeta, int leavesMeta) {
        super(notify, baseHeight, extraHeight, woodMeta, leavesMeta);
    }

    @Override
    public boolean generate(World world, Random random, int x, int y, int z) {
        int height = func_150533_a(random);
        if (!func_150537_a(world, random, x, y, z, height)) return false;
        return OldGiantTrees.jungle(new GiantSite(this, world, random), random, x, y, z, height);
    }
}
