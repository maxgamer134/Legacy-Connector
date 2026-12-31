package org.kylebeep.legacyconnector.v1_14_4.migrate;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodType;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_15_2.migrate.Ticks1152;
import org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182;
import org.kylebeep.legacyconnector.v1_20_1.migrate.BlockCalls1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.SuperCalls;

/**
 * 1.14's block ticks and bone meal took a {@code World}; 1.15 takes a {@code ServerWorld} (they only run on the server). The overrides are bridged
 * (forward/1.14.4/mc-bridges.tsv: the 1.21.1 method, with its {@code RandomSource}, calls the mod's old one); calls and super calls of the old forms come here.
 * A non-server level (none reaches these on 1.21.1) is skipped. What a tick of the game's own blocks was then is {@link Ticks1152}'s to answer.
 */
public final class Ticks1144 {
    private Ticks1144() {}

    /** Built on first use: a class constant in this helper's own initialiser would load Minecraft classes before mixins are ready. */
    private static final class Types {
        static final MethodType BONEMEAL = MethodType.methodType(void.class, ServerLevel.class, RandomSource.class, BlockPos.class, BlockState.class);
    }

    // ------------------------------------------------------------------ plain calls

    public static void tick(Block block, BlockState state, Level level, BlockPos pos, Random random) {
        if (level instanceof ServerLevel server) Ticks1152.tick(block, state, server, pos, Random1182.source(random));
    }

    public static void randomTick(Block block, BlockState state, Level level, BlockPos pos, Random random) {
        if (level instanceof ServerLevel server) BlockCalls1201.randomTick(block, state, server, pos, Random1182.source(random));
    }

    /** {@code BlockState.tick(world, pos, random)}. */
    public static void stateTick(BlockState state, Level level, BlockPos pos, Random random) {
        if (level instanceof ServerLevel server) Ticks1152.stateTick(state, server, pos, Random1182.source(random));
    }

    /** {@code BlockState.randomTick(world, pos, random)}. */
    public static void stateRandomTick(BlockState state, Level level, BlockPos pos, Random random) {
        if (level instanceof ServerLevel server) state.randomTick(server, pos, Random1182.source(random));
    }

    public static void performBonemeal(BonemealableBlock block, Level level, Random random, BlockPos pos, BlockState state) {
        if (level instanceof ServerLevel server) block.performBonemeal(server, Random1182.source(random), pos, state);
    }

    // ------------------------------------------------------------------ super calls (the mod's class extends a Minecraft block)

    public static void superTick(Object self, BlockState state, Level level, BlockPos pos, Random random) {
        if (level instanceof ServerLevel server) Ticks1152.superTick(self, state, server, pos, Random1182.source(random));
    }

    public static void superRandomTick(Object self, BlockState state, Level level, BlockPos pos, Random random) {
        if (level instanceof ServerLevel server) Ticks1152.superRandomTick(self, state, server, pos, Random1182.source(random));
    }

    public static void superPerformBonemeal(Object self, Level level, Random random, BlockPos pos, BlockState state) {
        if (!(level instanceof ServerLevel server)) return;
        MethodHandle h = handle(self, "performBonemeal", Types.BONEMEAL);
        if (h == null) return;
        try {
            h.invoke(server, Random1182.source(random), pos, state);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    /** The super method seen from the mod's class that extends Minecraft's block directly. */
    private static MethodHandle handle(Object self, String name, MethodType type) {
        Class<?> caller = self.getClass();
        while (caller.getSuperclass() != null && !caller.getSuperclass().getName().startsWith("net.minecraft.")) caller = caller.getSuperclass();
        return SuperCalls.superMethod(self, caller.getName().replace('.', '/'), name, type);
    }

    private static RuntimeException rethrow(Throwable t) {
        if (t instanceof RuntimeException r) return r;
        if (t instanceof Error e) throw e;
        return new IllegalStateException(t);
    }

    // ------------------------------------------------------------------ Entity.causeFallDamage(distance, multiplier): void in 1.14

    public static void causeFallDamage(net.minecraft.world.entity.Entity entity, float distance, float multiplier) {
        entity.causeFallDamage(distance, multiplier, entity.damageSources().fall());
    }

    public static void superCauseFallDamage(Object self, float distance, float multiplier) {
        MethodHandle h = handle(self, "causeFallDamage", MethodType.methodType(boolean.class, float.class, float.class, net.minecraft.world.damagesource.DamageSource.class));
        if (h == null) return;
        try {
            boolean ignored = (boolean) h.invoke(distance, multiplier, ((net.minecraft.world.entity.Entity) self).damageSources().fall());
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }
}
