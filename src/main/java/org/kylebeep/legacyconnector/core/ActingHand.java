package org.kylebeep.legacyconnector.core;

import java.util.function.Supplier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * The hand whose item runs a mod's code on this thread. Up to 1.8.9 a player had one hand, and a mod that used its item up emptied "the" hand; today the item
 * may have been used from the off hand, and the main hand holds something else.
 */
public final class ActingHand {
    private record Acting(Player player, InteractionHand hand) {}

    private static final ThreadLocal<Acting> NOW = new ThreadLocal<>();

    private ActingHand() {}

    /** Runs an item's own code, called for what {@code player} holds in {@code hand}. */
    public static <T> T with(Player player, InteractionHand hand, Supplier<T> code) {
        Acting before = NOW.get();
        NOW.set(new Acting(player, hand));
        try {
            return code.get();
        } finally {
            if (before == null) NOW.remove();
            else NOW.set(before);
        }
    }

    /** The hand that holds this very stack; the main hand when it is in neither. */
    public static InteractionHand holding(Player player, ItemStack stack) {
        return player.getMainHandItem() != stack && player.getOffhandItem() == stack ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
    }

    /** The hand a mod means that empties the hand of {@code player}; {@code usedUp} is the stack it is about, null when the mod does not say. */
    public static InteractionHand of(Player player, ItemStack usedUp) {
        ItemStack main = player.getMainHandItem(), off = player.getOffhandItem();
        if (usedUp != null && usedUp != ItemStack.EMPTY) {
            if (main == usedUp) return InteractionHand.MAIN_HAND;
            if (off == usedUp) return InteractionHand.OFF_HAND;
        }
        boolean mainUsedUp = UsedUpHand.keeps(main);
        if (mainUsedUp != UsedUpHand.keeps(off)) return mainUsedUp ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        Acting now = NOW.get();
        return now != null && now.player() == player ? now.hand() : InteractionHand.MAIN_HAND;
    }
}
