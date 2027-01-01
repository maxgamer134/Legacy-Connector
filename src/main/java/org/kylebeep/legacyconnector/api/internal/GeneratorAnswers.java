package org.kylebeep.legacyconnector.api.internal;

import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.api.LegacyGenerators.Answer;
import org.kylebeep.legacyconnector.api.LegacyGenerators.Kind;
import org.kylebeep.legacyconnector.api.LegacyGenerators.Land;
import org.kylebeep.legacyconnector.api.LegacyGenerators.Result;
import org.kylebeep.legacyconnector.core.worldgen.OreSpread;
import org.kylebeep.legacyconnector.core.worldgen.RegionChunks;
import org.kylebeep.legacyconnector.core.worldgen.StructureWalls;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Asks an addon in the place of the old game's generators ({@link org.kylebeep.legacyconnector.api.LegacyGenerators}). The first line of each {@code generate} calls
 * {@link #ask1710} or {@link #ask1122}; null means that the old code runs. The only thing kept is the answer, which is set once before there is a world.
 */
public final class GeneratorAnswers {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/AddonApi");
    /** Generators whose answer failed, by class name: one line each. */
    private static final Set<String> TOLD = ConcurrentHashMap.newKeySet();
    private static volatile Answer answer;

    private GeneratorAnswers() {}

    public static synchronized void answerWith(Answer by) {
        Objects.requireNonNull(by);
        if (answer != null) throw new IllegalStateException("The old generators are answered already, by " + answer.getClass().getName());
        if (net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer() != null) throw new IllegalStateException("A world is there already");
        answer = by;
    }

    /** Runs the answer; null if the old generator is to run. */
    @Nullable
    private static Boolean run(Answer by, Object generator, Call land, Random random, int x, int y, int z) {
        try {
            Result made = by.place(generator, land, random, x, y, z);
            if (made == Result.YES) return Boolean.TRUE;
            if (made == Result.NO) return Boolean.FALSE;
            if (!land.placed) return null;
            told(generator, "placed blocks and answered " + made, null);
        } catch (RuntimeException | LinkageError e) {
            told(generator, land.placed ? "failed after it placed blocks; the call ends there" : "failed; the old generator runs", e);
            if (!land.placed) return null;
        } finally {
            land.over = true;
        }
        return Boolean.TRUE;
    }

    private static void told(Object generator, String what, @Nullable Throwable e) {
        if (TOLD.add(generator.getClass().getName())) LOG.warn("The addon's answer for the generator {} {} (told once)", generator.getClass().getName(), what, e);
    }

    /** What both versions share. */
    private abstract static class Call implements Land {
        final Kind kind;
        final BlockState block;
        final int size;
        boolean placed, over;

        Call(Kind kind, BlockState block, int size) {
            this.kind = kind;
            this.block = block;
            this.size = size;
        }

        final void open() {
            if (over) throw new IllegalStateException("The call this land was made for is over");
        }

        /** A write; if it fails halfway, something may stand there. */
        final boolean write(BooleanSupplier write) {
            boolean before = placed;
            placed = true;
            boolean done = write.getAsBoolean();
            placed = before || done;
            return done;
        }

        @Override
        public final Kind kind() {
            return kind;
        }

        @Override
        public final BlockState block() {
            return block;
        }

        @Override
        public final int size() {
            return size;
        }

        abstract boolean shifted();

        @Override
        public final boolean oresOnly() {
            return kind != Kind.ORE && shifted();
        }

        /** The block as the generator's world shows it in the running pass. */
        abstract BlockState seen(int x, int y, int z);

        @Override
        public final BlockState at(int x, int y, int z) {
            open();
            if (!oresOnly()) return seen(x, y, z);
            LevelAccessor level = level();
            return RegionChunks.outOfReach(level, x, z) ? null : level.getBlockState(new BlockPos(x, y, z));
        }

        /** Leaves of a mod that no tag names. */
        abstract boolean leaves(BlockState state, int x, int y, int z);

        @Override
        public final int ground(int x, int y, int z) {
            boolean lake = kind == Kind.LAKE;
            if (!lake && kind != Kind.TALL_GRASS && kind != Kind.DEAD_BUSHES) return y;
            for (int lowest = lake ? 5 : 0; y > lowest; y--) {
                BlockState there = at(x, y, z);
                if (there != null && !there.isAir() && (lake || !there.is(BlockTags.LEAVES) && !leaves(there, x, y, z))) break;
            }
            return y;
        }

        abstract boolean mayStand(int x, int y, int z);

        @Override
        public final boolean takes(int x, int y, int z) {
            open();
            return !oresOnly() && (kind == Kind.LAKE || kind == Kind.SPRING || mayStand(x, y, z));
        }

        abstract boolean own(int x, int y, int z);

        @Override
        public final boolean place(int x, int y, int z) {
            open();
            return !oresOnly() && write(() -> own(x, y, z));
        }

        abstract boolean modern(int x, int y, int z, BlockState state);

        /** Air or leaves, by the old rule. */
        abstract boolean leavesFit(int x, int y, int z);

        @Override
        public final boolean put(int x, int y, int z, BlockState state) {
            open();
            return !oresOnly() && (kind != Kind.BIG_OAK || !(state.getBlock() instanceof net.minecraft.world.level.block.LeavesBlock) || leavesFit(x, y, z))
                    && write(() -> modern(x, y, z, state));
        }
    }

    // ---------------------------------------------------------------- 1.7.10 and older

    /**
     * Asked first by a 1.7.10 generator. {@code byId} and {@code targetById} are the blocks of a 1.6.4 constructor, looked up only if somebody answers and never kept.
     *
     * @return what {@code generate} returns, or null if its own code is to run
     */
    @Nullable
    public static Boolean ask1710(Kind kind, Object generator, legacyconnector.v1_7_10.net.minecraft.world.World world, Random random, int x, int y, int z,
            @Nullable legacyconnector.v1_7_10.net.minecraft.block.Block block, @Nullable Supplier<legacyconnector.v1_7_10.net.minecraft.block.Block> byId, int meta,
            @Nullable legacyconnector.v1_7_10.net.minecraft.block.Block target, @Nullable Supplier<legacyconnector.v1_7_10.net.minecraft.block.Block> targetById, int size) {
        Answer by = answer;
        if (by == null) return null;
        var own = block == null && byId != null ? byId.get() : block;
        var rock = target == null && targetById != null ? targetById.get() : target;
        if (own == null || kind == Kind.ORE && rock == null) return null;
        BlockState state = BlockBridge.toModern(own, meta);
        if (state == null) return null;
        var land = new Call1710(kind, world, random, own, meta, state, rock, size);
        if (kind != Kind.ORE) return run(by, generator, land, random, x, y, z);
        return OreSpread.vein(x, y, z, () -> {
            land.vein(x, y, z);
            Boolean made = run(by, generator, land, random, x, y, z);
            if (made != null) land.leave();
            return made;
        });
    }

    /** What a 1.7.10 tree lets its wood replace. */
    @FunctionalInterface
    public interface Wood1710 {
        boolean takes(int x, int y, int z);
    }

    /** How a 1.7.10 tree sets a block. */
    @FunctionalInterface
    public interface Write1710 {
        void set(int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.block.Block block, int meta);
    }

    /** Whether an addon answers. A tree asks before it looks at the ground. */
    public static boolean answered() {
        return answer != null;
    }

    /** Asked by a 1.7.10 big oak that stands on ground for trees. */
    @Nullable
    public static Boolean oak1710(Object generator, legacyconnector.v1_7_10.net.minecraft.world.World world, Random random, int x, int y, int z, Wood1710 wood, Write1710 write) {
        Answer by = answer;
        if (by == null) return null;
        var log = legacyconnector.v1_7_10.net.minecraft.init.Blocks.log;
        var land = new Call1710(Kind.BIG_OAK, world, random, log, 0, BlockBridge.toModern(log, 0), null, 0);
        land.wood = wood;
        land.write = write;
        return run(by, generator, land, random, x, y, z);
    }

    private static final class Call1710 extends Call {
        private Wood1710 wood;
        private Write1710 write;
        private final legacyconnector.v1_7_10.net.minecraft.world.World world;
        private final legacyconnector.v1_7_10.net.minecraft.block.Block own, target;
        private final int meta;
        private final Random random;
        /** What the running pass does with the vein ({@code World.mcc$vein}): the numbers drawn are the same in each. */
        private int leaves = legacyconnector.v1_7_10.net.minecraft.world.World.MCC_WRITES;
        /** The places of a vein of which only the note is taken. */
        private it.unimi.dsi.fastutil.longs.LongArrayList notes;

        Call1710(Kind kind, legacyconnector.v1_7_10.net.minecraft.world.World world, Random random, legacyconnector.v1_7_10.net.minecraft.block.Block own, int meta,
                BlockState state, legacyconnector.v1_7_10.net.minecraft.block.Block target, int size) {
            super(kind, state, size);
            this.world = world;
            this.own = own;
            this.meta = meta;
            this.random = random;
            this.target = target;
        }

        /** As WorldGenMinable asks: the box is as far as a block can be from the middle, half the line, half the widest ball and what rounding adds. */
        void vein(int x, int y, int z) {
            int reach = size / 16 + 2, wide = size / 8 + 1 + reach;
            leaves = world.mcc$vein(own, meta, target, x + 8 - wide, y - 2 - reach, z + 8 - wide, x + 8 + wide, z + 8 + wide);
            if (leaves == legacyconnector.v1_7_10.net.minecraft.world.World.MCC_NOTES) notes = new it.unimi.dsi.fastutil.longs.LongArrayList();
        }

        void leave() {
            if (notes == null || world.mcc$leaveVein(target, this::each)) return;
            each((x, y, z) -> {
                if (replaces(x, y, z)) world.mcc$veinNote(x, y, z);
            });
        }

        private void each(StructureWalls.Cells cells) {
            for (long p : notes) cells.at(BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p));
        }

        private boolean replaces(int x, int y, int z) {
            var there = world.getBlock(x, y, z);
            return there != null && there.isReplaceableOreGen(world, x, y, z, target);
        }

        @Override
        public LevelAccessor level() {
            open();
            return world.mcc$access();
        }

        @Override
        boolean shifted() {
            return world.mcc$access() != null && legacyconnector.v1_7_10.net.minecraft.world.World.mcc$inShiftedPass();
        }

        @Override
        BlockState seen(int x, int y, int z) {
            // a world of a mod's own answers by its own getBlock
            return world.mcc$access() == null ? BlockBridge.toModern(world.getBlock(x, y, z), world.getBlockMetadata(x, y, z)) : world.mcc$standing(x, y, z);
        }

        @Override
        boolean leaves(BlockState state, int x, int y, int z) {
            var there = BlockBridge.rawLegacyBlock(state);
            return there != null && there.mcc$vanilla == null && (there.isAir(world, x, y, z) || there.isLeaves(world, x, y, z));
        }

        @Override
        boolean mayStand(int x, int y, int z) {
            if (kind == Kind.ORE) {
                if (notes != null) notes.add(BlockPos.asLong(x, y, z));
                return leaves == legacyconnector.v1_7_10.net.minecraft.world.World.MCC_WRITES && replaces(x, y, z);
            }
            if (kind == Kind.BIG_OAK) return wood.takes(x, y, z);
            if (kind == Kind.DESERT_WELL) return world.getBlock(x, y, z) == legacyconnector.v1_7_10.net.minecraft.init.Blocks.sand;
            if (!world.isAirBlock(x, y, z)) return false;
            if (kind == Kind.PUMPKINS) return world.getBlock(x, y - 1, z) == legacyconnector.v1_7_10.net.minecraft.init.Blocks.grass && own.canPlaceBlockAt(world, x, y, z);
            if (kind == Kind.DOUBLE_PLANTS) {
                return (y < 254 || !legacyconnector.v1_7_10.net.minecraft.world.World.mcc$get$provider(world).hasNoSky) && own.canPlaceBlockAt(world, x, y, z);
            }
            return (kind != Kind.FLOWERS || y < 255 || !legacyconnector.v1_7_10.net.minecraft.world.World.mcc$get$provider(world).hasNoSky)
                    && own.canBlockStay(world, x, y, z);
        }

        @Override
        boolean own(int x, int y, int z) {
            if (kind == Kind.BIG_OAK) {
                write.set(x, y, z, own, meta);
                return true;
            }
            if (kind != Kind.SPRING) return world.setBlock(x, y, z, own, meta, 2) | (kind == Kind.DOUBLE_PLANTS && world.setBlock(x, y + 1, z, own, 8, 2));
            return legacyconnector.v1_7_10.net.minecraft.world.gen.feature.LegacyFeatures.mcc$spring(world, own, x, y, z, random);
        }

        @Override
        boolean modern(int x, int y, int z, BlockState state) {
            // the old block it reads as, then its own state where the old one has no word for it (the air of caves)
            if (write != null) write.set(x, y, z, BlockBridge.rawLegacyBlock(state), BlockBridge.legacyMeta(state));
            else if (!world.setBlock(x, y, z, BlockBridge.rawLegacyBlock(state), BlockBridge.legacyMeta(state), 2)) return false;
            LevelAccessor level = world.mcc$access();
            if (level == null || world.mcc$standing(x, y, z) == state) return true;
            if (level instanceof WorldGenRegion) world.mcc$restate(x, y, z, state);
            else level.setBlock(new BlockPos(x, y, z), state, 2);
            return true;
        }

        @Override
        boolean leavesFit(int x, int y, int z) {
            var there = world.getBlock(x, y, z);
            return there == null || there.isAir(world, x, y, z) || there.isLeaves(world, x, y, z);
        }
    }

    // ---------------------------------------------------------------- 1.12.2 and 1.8.9 to 1.11.2

    /** The rule of an old 1.12.2 generator for where its block goes. */
    @FunctionalInterface
    public interface Rule1122 {
        boolean takes(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos);
    }

    /**
     * Asked first by a 1.12.2 generator. The block is an old state, or for a plant that has none ({@code plant}) one of today's.
     *
     * @return what {@code generate} returns, or null if its own code is to run
     */
    @Nullable
    public static Boolean ask1122(Kind kind, Object generator, @Nullable legacyconnector.v1_12_2.net.minecraft.world.World world, Random random,
            @Nullable legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, @Nullable legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState block,
            @Nullable net.minecraft.world.level.block.Block plant, int size, @Nullable Rule1122 rule) {
        Answer by = answer;
        if (by == null || world == null || pos == null) return null;
        BlockState state = plant != null ? plant.defaultBlockState() : block == null ? null : StatesBridge1122.toModern(block);
        if (state == null) return null;
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        var land = new Call1122(kind, world, plant != null ? null : block, state, size, rule);
        if (kind != Kind.ORE) return run(by, generator, land, random, x, y, z);
        return OreSpread.vein(x, y, z, () -> run(by, generator, land, random, x, y, z));
    }

    /** How a 1.12.2 tree sets a block of today's game. */
    @FunctionalInterface
    public interface Write1122 {
        boolean set(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, BlockState state);
    }

    /** Asked by a 1.12.2 big oak that stands on ground for trees. */
    @Nullable
    public static Boolean oak1122(Object generator, legacyconnector.v1_12_2.net.minecraft.world.World world, Random random,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, Rule1122 wood, Rule1122 leaves, Write1122 write) {
        Answer by = answer;
        if (by == null) return null;
        var land = new Call1122(Kind.BIG_OAK, world, null, net.minecraft.world.level.block.Blocks.OAK_LOG.defaultBlockState(), 0, wood);
        land.leaves = leaves;
        land.write = write;
        return run(by, generator, land, random, pos.getX(), pos.getY(), pos.getZ());
    }

    private static final class Call1122 extends Call {
        private Rule1122 leaves;
        private Write1122 write;
        private final legacyconnector.v1_12_2.net.minecraft.world.World world;
        private final legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState own;
        private final Rule1122 rule;

        Call1122(Kind kind, legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState own, BlockState state, int size,
                Rule1122 rule) {
            super(kind, state, size);
            this.world = world;
            this.own = own;
            this.rule = rule;
        }

        private static legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos(int x, int y, int z) {
            return new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(x, y, z);
        }

        @Override
        public LevelAccessor level() {
            open();
            return world.mcc$access();
        }

        @Override
        boolean shifted() {
            return world.mcc$access() != null && legacyconnector.v1_12_2.net.minecraft.world.World.mcc$inShiftedPass();
        }

        @Override
        BlockState seen(int x, int y, int z) {
            return world.mcc$stateAtLegacy(pos(x, y, z));
        }

        @Override
        boolean leaves(BlockState state, int x, int y, int z) {
            return false; // as the layer's 1.12.2 generators look for the ground
        }

        @Override
        boolean mayStand(int x, int y, int z) {
            return rule == null || rule.takes(pos(x, y, z));
        }

        @Override
        boolean own(int x, int y, int z) {
            var at = pos(x, y, z);
            if (write != null) return write.set(at, block);
            if (kind == Kind.DOUBLE_PLANTS) {
                var upper = block.setValue(net.minecraft.world.level.block.DoublePlantBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER);
                return world.mcc$setModernState(at, block, 2) | world.mcc$setModernState(at.up(), upper, 2);
            }
            if (!(own == null ? world.mcc$setModernState(at, block, 2) : world.setBlockState(at, own, 2))) return false;
            LevelAccessor level = world.mcc$access();
            if (kind != Kind.SPRING || level == null || RegionChunks.outOfReach(level, x, z)) return true;
            var fluid = block.getFluidState();
            // a liquid of a mod's flows by its own update, asked for at once as the game asks for that of water
            if (own.getBlock().mcc$vanilla == null) world.scheduleUpdate(at, own.getBlock(), 0);
            else if (!fluid.isEmpty()) level.scheduleTick(new BlockPos(x, y, z), fluid.getType(), 0);
            return true;
        }

        @Override
        boolean modern(int x, int y, int z, BlockState state) {
            return write != null ? write.set(pos(x, y, z), state) : world.mcc$setModernState(pos(x, y, z), state, 2);
        }

        @Override
        boolean leavesFit(int x, int y, int z) {
            return leaves.takes(pos(x, y, z));
        }
    }
}
