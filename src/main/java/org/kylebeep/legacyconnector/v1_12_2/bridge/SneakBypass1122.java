package org.kylebeep.legacyconnector.v1_12_2.bridge;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockItem;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item;

/**
 * Forge 1.12.2's {@code PlayerInteractionManager.processRightClickBlock} asked the held items {@code doesSneakBypassUse} at every click on a block, sneaking
 * or not; mods note the click there. Today's server asks only for a sneaking player with something in hand. The answer matters then alone, so for the
 * other clicks the items are only asked.
 */
public final class SneakBypass1122 {
    private SneakBypass1122() {}

    public static void ask(Player player, Level level, BlockPos pos) {
        ItemStack main = player.getMainHandItem(), off = player.getOffhandItem();
        if (!own(main) && !own(off)) return;
        if (player.isSecondaryUseActive()) return; // the game asks itself: one of the hands holds something
        if (main.doesSneakBypassUse(level, pos, player)) off.doesSneakBypassUse(level, pos, player);
    }

    private static boolean own(ItemStack stack) {
        return !stack.isEmpty() && (stack.getItem() instanceof Legacy1122Item item && item.mcc$ownSneakBypass()
                || stack.getItem() instanceof Legacy1122BlockItem block && block.mcc$ownSneakBypass());
    }
}
