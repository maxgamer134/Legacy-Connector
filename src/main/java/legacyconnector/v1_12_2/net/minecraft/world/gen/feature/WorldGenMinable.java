package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import com.google.common.base.Predicate;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/**
 * 1.12.2's ore vein (the same shape from the same random numbers). The default target is stone: the modern overworld's stone,
 * granite, diorite, andesite and tuff (1.12's stone variants) and deepslate.
 */
public class WorldGenMinable extends WorldGenerator {
    private final IBlockState oreBlock;
    private final int numberOfBlocks;
    private final Predicate<IBlockState> predicate;

    public WorldGenMinable(IBlockState state, int blockCount) {
        this(state, blockCount, null);
    }

    public WorldGenMinable(IBlockState state, int blockCount, Predicate<IBlockState> p_i45631_3_) {
        this.oreBlock = state;
        this.numberOfBlocks = blockCount;
        this.predicate = p_i45631_3_;
    }

    /** The modern block this makes veins of in plain stone (granite is a state of stone here), or null when it looks for something else. */
    public final net.minecraft.world.level.block.Block mcc$inStone() {
        return predicate == null && oreBlock != null ? org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toModern(oreBlock).getBlock() : null;
    }

    /** What a vein without a predicate looks for. */
    private static final Predicate<IBlockState> STONE = state -> state != null && isStone(org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toModern(state));

    private boolean replaceable(World world, BlockPos pos) {
        var modern = mcc$modernAt(world, pos);
        if (modern.getBlock() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block) { // a mod's block says itself what may replace it
            BlockPos at = pos.toImmutable();
            IBlockState there = world.getBlockState(at);
            return there != null && there.getBlock().isReplaceableOreGen(there, world, at, predicate == null ? STONE : predicate);
        }
        if (predicate == null) return isStone(modern);
        IBlockState state = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(modern);
        if (state != null && predicate.apply(state)) return true;
        // a "replace stone" predicate also replaces the modern stone variants and deepslate
        if (isStone(modern) && state != null && !modern.is(net.minecraft.world.level.block.Blocks.STONE)) {
            IBlockState stone = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            return stone != null && predicate.apply(stone);
        }
        return false;
    }

    private static boolean isStone(net.minecraft.world.level.block.state.BlockState s) {
        return s.is(net.minecraft.world.level.block.Blocks.STONE) || s.is(net.minecraft.world.level.block.Blocks.GRANITE) || s.is(net.minecraft.world.level.block.Blocks.DIORITE)
                || s.is(net.minecraft.world.level.block.Blocks.ANDESITE) || s.is(net.minecraft.world.level.block.Blocks.TUFF)
                || s.is(net.minecraft.world.level.block.Blocks.DEEPSLATE);
    }

    @Override
    public boolean generate(World worldIn, Random rand, BlockPos position) {
        Boolean answered = org.kylebeep.legacyconnector.api.internal.GeneratorAnswers.ask1122(org.kylebeep.legacyconnector.api.LegacyGenerators.Kind.ORE, this, worldIn, rand, position, oreBlock, null, numberOfBlocks,
                pos -> replaceable(worldIn, pos));
        if (answered != null) return answered;
        return org.kylebeep.legacyconnector.core.worldgen.OneCall.vein(position.getX(), position.getY(), position.getZ(), this::mcc$oreInStone, World::mcc$oneCallShift,
                () -> mcc$vein(worldIn, rand, position));
    }

    /** Whether this puts something that is no natural stone into stone. */
    private boolean mcc$oreInStone() {
        if (oreBlock == null || !org.kylebeep.legacyconnector.core.worldgen.OneCall.ore(org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toModern(oreBlock))) return false;
        if (predicate == null) return true;
        IBlockState stone = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        return stone != null && predicate.apply(stone);
    }

    /** This generator's ore for the part of a vein whose chunk is not read yet. */
    private record Late(WorldGenMinable by, net.minecraft.nbt.CompoundTag[] written) implements org.kylebeep.legacyconnector.core.worldgen.LateVeins.Ore {
        Late(WorldGenMinable by) {
            this(by, new net.minecraft.nbt.CompoundTag[1]);
        }

        @Override
        public void place(net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos) {
            World world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap((net.minecraft.world.level.Level) level);
            BlockPos at = new BlockPos(pos.getX(), pos.getY(), pos.getZ());
            if (by.replaceable(world, at)) world.setBlockState(at, by.oreBlock, 2);
        }

        @Override
        public net.minecraft.nbt.CompoundTag save() {
            if (written[0] == null) written[0] = by.mcc$written();
            return written[0];
        }
    }

    private static net.minecraft.nbt.CompoundTag mcc$written(IBlockState state) {
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putString("block", String.valueOf(state.getBlock().getRegistryName()));
        tag.putInt("meta", state.getBlock().getMetaFromState(state));
        return tag;
    }

    /** The ore, and the states it may replace: nothing for plain stone, else those the mod's own condition takes. */
    private net.minecraft.nbt.CompoundTag mcc$written() {
        var tag = mcc$written(oreBlock);
        tag.putString("game", "1.12.2");
        if (predicate == null) return tag;
        if (predicate instanceof legacyconnector.v1_12_2.net.minecraft.block.state.pattern.BlockMatcher one) {
            tag.putString("intoBlock", String.valueOf(one.mcc$block().getRegistryName()));
            return tag;
        }
        tag.put("into", INTO.computeIfAbsent(predicate, WorldGenMinable::mcc$accepted));
        return tag;
    }

