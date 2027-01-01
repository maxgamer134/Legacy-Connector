package legacyconnector.v1_7_10.net.minecraft.world.gen.feature;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** Big oak, by 1.7.10's algorithm, with its one height per generator: drawn for the first tree, and lower from then on when a tree had less room. */
public class WorldGenBigTree extends WorldGenAbstractTree {
    private int mcc$tallest = 12;
    private int mcc$leaves = 4;
    private double mcc$width = 1.0D;
    private double mcc$density = 1.0D;
    /** 1.7.10's {@code heightLimit}: 0 until the first tree. */
    private int mcc$limit;

    public WorldGenBigTree(boolean notify) {
        super(notify);
    }

    @Override
    public void setScale(double height, double width, double density) {
        mcc$tallest = (int) (height * 12.0D);
        if (height > 0.5D) mcc$leaves = 5;
        mcc$width = width;
        mcc$density = density;
    }

    @Override
    public boolean generate(World world, Random random, int x, int y, int z) {
        if (org.kylebeep.legacyconnector.api.internal.GeneratorAnswers.answered() && mcc$tallest == 12 && mcc$width == 1.0D && mcc$density == 1.0D && LegacyFeatures.sustainsTree(world, x, y - 1, z)) {
            Boolean answered = org.kylebeep.legacyconnector.api.internal.GeneratorAnswers.oak1710(this, world, random, x, y, z, (wx, wy, wz) -> isReplaceable(world, wx, wy, wz),
                    (wx, wy, wz, block, meta) -> setBlockAndNotifyAdequately(world, wx, wy, wz, block, meta));
            if (answered != null) return answered;
        }
        // as 1.7.10: one number of the mod's random, also when the tree finds no place; the shape comes from a random of the tree's own
        Random own = new Random(random.nextLong());
        synchronized (this) { // chunks are made on several threads
            return new Tree(world, own, x, y, z).grow();
        }
    }

    /** One tree: a trunk, clusters of leaves around it and a branch to each. */
    private final class Tree {
        private final World world;
        private final Random rand;
        private final int x, y, z;
        private int limit;

        Tree(World world, Random rand, int x, int y, int z) {
            this.world = world;
            this.rand = rand;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        boolean grow() {
            if (mcc$limit == 0) mcc$limit = 5 + rand.nextInt(mcc$tallest);
            limit = mcc$limit;
            if (!LegacyFeatures.sustainsTree(world, x, y - 1, z)) return false;
            int free = blocked(new int[] {x, y, z}, new int[] {x, y + limit - 1, z});
            if (free != -1) {
                if (free < 6) return false;
                limit = mcc$limit = free;
            }
            int height = (int) (limit * 0.618D);
            if (height >= limit) height = limit - 1;
            List<int[]> clusters = clusters(y + height);
            for (int[] c : clusters) {
                for (int i = 0; i < mcc$leaves; i++) disc(c[0], c[1] + i, c[2], i == 0 || i == mcc$leaves - 1 ? 2.0F : 3.0F);
            }
            limb(new int[] {x, y, z}, new int[] {x, y + height, z});
            for (int[] c : clusters) {
                if (c[3] - y >= limit * 0.2D) limb(new int[] {x, c[3], z}, new int[] {c[0], c[1], c[2]});
            }
            return true;
        }

        /** The clusters: where each begins, and the height its branch leaves the trunk at. */
        private List<int[]> clusters(int top) {
            int perLayer = Math.max(1, (int) (1.382D + Math.pow(mcc$density * limit / 13.0D, 2.0D)));
            List<int[]> out = new ArrayList<>();
            int layer = limit - mcc$leaves;
            out.add(new int[] {x, y + layer, z, top});
            for (; layer >= 0; layer--) {
                float size = layerSize(layer);
                if (size < 0.0F) continue;
                int at = y + layer - 1;
                for (int i = 0; i < perLayer; i++) {
                    double reach = mcc$width * size * (rand.nextFloat() + 0.328D);
                    double angle = rand.nextFloat() * 2.0D * Math.PI;
                    int[] from = {MathHelper.floor_double(reach * Math.sin(angle) + x + 0.5D), at, MathHelper.floor_double(reach * Math.cos(angle) + z + 0.5D)};
                    if (blocked(from, new int[] {from[0], at + mcc$leaves, from[2]}) != -1) continue;
                    double drop = Math.sqrt(Math.pow(Math.abs(x - from[0]), 2.0D) + Math.pow(Math.abs(z - from[2]), 2.0D)) * 0.381D;
                    int branch = at - drop > top ? top : (int) (at - drop);
                    if (blocked(new int[] {x, branch, z}, from) == -1) out.add(new int[] {from[0], at, from[2], branch});
                }
            }
            return out;
        }

        private float layerSize(int layer) {
            if (layer < limit * 0.3D) return -1.618F;
            float half = limit / 2.0F;
            float off = half - layer;
            float size = off == 0.0F ? half : Math.abs(off) >= half ? 0.0F : (float) Math.sqrt(Math.pow(Math.abs(half), 2.0D) - Math.pow(Math.abs(off), 2.0D));
            return size * 0.5F;
        }

        private void disc(int cx, int cy, int cz, float size) {
            int r = (int) (size + 0.618D);
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.pow(Math.abs(dx) + 0.5D, 2.0D) + Math.pow(Math.abs(dz) + 0.5D, 2.0D) > size * size) continue;
                    Block there = world.getBlock(cx + dx, cy, cz + dz);
                    if (there.isAir(world, cx + dx, cy, cz + dz) || there.isLeaves(world, cx + dx, cy, cz + dz)) {
                        setBlockAndNotifyAdequately(world, cx + dx, cy, cz + dz, Blocks.leaves, 0);
                    }
                }
            }
        }

        /** Logs from one end to the other, lying along the longer way they go sideways. */
        private void limb(int[] from, int[] to) {
            int axis = longest(from, to);
            int length = to[axis] - from[axis];
            for (int i = 0; length != 0 && i != length + Integer.signum(length); i += Integer.signum(length)) {
                int[] at = new int[3];
                for (int a = 0; a < 3; a++) at[a] = a == axis ? from[a] + i : MathHelper.floor_double(from[a] + i * ((double) (to[a] - from[a]) / length) + 0.5D);
                int dx = Math.abs(at[0] - from[0]), dz = Math.abs(at[2] - from[2]);
                int most = Math.max(dx, dz);
                setBlockAndNotifyAdequately(world, at[0], at[1], at[2], Blocks.log, most == 0 ? 0 : dx == most ? 4 : 8);
            }
        }

        /** How far the line is free, or -1 when nothing is in its way. */
        private int blocked(int[] from, int[] to) {
            int axis = longest(from, to);
            int length = to[axis] - from[axis];
            for (int i = 0; length != 0 && i != length + Integer.signum(length); i += Integer.signum(length)) {
                int[] at = new int[3];
                for (int a = 0; a < 3; a++) at[a] = a == axis ? from[a] + i : MathHelper.floor_double(from[a] + i * ((double) (to[a] - from[a]) / length));
                if (!isReplaceable(world, at[0], at[1], at[2])) return Math.abs(i);
            }
            return -1;
        }

        private static int longest(int[] from, int[] to) {
            int axis = 0;
            for (int a = 1; a < 3; a++) if (Math.abs(to[a] - from[a]) > Math.abs(to[axis] - from[axis])) axis = a;
            return axis;
        }
    }
}
