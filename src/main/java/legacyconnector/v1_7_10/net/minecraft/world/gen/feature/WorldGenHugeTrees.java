package legacyconnector.v1_7_10.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylebeep.legacyconnector.core.worldgen.OldGiantTrees;

/**
 * Base of the 2x2 trees (mega jungle and mega pine): the trunk height roll, the room and soil check, and the leaf discs mods build
 * their own big trees from.
 */
public class WorldGenHugeTrees extends WorldGenAbstractTree {
    private final boolean notifyBlocks;
    protected final int baseHeight;
    protected final int woodMetadata;
    protected final int leavesMetadata;
    /** The random extra trunk height (0..n-1 added to the base). */
    protected int field_150538_d;

    /** 1.6.4's constructor: base height plus 0..2, no extra. */
    public WorldGenHugeTrees(boolean notify, int baseHeight, int woodMeta, int leavesMeta) {
        this(notify, baseHeight, 0, woodMeta, leavesMeta);
    }

    public WorldGenHugeTrees(boolean notify, int baseHeight, int extraHeight, int woodMeta, int leavesMeta) {
        super(notify);
        this.notifyBlocks = notify;
        this.baseHeight = baseHeight;
        this.field_150538_d = extraHeight;
        this.woodMetadata = woodMeta;
        this.leavesMetadata = leavesMeta;
    }

    /**
     * 1.4.7 to 1.6.4 had one concrete class, the giant jungle tree, which mods make themselves ({@code new WorldGenHugeTrees(false, 10, 3, 3)}); 1.7.10 made
     * it this abstract base and gave {@link WorldGenMegaJungle} another tree. So this is the older versions' tree, with the numbers they drew, and only
     * their mods get here.
     */
    @Override
    public boolean generate(World world, Random random, int x, int y, int z) {
        int height = random.nextInt(3) + baseHeight;
        if (!room(world, x, y, z, height, true) || !LegacyFeatures.sustainsTree(world, x, y - 1, z)) return false;
        for (int i = 0; i < 4; i++) {
            int sx = x + (i & 1), sz = z + (i >> 1);
            // farmland under a tree became dirt in 1.7.10 only
            if (world.getBlock(sx, y - 1, sz) != Blocks.farmland) LegacyFeatures.plantGrew(world, sx, y - 1, sz, x, y, z);
        }
        return OldGiantTrees.jungle164(new GiantSite(this, world, random), random, x, y, z, height);
    }

    /** What the older versions let a giant tree grow through: not vines, which 1.7.10 added. */
    private static boolean oldRoom(World world, int x, int y, int z) {
        Block block = world.getBlock(x, y, z);
        return block == null || block == Blocks.air || block.mcc$vanilla != null && block.isAir(world, x, y, z) || block.isLeaves(world, x, y, z)
                || block.isWood(world, x, y, z) || block == Blocks.grass || block == Blocks.dirt || block == Blocks.sapling;
    }

    /** The height of one tree: base + 0..2 + the random extra. */
    protected int func_150533_a(Random random) {
        int h = random.nextInt(3) + baseHeight;
        if (field_150538_d > 1) h += random.nextInt(field_150538_d);
        return h;
    }

    /** Whether the column around the 2x2 trunk is free up to the top. */
    private boolean func_150536_b(World world, Random random, int x, int y, int z, int height) {
        return room(world, x, y, z, height, false);
    }

    private boolean room(World world, int x, int y, int z, int height, boolean old) {
        int bottom = world.mcc$buildBottom(), top = world.mcc$buildTop();
        if (y < bottom + 1 || y + height + 1 > top) return false;
        for (int ly = y; ly <= y + 1 + height; ly++) {
            int r = ly == y ? 1 : 2;
            if (ly >= y + 1 + height - 2) r = 2;
            for (int lx = x - r; lx <= x + r; lx++) {
                for (int lz = z - r; lz <= z + r; lz++) {
                    if (ly < bottom || ly >= top || !(old ? oldRoom(world, lx, ly, lz) : isReplaceable(world, lx, ly, lz))) return false;
                }
            }
        }
        return true;
    }

    /** Whether the four soil blocks hold a tree; if so they are told a tree grew on them. */
    private boolean func_150532_c(World world, Random random, int x, int y, int z) {
        if (!LegacyFeatures.sustainsTree(world, x, y - 1, z) || y < world.mcc$buildBottom() + 2) return false;
        LegacyFeatures.plantGrew(world, x, y - 1, z, x, y, z);
        LegacyFeatures.plantGrew(world, x + 1, y - 1, z, x, y, z);
        LegacyFeatures.plantGrew(world, x, y - 1, z + 1, x, y, z);
        LegacyFeatures.plantGrew(world, x + 1, y - 1, z + 1, x, y, z);
        return true;
    }

    /** Room and soil for a tree of the height at the position. */
    protected boolean func_150537_a(World world, Random random, int x, int y, int z, int height) {
        return func_150536_b(world, random, x, y, z, height) && func_150532_c(world, random, x, y, z);
    }

    /** A leaf disc around a 2x2 trunk (centred between the four logs). */
    protected void func_150535_a(World world, int x, int y, int z, int radius, Random random) {
        int r2 = radius * radius;
        for (int lx = x - radius; lx <= x + radius + 1; lx++) {
            int dx = lx - x;
            for (int lz = z - radius; lz <= z + radius + 1; lz++) {
                int dz = lz - z;
                int ex = dx - 1;
                int ez = dz - 1;
                if (dx * dx + dz * dz <= r2 || ex * ex + ez * ez <= r2 || dx * dx + ez * ez <= r2 || ex * ex + dz * dz <= r2) {
                    if (LegacyFeatures.airOrLeaves(world, lx, y, lz)) setBlockAndNotifyAdequately(world, lx, y, lz, Blocks.leaves, leavesMetadata);
                }
            }
        }
    }

    /** A leaf disc around one log. */
    protected void func_150534_b(World world, int x, int y, int z, int radius, Random random) {
        int r2 = radius * radius;
        for (int lx = x - radius; lx <= x + radius; lx++) {
            int dx = lx - x;
            for (int lz = z - radius; lz <= z + radius; lz++) {
                int dz = lz - z;
                if (dx * dx + dz * dz <= r2 && LegacyFeatures.airOrLeaves(world, lx, y, lz)) {
                    setBlockAndNotifyAdequately(world, lx, y, lz, Blocks.leaves, leavesMetadata);
                }
            }
        }
    }
}
