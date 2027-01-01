package legacyconnector.v1_7_10.net.minecraft.world.gen.feature;

import java.util.Random;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** Vanilla 1.7.10 ore vein generator, ported line for line. */
public class WorldGenMinable extends WorldGenerator {
    private Block field_150519_a;
    private final int numberOfBlocks;
    private Block field_150518_c;
    private int mineableBlockMeta;
    /** Ore and target of a 1.6.4 id constructor, looked up when generating (1.6.4 read {@code blocksList[id]} then). */
    private Supplier<Block> mcc$oreById, mcc$targetById;

    public WorldGenMinable(Block block, int count) {
        this(block, count, Blocks.stone);
    }

    public WorldGenMinable(Block block, int count, Block target) {
        this.field_150519_a = block;
        this.numberOfBlocks = count;
        this.field_150518_c = target;
        // a mod's own ore block that this generator puts into stone is an ore (deepslate twin), whatever its material and render type
        org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.oreGeneratedInStone(block, target);
    }

    public WorldGenMinable(Block block, int meta, int count, Block target) {
        this(block, count, target);
        this.mineableBlockMeta = meta;
    }

    /** 1.6.4: {@code new WorldGenMinable(blockId, count)} (in stone). */
    public WorldGenMinable(int blockId, int count) {
        this(blockId, count, 1);
    }

    /** 1.6.4: {@code new WorldGenMinable(blockId, count, targetId)}. */
    public WorldGenMinable(int blockId, int count, int targetId) {
        this.numberOfBlocks = count;
        this.mcc$oreById = legacyconnector.v1_6_4.net.minecraft.util.Ids.lazyBlock(blockId);
        this.mcc$targetById = legacyconnector.v1_6_4.net.minecraft.util.Ids.lazyBlock(targetId);
        try {
            org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.oreGeneratedInStone(mcc$oreById.get(), mcc$targetById.get());
        } catch (RuntimeException e) {
            // the block is not constructed yet: retried after postInit
            org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.oreGeneratedInStoneLater(mcc$oreById, mcc$targetById);
        }
    }

    /** Forge 1.6.4: {@code new WorldGenMinable(blockId, meta, count, targetId)}. */
    public WorldGenMinable(int blockId, int meta, int count, int targetId) {
        this(blockId, count, targetId);
        this.mineableBlockMeta = meta;
    }

    private void mcc$lookUp() {
        if (field_150519_a == null && mcc$oreById != null) field_150519_a = mcc$oreById.get();
        if (field_150518_c == null && mcc$targetById != null) field_150518_c = mcc$targetById.get();
    }

    /** Whether this makes veins of the block in plain stone. */
    public final boolean mcc$inStone(Block block) {
        mcc$lookUp();
        return field_150519_a == block && mineableBlockMeta == 0 && field_150518_c == Blocks.stone;
    }

    @Override
    public boolean generate(World world, Random rand, int x, int y, int z) {
        Boolean answered = org.kylebeep.legacyconnector.api.internal.GeneratorAnswers.ask1710(org.kylebeep.legacyconnector.api.LegacyGenerators.Kind.ORE, this, world, rand, x, y, z, field_150519_a, mcc$oreById, mineableBlockMeta,
                field_150518_c, mcc$targetById, numberOfBlocks);
        if (answered != null) return answered;
        mcc$lookUp();
        if (field_150519_a == null || field_150518_c == null) return false;
        return org.kylebeep.legacyconnector.core.worldgen.OneCall.vein(x, y, z, () -> field_150518_c == Blocks.stone
                && org.kylebeep.legacyconnector.core.worldgen.OneCall.ore(org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.toModern(field_150519_a, mineableBlockMeta)),
                World::mcc$oneCallShift, () -> mcc$vein(world, rand, x, y, z));
    }

    /** This generator's ore for the part of a vein whose chunk is not read yet. */
    private record Late(Block ore, int meta, Block target) implements org.kylebeep.legacyconnector.core.worldgen.LateVeins.Ore {
        @Override
        public void place(net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos) {
            World world = World.mcc$wrap(level);
            int x = pos.getX(), y = pos.getY(), z = pos.getZ();
            Block existing = world.getBlock(x, y, z);
            if (existing != null && existing.isReplaceableOreGen(world, x, y, z, target)) world.setBlock(x, y, z, ore, meta, 2);
        }

        @Override
        public net.minecraft.nbt.CompoundTag save() {
            var tag = new net.minecraft.nbt.CompoundTag();
            tag.putString("game", "1.7.10");
            tag.putString("block", String.valueOf(Block.blockRegistry.getNameForObject(ore)));
            tag.putInt("meta", meta);
            tag.putString("into", String.valueOf(Block.blockRegistry.getNameForObject(target)));
            return tag;
        }
    }

    /** What {@link Late#save} wrote, or null when one of the blocks is gone with its mod. */
    public static org.kylebeep.legacyconnector.core.worldgen.LateVeins.Ore mcc$late(net.minecraft.nbt.CompoundTag tag) {
        Block ore = Block.getBlockFromName(tag.getString("block")), into = Block.getBlockFromName(tag.getString("into"));
        return ore == null || into == null ? null : new Late(ore, tag.getInt("meta"), into);
    }

