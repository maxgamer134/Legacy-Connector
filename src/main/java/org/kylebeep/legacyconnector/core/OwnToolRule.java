package org.kylebeep.legacyconnector.core;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A hosted block that says itself which tools are right for it (Forge's {@code isToolEffective}). {@code ItemTool} asked it before anything else and dug at its
 * material's speed on a yes; the game's tools now read tags, which hold no answer of a mod's code. A no changes nothing: the tool had its own list of blocks then.
 */
public interface OwnToolRule {
    /** Whether the block's own code names a class of this tool. */
    boolean mcc$rightTool(BlockState state, ItemStack tool);

    /** The speed of {@code tool} on {@code state}, {@code speed} being the game's answer. */
    static float speed(ItemStack tool, BlockState state, float speed) {
        if (!(state.getBlock() instanceof OwnToolRule block) || !(tool.getItem() instanceof TieredItem item)) return speed;
        float full = item.getTier().getSpeed();
        return full > speed && block.mcc$rightTool(state, tool) ? full : speed;
    }
}
