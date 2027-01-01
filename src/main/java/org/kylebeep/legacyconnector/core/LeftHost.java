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
        Block before = be.getBlockState().getBlock(), block = now.getBlock();
        return before != block && BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals("minecraft")
                && !(before instanceof AbstractSkullBlock && block instanceof AbstractSkullBlock);
    }
}
