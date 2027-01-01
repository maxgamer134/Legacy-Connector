package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.invoke.MethodHandle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.kylebeep.legacyconnector.v1_15_2.migrate.Ticks1152;

/**
 * Stairs up to 1.20.1 passed what happens to them on to the block they are made of: its particles, the step on it, clicks, ticks, its removal. 1.21.1's do
 * none of it, so the stairs of a mod's burning or growing block did nothing. Stairs of a mod hosted in place pass it on as before
 * ({@code StairBaseCalls1201Mixin}); the game's own and those of other mods do not. (The old {@code onPlace} compared the new state with itself and
 * never reached the base; that stays.) Random ticks are the exception by version: {@code StairBlock} passed them on from 1.16 to 1.20.1; until 1.15.2 it had
 * neither {@code isRandomlyTicking} nor {@code randomTick}, so its own property said whether it gets them, and one was the stair's {@code tick}. That one
 * asked the base's {@code tick} of the time, where ice melted and grass spread ({@link Ticks1152}).
 */
public final class StairCalls1201 {
    /** Made on first use: this class may be loaded before the mixins are in place, and these name classes of the game. */
    private static final class Handles {
        static final MethodHandle TICK = own("tick", void.class, BlockState.class, ServerLevel.class, BlockPos.class, RandomSource.class);
        static final MethodHandle RANDOM_TICK = own("randomTick", void.class, BlockState.class, ServerLevel.class, BlockPos.class, RandomSource.class);
        static final MethodHandle TICKS_RANDOMLY = own("isRandomlyTicking", boolean.class, BlockState.class);
    }

    private StairCalls1201() {}

    private static MethodHandle own(String name, Class<?> returns, Class<?>... params) {
        MethodHandle handle = OwnMethods1201.declared(BlockBehaviour.class, name, returns, params);
        if (handle == null) throw new IllegalStateException("BlockBehaviour." + name);
        return handle;
    }

    /** Whether the mod that registered the stair is one of 1.13.2 to 1.20.1. */
    public static boolean passesOn(Block stair) {
        return LegacyCallers.hostedInPlace(BuiltInRegistries.BLOCK.getKey(stair).getNamespace());
    }

    /** Whether the stair is a hosted mod's of a version whose stairs asked their base block for random ticks. */
    public static boolean asksBaseAtRandom(Block stair) {
        return passesOn(stair) && asksBaseAtRandom(version(stair));
    }

    /** Whether a stair that {@link #asksBaseAtRandom} gets random ticks. */
    public static boolean ticksRandomly(Block stair, Block base, BlockState state) {
        return fizzes(version(stair), base) || ticksRandomly(base, state);
    }

    /** The tick of a stair that {@link #passesOn}. */
    public static void tick(Block stair, Block base, BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        tick(version(stair), base, state, level, pos, random);
    }

    /** The random tick of a stair that {@link #passesOn}. */
    public static void randomTick(Block stair, Block base, BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        randomTick(version(stair), stair, base, state, level, pos, random);
    }

    /** The older version the mod of the stair was written for; empty for 1.20.1's own. Asked only for hosted mods, whose note is there then. */
    private static String version(Block stair) {
        return LegacyCallers.registeredBy(BuiltInRegistries.BLOCK.getKey(stair).getNamespace());
    }

    static boolean asksBaseAtRandom(String version) {
        return !Ticks1152.before116(version);
    }

    static void tick(String version, Block base, BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (asksBaseAtRandom(version) || newer(base)) tick(base, state, level, pos, random);
        else Ticks1152.tick(base, state, level, pos, random);
    }

    static void randomTick(String version, Block stair, Block base, BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (fizzes(version, base)) BlockTicks1201.magmaRandomTick(base, state, level, pos, random);
        else if (asksBaseAtRandom(version) || newer(base) && !OWN_TICK.get(stair.getClass())) randomTick(base, state, level, pos, random);
        else tick(stair, state, level, pos, random);   // the mod's own tick, or StairBlock's, which passes it on
    }

    /** The game's magma block got random ticks, for its fizz under water, until 1.19.4; 1.21.1's asks for none and does nothing with one. */
    static boolean fizzes(String version, Block base) {
        return base == Blocks.MAGMA_BLOCK && asksBaseAtRandom(version) && OldAnswers1201.before120(version);
    }

    /** A block of a mod for 1.16 or later, this version's included: what it does at random is in its {@code randomTick}, also for an older mod's stair. */
    private static boolean newer(Block base) {
        String mod = BuiltInRegistries.BLOCK.getKey(base).getNamespace();
        return !mod.equals("minecraft") && asksBaseAtRandom(LegacyCallers.registeredBy(mod));
    }

    /** Whether a stair class of a mod writes {@code tick}. */
    private static final ClassValue<Boolean> OWN_TICK = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return OwnMethods1201.nearest(type, OwnMethods1201::belowTheGame, "tick", void.class, BlockState.class, ServerLevel.class, BlockPos.class,
                    RandomSource.class) != null;
        }
    };

    /** The three below ask the block itself with any state: the base was asked with the stair's. */
    public static boolean ticksRandomly(Block block, BlockState state) {
        return (Boolean) OwnMethods1201.invoke(Handles.TICKS_RANDOMLY, block, state);
    }

    public static void randomTick(Block block, BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        OwnMethods1201.invoke(Handles.RANDOM_TICK, block, state, level, pos, random);
    }

    public static void tick(Block block, BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        OwnMethods1201.invoke(Handles.TICK, block, state, level, pos, random);
    }
}
