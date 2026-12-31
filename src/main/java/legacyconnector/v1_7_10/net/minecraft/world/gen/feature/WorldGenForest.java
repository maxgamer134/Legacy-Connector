package legacyconnector.v1_7_10.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylebeep.legacyconnector.core.worldgen.OldSmallTree;

/** A birch tree (the tall variety of birch forests with {@code superBirch}): the same shape from the same random numbers. */
public class WorldGenForest extends WorldGenAbstractTree {
    private final boolean field_150531_a;

    /** 1.6.4's constructor: an ordinary birch. */
    public WorldGenForest(boolean notify) {
        this(notify, false);
    }

    public WorldGenForest(boolean notify, boolean superBirch) {
        super(notify);
        this.field_150531_a = superBirch;
    }

    @Override
    public boolean generate(World world, Random random, int x, int y, int z) {
        int height = random.nextInt(3) + 5;
        if (field_150531_a) height += random.nextInt(7);
        return OldSmallTree.generate(new TreeSite(this, world, 2, 2), null, random, x, y, z, height, 256);
    }
}
