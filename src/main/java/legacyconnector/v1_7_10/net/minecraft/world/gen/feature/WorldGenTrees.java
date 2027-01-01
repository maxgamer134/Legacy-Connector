package legacyconnector.v1_7_10.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylebeep.legacyconnector.core.worldgen.OldSmallTree;

/** 1.7.10's small oak (or jungle, with vines and cocoa) tree: the same shape from the same random numbers. */
public class WorldGenTrees extends WorldGenAbstractTree {
    /** Not 1.7.10's; kept because a member of this class may not disappear. */
    private final boolean jungle;
    private final int minTreeHeight;
    private final boolean vinesGrow;
    private final int metaWood;
    private final int metaLeaves;

    public WorldGenTrees(boolean notify) {
        this(notify, 4, 0, 0, false);
    }

    public WorldGenTrees(boolean notify, int minHeight, int woodMeta, int leavesMeta, boolean vines) {
        super(notify);
        this.jungle = woodMeta == 3;
        this.minTreeHeight = minHeight;
        this.metaWood = woodMeta;
        this.metaLeaves = leavesMeta;
        this.vinesGrow = vines;
    }

    @Override
    public boolean generate(World world, Random random, int x, int y, int z) {
        int height = random.nextInt(3) + minTreeHeight;
        TreeSite site = new TreeSite(this, world, metaWood, metaLeaves);
        return OldSmallTree.generate(site, vinesGrow ? site : null, random, x, y, z, height, 256);
    }
}
