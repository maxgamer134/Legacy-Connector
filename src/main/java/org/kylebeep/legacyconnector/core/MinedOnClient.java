package org.kylebeep.legacyconnector.core;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A hosted item whose legacy class has an {@code onBlockDestroyed} of its own. 1.7.10's and 1.12.2's {@code PlayerControllerMP} called it on the client as
 * well when a survival player broke a block (1.12.2 before the block went, 1.7.10 after it); today only the server tells the item.
 */
public interface MinedOnClient {
    enum When {
        /** Not asked: the legacy item leaves it to the game. */
        NEVER, BEFORE_REMOVAL, AFTER_REMOVAL
    }

    When mcc$minedOnClient();

    /** The held stack was used up by the call: empties the hand and tells the mods. {@code before} is the stack as it was. */
    default void mcc$usedUpOnClient(Player player, ItemStack before) {
        net.neoforged.neoforge.event.EventHooks.onPlayerDestroyItem(player, before, InteractionHand.MAIN_HAND);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }

    /** The client's player breaks {@code state}: tells the held item when this is its moment. */
    static void tell(When now, Player player, boolean creative, Level level, BlockPos pos, BlockState state) {
        if (creative || player == null) return;
        ItemStack held = player.getMainHandItem();
        if (held.isEmpty() || !(held.getItem() instanceof MinedOnClient item) || item.mcc$minedOnClient() != now) return;
        ItemStack before = held.copy();
        try {
            held.getItem().mineBlock(held, level, state, pos, player);
        } catch (RuntimeException | LinkageError e) {
            org.kylebeep.legacyconnector.core.degraded.LegacyCall.failed("onBlockDestroyed", item, e, null);
            return;
        }
        if (held.isEmpty()) item.mcc$usedUpOnClient(player, before);
    }
}
