package org.kylebeep.legacyconnector.v1_15_2.migrate;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.kylebeep.legacyconnector.v1_20_1.migrate.BlockCalls1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.BlockTicks1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201;

/**
 * {@code Block.tick} up to 1.15.2. A random tick was the block's {@code tick}, and the game's own blocks did there what they do at random: ice melted, grass
 * spread, crops grew. 1.16 moved that into their {@code randomTick}; what stayed in {@code tick} (a cactus that cannot stay breaks) came first in the old
 * body and ended it. So the old {@code tick} of such a block is 1.21.1's {@code tick}, then, with the block still as it was, its {@code randomTick}. Only
 * leaves, liquids and magma blocks had a {@code randomTick} of their own (bytecode of 1.13.2, 1.14.4 and 1.15.2).
 */
public final class Ticks1152 {
    private Ticks1152() {}

    /** Made on first use: a class constant in this helper's own initialiser would load the game's classes before the mixins are in place. */
    private static final class Game {
        /** The game's blocks whose {@code tick} of 1.15.2 is, as a whole or in part, their {@code randomTick} since 1.16 (the rows of forward/1.15.2/mc-defaults.tsv). */
        static final List<Class<?>> SPLIT = List.of(BambooSaplingBlock.class, BambooStalkBlock.class, BeetrootBlock.class, CactusBlock.class, ChorusFlowerBlock.class,
                CocoaBlock.class, CropBlock.class, FarmBlock.class, GrowingPlantHeadBlock.class, IceBlock.class, MushroomBlock.class, NetherPortalBlock.class,
                NetherWartBlock.class, RedStoneOreBlock.class, SaplingBlock.class, SnowLayerBlock.class, SpreadingSnowyDirtBlock.class, StemBlock.class,
                SugarCaneBlock.class, SweetBerryBushBlock.class, TurtleEggBlock.class, VineBlock.class);
        static final Class<?>[] TICK = {BlockState.class, ServerLevel.class, BlockPos.class, RandomSource.class};
    }

    /** What a block class adds to the game's: whether it writes {@code tick}, and whether an older mod wrote its {@code randomTick}, which {@code tick} never reached. */
    private record Kind(boolean split, boolean ownTick, boolean oldRandomTick) {}

    private static final ClassValue<Kind> KINDS = new ClassValue<>() {
        @Override
        protected Kind computeValue(Class<?> type) {
            // frosted ice wrote a tick over ice's
            boolean split = !FrostedIceBlock.class.isAssignableFrom(type) && Game.SPLIT.stream().anyMatch(c -> c.isAssignableFrom(type));
            OwnMethods1201.Own random = OwnMethods1201.nearest(type, OwnMethods1201::belowTheGame, "randomTick", void.class, Game.TICK);
            return new Kind(split, OwnMethods1201.nearest(type, OwnMethods1201::belowTheGame, "tick", void.class, Game.TICK) != null,
                    random != null && before116(LegacyCallers.writtenFor(random.owner())));
        }
    };

    /** The super {@code tick} and {@code randomTick} of the first class below the game's own, with a {@link BlockBehaviour} receiver. */
    private record Supers(MethodHandle tick, MethodHandle randomTick) {}

    private static final ClassValue<Supers> SUPERS = new ClassValue<>() {
        @Override
        protected Supers computeValue(Class<?> type) {
            Class<?> caller = type;
            while (OwnMethods1201.belowTheGame(caller.getSuperclass())) caller = caller.getSuperclass();
            try {
                Ticks1152.class.getModule().addReads(caller.getModule());
                MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(caller, MethodHandles.lookup());
                MethodType own = MethodType.methodType(void.class, Game.TICK), any = own.insertParameterTypes(0, BlockBehaviour.class);
                return new Supers(lookup.findSpecial(caller.getSuperclass(), "tick", own, caller).asType(any),
                        lookup.findSpecial(caller.getSuperclass(), "randomTick", own, caller).asType(any));
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("super.tick of " + caller.getName(), e);
            }
        }
    };

    static List<Class<?>> splitBlocks() {
        return Game.SPLIT;
    }

    /** Whether the version a mod was written for ({@code sourceVersion}; empty for 1.20.1 and for a mod of this version) is 1.13 to 1.15. */
    public static boolean before116(String version) {
        return version.startsWith("1.13") || version.startsWith("1.14") || version.startsWith("1.15");
    }

    /** {@code block.tick(state, level, pos, random)}. */
    public static void tick(Block block, BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        Kind kind = KINDS.get(block.getClass());
        if (kind.ownTick || !kind.split) BlockCalls1201.tick(block, state, level, pos, random);
        else if (kind.oldRandomTick) superTick(block, state, level, pos, random);
        else {
            BlockState before = at(level, pos);
            BlockCalls1201.tick(block, state, level, pos, random);
            if (at(level, pos) == before) BlockCalls1201.randomTick(block, state, level, pos, random);
        }
    }

    /** {@code state.tick(level, pos, random)}. */
    public static void stateTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        tick(state.getBlock(), state, level, pos, random);
    }

    /** {@code super.tick(state, level, pos, random)} of a mod's block that reaches the game's class. */
    public static void superTick(Object self, BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        Supers supers = SUPERS.get(self.getClass());
        BlockState before = at(level, pos);
        call(supers.tick, self, state, level, pos, random);
        if (KINDS.get(self.getClass()).split && at(level, pos) == before) call(supers.randomTick, self, state, level, pos, random);
    }

    /** {@code super.randomTick(state, level, pos, random)} of a mod's block that reaches the game's class: the block's {@code tick}, but for the three with their own. */
    public static void superRandomTick(Object self, BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (self instanceof LeavesBlock || self instanceof LiquidBlock) call(SUPERS.get(self.getClass()).randomTick, self, state, level, pos, random);
        else if (self instanceof MagmaBlock) BlockTicks1201.magmaRandomTick(self, state, level, pos, random);
        else if (KINDS.get(self.getClass()).ownTick) BlockCalls1201.tick((Block) self, state, level, pos, random);
        else superTick(self, state, level, pos, random);
    }

    /** {@code block.isRandomlyTicking(state)}: the block's own property alone; since 1.16 a grown crop, among others, asks for no random ticks. */
    public static boolean ticksRandomly(Object block, BlockState state) {
        return ((BlockBehaviour) block).isRandomlyTicking;
    }

    private static BlockState at(ServerLevel level, BlockPos pos) {
        return level == null ? null : level.getBlockState(pos);
    }

    private static void call(MethodHandle method, Object self, BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        try {
            method.invokeExact((BlockBehaviour) self, state, level, pos, random);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
    }
}