    private boolean mcc$vein(World world, Random rand, int x, int y, int z) {
        Block ore = field_150519_a, target = field_150518_c;
        float f = rand.nextFloat() * (float) Math.PI;
        double d0 = x + 8 + MathHelper.sin(f) * numberOfBlocks / 8.0F;
        double d1 = x + 8 - MathHelper.sin(f) * numberOfBlocks / 8.0F;
        double d2 = z + 8 + MathHelper.cos(f) * numberOfBlocks / 8.0F;
        double d3 = z + 8 - MathHelper.cos(f) * numberOfBlocks / 8.0F;
        double d4 = y + rand.nextInt(3) - 2;
        double d5 = y + rand.nextInt(3) - 2;
        // as far as a block can be from the middle line: half the widest ball, and what rounding adds
        int reach = numberOfBlocks / 16 + 2, wide = numberOfBlocks / 8 + 1 + reach;
        int leaves = world.mcc$vein(ore, mineableBlockMeta, target, x + 8 - wide, y - 2 - reach, z + 8 - wide, x + 8 + wide, z + 8 + wide);
        if (leaves == World.MCC_NOTHING) {
            for (int l = 0; l <= numberOfBlocks; ++l) rand.nextDouble(); // the next vein starts from the same numbers
            return true;
        }
        if (leaves == World.MCC_NOTES) {
            // the same numbers in the same order, kept: the places are asked for when the run is over, and only if it opened a room
            double[] sizes = new double[Math.max(0, numberOfBlocks + 1)];
            for (int l = 0; l < sizes.length; ++l) sizes[l] = rand.nextDouble();
            if (!world.mcc$leaveVein(target, cells -> mcc$places(d0, d1, d2, d3, d4, d5, l -> sizes[l], cells))) {
                mcc$places(d0, d1, d2, d3, d4, d5, l -> sizes[l], (i, j, k) -> {
                    Block existing = world.getBlock(i, j, k);
                    if (existing != null && existing.isReplaceableOreGen(world, i, j, k, target)) world.mcc$veinNote(i, j, k);
                });
            }
            return true;
        }
        var late = org.kylebeep.legacyconnector.core.LegacyTickTurns.running() && world.mcc$level() instanceof net.minecraft.server.level.ServerLevel live ? live : null;
        Late waiting = late == null ? null : new Late(ore, mineableBlockMeta, target);
        mcc$places(d0, d1, d2, d3, d4, d5, l -> rand.nextDouble(), (i, j, k) -> {
            if (late != null && org.kylebeep.legacyconnector.core.worldgen.LateVeins.waits(late, i >> 4, k >> 4)) {
                org.kylebeep.legacyconnector.core.worldgen.LateVeins.add(late, new net.minecraft.core.BlockPos(i, j, k), waiting);
                return;
            }
            Block existing = world.getBlock(i, j, k);
            if (existing != null && existing.isReplaceableOreGen(world, i, j, k, target)) world.setBlock(i, j, k, ore, mineableBlockMeta, 2);
        });
        return true;
    }

    /** The places of a vein, in the original's order; {@code sizes} is asked once for each step, before its places. */
    private void mcc$places(double d0, double d1, double d2, double d3, double d4, double d5, java.util.function.IntToDoubleFunction sizes,
            org.kylebeep.legacyconnector.core.worldgen.StructureWalls.Cells cells) {
        for (int l = 0; l <= numberOfBlocks; ++l) {
            double d6 = d0 + (d1 - d0) * l / numberOfBlocks;
            double d7 = d4 + (d5 - d4) * l / numberOfBlocks;
            double d8 = d2 + (d3 - d2) * l / numberOfBlocks;
            double d9 = sizes.applyAsDouble(l) * numberOfBlocks / 16.0D;
            double d10 = (MathHelper.sin(l * (float) Math.PI / numberOfBlocks) + 1.0F) * d9 + 1.0D;
            double d11 = (MathHelper.sin(l * (float) Math.PI / numberOfBlocks) + 1.0F) * d9 + 1.0D;
            int i1 = MathHelper.floor_double(d6 - d10 / 2.0D);
            int j1 = MathHelper.floor_double(d7 - d11 / 2.0D);
            int k1 = MathHelper.floor_double(d8 - d10 / 2.0D);
            int l1 = MathHelper.floor_double(d6 + d10 / 2.0D);
            int i2 = MathHelper.floor_double(d7 + d11 / 2.0D);
            int j2 = MathHelper.floor_double(d8 + d10 / 2.0D);
            for (int k2 = i1; k2 <= l1; ++k2) {
                double d12 = (k2 + 0.5D - d6) / (d10 / 2.0D);
                if (d12 * d12 >= 1.0D) continue;
                for (int l2 = j1; l2 <= i2; ++l2) {
                    double d13 = (l2 + 0.5D - d7) / (d11 / 2.0D);
                    if (d12 * d12 + d13 * d13 >= 1.0D) continue;
                    for (int i3 = k1; i3 <= j2; ++i3) {
                        double d14 = (i3 + 0.5D - d8) / (d10 / 2.0D);
                        if (d12 * d12 + d13 * d13 + d14 * d14 < 1.0D) cells.at(k2, l2, i3);
                    }
                }
            }
        }
    }
}