    /** By condition, as a mod may make a generator for every vein. Only the server thread writes worlds. */
    private static final java.util.Map<Predicate<IBlockState>, net.minecraft.nbt.ListTag> INTO = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    private static net.minecraft.nbt.ListTag mcc$accepted(Predicate<IBlockState> predicate) {
        var into = new net.minecraft.nbt.ListTag();
        for (var block : legacyconnector.v1_12_2.net.minecraft.block.Block.REGISTRY) {
            var seen = new java.util.HashSet<IBlockState>();
            for (int meta = 0; meta < 16; meta++) {
                try {
                    IBlockState state = block.getStateFromMeta(meta);
                    if (state != null && seen.add(state) && predicate.apply(state)) into.add(mcc$written(state));
                } catch (RuntimeException e) {
                    break; // a block without this metadata
                }
            }
        }
        return into;
    }

    /** What {@link #mcc$written} wrote, or null when the ore's mod is gone. */
    public static org.kylebeep.legacyconnector.core.worldgen.LateVeins.Ore mcc$late(net.minecraft.nbt.CompoundTag tag) {
        IBlockState ore = mcc$read(tag);
        if (ore == null) return null;
        if (tag.contains("intoBlock")) {
            var block = mcc$block(tag.getString("intoBlock"));
            return block == null ? null : new Late(new WorldGenMinable(ore, 0, legacyconnector.v1_12_2.net.minecraft.block.state.pattern.BlockMatcher.forBlock(block)));
        }
        if (!tag.contains("into")) return new Late(new WorldGenMinable(ore, 0));
        var into = new java.util.HashSet<IBlockState>();
        for (var t : tag.getList("into", net.minecraft.nbt.Tag.TAG_COMPOUND)) into.add(mcc$read((net.minecraft.nbt.CompoundTag) t));
        into.remove(null);
        return new Late(new WorldGenMinable(ore, 0, state -> state != null && (into.contains(state)
                || into.contains(state.getBlock().getStateFromMeta(state.getBlock().getMetaFromState(state))))));
    }

    private static IBlockState mcc$read(net.minecraft.nbt.CompoundTag tag) {
        var block = mcc$block(tag.getString("block"));
        return block == null ? null : block.getStateFromMeta(tag.getInt("meta"));
    }

    private static legacyconnector.v1_12_2.net.minecraft.block.Block mcc$block(String id) {
        var name = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(id);
        var block = legacyconnector.v1_12_2.net.minecraft.block.Block.REGISTRY.getObject(name); // air for a name nothing has
        return block == null || !name.equals(block.getRegistryName()) ? null : block;
    }

    private boolean mcc$vein(World worldIn, Random rand, BlockPos position) {
        float f = rand.nextFloat() * (float) Math.PI;
        double d0 = position.getX() + 8 + MathHelper.sin(f) * numberOfBlocks / 8.0F;
        double d1 = position.getX() + 8 - MathHelper.sin(f) * numberOfBlocks / 8.0F;
        double d2 = position.getZ() + 8 + MathHelper.cos(f) * numberOfBlocks / 8.0F;
        double d3 = position.getZ() + 8 - MathHelper.cos(f) * numberOfBlocks / 8.0F;
        double d4 = position.getY() + rand.nextInt(3) - 2;
        double d5 = position.getY() + rand.nextInt(3) - 2;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        var late = org.kylebeep.legacyconnector.core.LegacyTickTurns.running() && worldIn.mcc$level() instanceof net.minecraft.server.level.ServerLevel live ? live : null;
        Late ore = late == null ? null : new Late(this);
        for (int i = 0; i < numberOfBlocks; ++i) {
            float f1 = (float) i / (float) numberOfBlocks;
            double d6 = d0 + (d1 - d0) * f1;
            double d7 = d4 + (d5 - d4) * f1;
            double d8 = d2 + (d3 - d2) * f1;
            double d9 = rand.nextDouble() * numberOfBlocks / 16.0D;
            double d10 = (MathHelper.sin((float) Math.PI * f1) + 1.0F) * d9 + 1.0D;
            double d11 = (MathHelper.sin((float) Math.PI * f1) + 1.0F) * d9 + 1.0D;
            int j = MathHelper.floor(d6 - d10 / 2.0D);
            int k = MathHelper.floor(d7 - d11 / 2.0D);
            int l = MathHelper.floor(d8 - d10 / 2.0D);
            int i1 = MathHelper.floor(d6 + d10 / 2.0D);
            int j1 = MathHelper.floor(d7 + d11 / 2.0D);
            int k1 = MathHelper.floor(d8 + d10 / 2.0D);
            for (int l1 = j; l1 <= i1; ++l1) {
                double d12 = (l1 + 0.5D - d6) / (d10 / 2.0D);
                if (d12 * d12 >= 1.0D) continue;
                for (int i2 = k; i2 <= j1; ++i2) {
                    double d13 = (i2 + 0.5D - d7) / (d11 / 2.0D);
                    if (d12 * d12 + d13 * d13 >= 1.0D) continue;
                    for (int j2 = l; j2 <= k1; ++j2) {
                        double d14 = (j2 + 0.5D - d8) / (d10 / 2.0D);
                        if (d12 * d12 + d13 * d13 + d14 * d14 < 1.0D) {
                            p.setPos(l1, i2, j2);
                            if (late != null && org.kylebeep.legacyconnector.core.worldgen.LateVeins.waits(late, l1 >> 4, j2 >> 4)) org.kylebeep.legacyconnector.core.worldgen.LateVeins.add(late, new net.minecraft.core.BlockPos(l1, i2, j2), ore);
                            else if (replaceable(worldIn, p)) worldIn.setBlockState(p.toImmutable(), oreBlock, 2);
                        }
                    }
                }
            }
        }
        return true;
    }
}
