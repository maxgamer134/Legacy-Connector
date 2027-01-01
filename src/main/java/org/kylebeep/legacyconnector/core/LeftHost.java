package org.kylebeep.legacyconnector.core;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A block entity that hosts a mod's tile entity and may stand in every block of the game that has one. The game tells a block entity that was left behind by
 * the block before from one that belongs here by its type, which says nothing for such a host: its own block decides.
 */
public interface LeftHost {
    /** Whether {@code be} is the host of the block that stood here before, and {@code now} is one of the game's. Heads of two kinds were one block. */
    static boolean left(BlockEntity be, BlockState now) {
        if (!(be instanceof LeftHost)) return false;
        return BuiltInRegistries.BLOCK.getKey(now.getBlock()).getNamespace().equals("minecraft") && replaced(be, now);
    }

    /**
     * Whether {@code be} is the host of another block than {@code now}, a mod's too. For a block that a generator writes: the old chunk broke the block before,
     * which took its tile entity along. In a running level the blocks see to that themselves.
     */
    static boolean replaced(BlockEntity be, BlockState now) {
        if (!(be instanceof LeftHost host)) return false;
        Block before = be.getBlockState().getBlock(), block = now.getBlock();
        return before != block && !host.mcc$sameBlock(before, block) && !(before instanceof AbstractSkullBlock && block instanceof AbstractSkullBlock);
    }

    /** Whether two blocks of today were one block of the host's version, of another metadata. */
    default boolean mcc$sameBlock(Block before, Block now) {
        return before == now;
    }
}
