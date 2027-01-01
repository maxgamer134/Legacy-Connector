package org.kylebeep.legacyconnector.core;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What a comparator reads from a vanilla block that runs an old mod's block without a tile entity of its own ({@link SwappedTiles} answers for those with one),
 * and from the game's flower pots when a mod put a pot of its own over the game's (one that gives a signal for each plant). One field read while no mod does.
 */
public final class SwappedSignals {
    private SwappedSignals() {}

    /** {@code game}: what the vanilla block itself answers. */
    public interface Signal {
        boolean has(BlockState state, boolean game);

        int value(BlockState state, Level level, BlockPos pos, int game);
    }

    private static volatile java.util.Map<Block, Signal> blocks = java.util.Map.of();
    private static volatile Signal pots;
    /** The state a mod is being asked for: what it passes on to its base class is the vanilla block's own answer. */
    private static final ThreadLocal<BlockState> ASKED = new ThreadLocal<>();

    /** From here on {@code signal} answers for the block; null undoes it (tests). */
    public static synchronized void set(Block block, Signal signal) {
        var all = new java.util.IdentityHashMap<>(blocks);
        if (signal == null) all.remove(block);
        else all.put(block, signal);
        blocks = all.isEmpty() ? java.util.Map.of() : all;
    }

    /** The mod's pot answers for every pot of the game: one block held all plants. */
    public static void setPots(Signal signal) {
        pots = signal;
    }

    private static Signal of(BlockState state) {
        var all = blocks;
        var pot = pots;
        if (pot == null && all.isEmpty()) return null;
        Signal own = all.isEmpty() ? null : all.get(state.getBlock());
        if (own == null && pot != null && state.getBlock() instanceof FlowerPotBlock) own = pot;
        return own == null || ASKED.get() == state ? null : own;
    }

    public static boolean has(BlockState state, boolean game) {
        Signal signal = of(state);
        if (signal == null) return game;
        BlockState before = ASKED.get();
        ASKED.set(state);
        try {
            return signal.has(state, game);
        } finally {
            ASKED.set(before);
        }
    }

    public static int value(BlockState state, Level level, BlockPos pos, int game) {
        Signal signal = of(state);
        if (signal == null) return game;
        BlockState before = ASKED.get();
        ASKED.set(state);
        try {
            return signal.value(state, level, pos, game);
        } finally {
            ASKED.set(before);
        }
    }
}
