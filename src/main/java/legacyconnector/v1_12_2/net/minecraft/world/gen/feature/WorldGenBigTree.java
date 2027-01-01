package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.BlockLeaves;
import legacyconnector.v1_12_2.net.minecraft.block.BlockLog;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2's big oak, branch by branch as 1.12.2 grew it. */
public class WorldGenBigTree extends WorldGenAbstractTree {
    private static final double BRANCH_SLOPE = 0.381D;

    private Random rand;
    private World world;
    private BlockPos basePos = BlockPos.ORIGIN;
    private int heightLimit;
    private int height;
    private int leafDistanceLimit = 4;
    private List<Node> foliage;

    /** The foot of a cluster of leaves and the height its branch leaves the trunk at. */
    private record Node(BlockPos pos, int branchBase) {}

    public WorldGenBigTree(boolean notify) {
        super(notify);
    }

    /** A tree grown from a sapling has more leaves. */
    public void setDecorationDefaults() {
        leafDistanceLimit = 5;
    }

    @Override
    public boolean generate(World worldIn, Random rand, BlockPos position) {
        if (org.kylebeep.legacyconnector.api.internal.GeneratorAnswers.answered() && worldIn != null && position != null && mcc$canSustain(worldIn, position.down())) {
            Boolean answered = org.kylebeep.legacyconnector.api.internal.GeneratorAnswers.oak1122(this, worldIn, rand, position, pos -> isReplaceable(worldIn, pos), pos -> mcc$airOrLeaves(worldIn, pos),
                    (pos, state) -> mcc$setModern(worldIn, pos, state));
            if (answered != null) return answered;
        }
        return grow(worldIn, rand, position);
    }

    /** One tree at a time: a generator's chunks may be made on several threads. */
    private synchronized boolean grow(World worldIn, Random rand, BlockPos position) {
        this.world = worldIn;
        this.basePos = position;
        this.rand = new Random(rand.nextLong());
        if (heightLimit == 0) heightLimit = 5 + this.rand.nextInt(12);
        try {
            if (!validLocation()) return false;
            chooseFoliage();
            for (Node node : foliage) {
                for (int i = 0; i < leafDistanceLimit; ++i) crossSection(node.pos.up(i), i != 0 && i != leafDistanceLimit - 1 ? 3.0F : 2.0F);
            }
            limb(basePos, basePos.up(height));
            for (Node node : foliage) {
                BlockPos base = new BlockPos(basePos.getX(), node.branchBase, basePos.getZ());
                if (!base.equals(node.pos) && node.branchBase - basePos.getY() >= heightLimit * 0.2D) limb(base, node.pos);
            }
            return true;
        } finally {
            this.world = null;
        }
    }

    private boolean validLocation() {
        if (!mcc$canSustain(world, basePos.down())) return false;
        int free = checkBlockLine(basePos, basePos.up(heightLimit - 1));
        if (free == -1) return true;
        if (free < 6) return false;
        heightLimit = free;
        return true;
    }

    private void chooseFoliage() {
        height = (int) (heightLimit * 0.618D);
        if (height >= heightLimit) height = heightLimit - 1;
        int perLayer = Math.max(1, (int) (1.382D + Math.pow(heightLimit / 13.0D, 2.0D)));
        int top = basePos.getY() + height;
        int layer = heightLimit - leafDistanceLimit;
        foliage = new ArrayList<>();
        foliage.add(new Node(basePos.up(layer), top));
        for (; layer >= 0; --layer) {
            float size = layerSize(layer);
            if (size < 0.0F) continue;
            for (int i = 0; i < perLayer; ++i) {
                double reach = size * (rand.nextFloat() + 0.328D);
                double angle = rand.nextFloat() * 2.0F * Math.PI;
                BlockPos leaves = basePos.add(reach * Math.sin(angle) + 0.5D, layer - 1, reach * Math.cos(angle) + 0.5D);
                if (checkBlockLine(leaves, leaves.up(leafDistanceLimit)) != -1) continue;
                int dx = basePos.getX() - leaves.getX();
                int dz = basePos.getZ() - leaves.getZ();
                double branch = leaves.getY() - Math.sqrt(dx * dx + dz * dz) * BRANCH_SLOPE;
                BlockPos base = new BlockPos(basePos.getX(), branch > top ? top : (int) branch, basePos.getZ());
                if (checkBlockLine(base, leaves) == -1) foliage.add(new Node(leaves, base.getY()));
            }
        }
    }

    private float layerSize(int y) {
        if (y < heightLimit * 0.3F) return -1.0F;
        float half = heightLimit / 2.0F;
        float off = half - y;
        if (off == 0.0F) return half * 0.5F;
        if (Math.abs(off) >= half) return 0.0F;
        return (float) Math.sqrt(half * half - off * off) * 0.5F;
    }

    private void crossSection(BlockPos pos, float size) {
        IBlockState leaves = Blocks.LEAVES.getDefaultState().withProperty(BlockLeaves.CHECK_DECAY, false);
        int i = (int) (size + 0.618D);
        for (int x = -i; x <= i; ++x) {
            for (int z = -i; z <= i; ++z) {
                if (Math.pow(Math.abs(x) + 0.5D, 2.0D) + Math.pow(Math.abs(z) + 0.5D, 2.0D) > size * size) continue;
                BlockPos at = pos.add(x, 0, z);
                IBlockState there = world.getBlockState(at);
                Block block = there.getBlock();
                if (block.isAir(there, world, at) || block.isLeaves(there, world, at)) setBlockAndNotifyAdequately(world, at, leaves);
            }
        }
    }

    private void limb(BlockPos from, BlockPos to) {
        BlockPos way = to.add(-from.getX(), -from.getY(), -from.getZ());
        int steps = greatest(way);
        float x = (float) way.getX() / steps;
        float y = (float) way.getY() / steps;
        float z = (float) way.getZ() / steps;
        for (int i = 0; i <= steps; ++i) {
            BlockPos at = from.add(0.5F + i * x, 0.5F + i * y, 0.5F + i * z);
            setBlockAndNotifyAdequately(world, at, Blocks.LOG.getDefaultState().withProperty(BlockLog.LOG_AXIS, axis(from, at)));
        }
    }

    private static int greatest(BlockPos way) {
        return Math.max(Math.abs(way.getX()), Math.max(Math.abs(way.getY()), Math.abs(way.getZ())));
    }

    private static BlockLog.EnumAxis axis(BlockPos from, BlockPos to) {
        int x = Math.abs(to.getX() - from.getX());
        int z = Math.abs(to.getZ() - from.getZ());
        int most = Math.max(x, z);
        return most <= 0 ? BlockLog.EnumAxis.Y : x == most ? BlockLog.EnumAxis.X : BlockLog.EnumAxis.Z;
    }

    /** How far the line is free, or -1 when all of it is. */
    private int checkBlockLine(BlockPos from, BlockPos to) {
        BlockPos way = to.add(-from.getX(), -from.getY(), -from.getZ());
        int steps = greatest(way);
        if (steps == 0) return -1;
        float x = (float) way.getX() / steps;
        float y = (float) way.getY() / steps;
        float z = (float) way.getZ() / steps;
        for (int i = 0; i <= steps; ++i) {
            if (!isReplaceable(world, from.add(0.5F + i * x, 0.5F + i * y, 0.5F + i * z))) return i;
        }
        return -1;
    }
}
