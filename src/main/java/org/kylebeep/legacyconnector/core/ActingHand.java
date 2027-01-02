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
    /** {@code slot}: the one selected when the code began; a mod may select another. */
    private record Acting(Player player, InteractionHand hand, int slot, boolean oneHanded) {}

    private static final ThreadLocal<Acting> NOW = new ThreadLocal<>();

    private ActingHand() {}

    /** Runs an item's own code, called for what {@code player} holds in {@code hand}. While {@link OffHandUse} runs, that item lies in the main hand's slot. */
    public static <T> T with(Player player, InteractionHand given, Supplier<T> code) {
        InteractionHand hand = player != null && OffHandUse.running(player) ? InteractionHand.MAIN_HAND : given;
        Acting before = NOW.get();
        NOW.set(new Acting(player, hand, player == null ? -1 : player.getInventory().selected, false));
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

    /** The hand of the item {@code player} uses for a while (a bow, food); at the very start the one that holds {@code stack}. */
    public static InteractionHand using(Player player, ItemStack stack) {
        return player.isUsingItem() ? player.getUsedItemHand() : holding(player, stack);
    }

    /** The hand a mod means that empties the hand of {@code player}; {@code usedUp} is the stack it is about, null when the mod does not say. */
    public static InteractionHand of(Player player, ItemStack usedUp) {
        ItemStack main = player.getMainHandItem(), off = player.getOffhandItem();
        if (usedUp != null && usedUp != ItemStack.EMPTY) {
            if (main == usedUp) return InteractionHand.MAIN_HAND;
            if (off == usedUp) return InteractionHand.OFF_HAND;
        }
        Acting now = NOW.get();
        if (now != null && now.player() == player) return now.hand();
        return UsedUpHand.keeps(off) && !UsedUpHand.keeps(main) ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
    }

    /**
     * The slot that stands for the off hand while an item there runs its code, else -1: the old game's held item was the one in use, and its slot the selected
     * one. Code that reads the held item meets the item it runs for, and what it writes back does not go over the main hand's.
     */
    public static int offSlot(Player player) {
        Acting now = NOW.get();
        return now != null && player != null && now.player() == player && now.hand() == InteractionHand.OFF_HAND ? now.slot() : -1;
    }

    /** Whether the code of this thread runs for an item in the off hand. */
    public static boolean offHandActs() {
        Acting now = NOW.get();
        return now != null && now.hand() == InteractionHand.OFF_HAND;
    }

    /**
     * A handler of a mod that knows one hand (1.8.9) begins in an event about the off hand's item; handlers of 1.9 and newer get the same event and know both.
     *
     * @return what {@link #leaveOneHanded} takes back, null when the event is about no item in the off hand
     */
    public static Object enterOneHanded() {
        Acting now = NOW.get();
        if (now == null || now.hand() != InteractionHand.OFF_HAND || now.slot() < 0) return null;
        NOW.set(new Acting(now.player(), now.hand(), now.slot(), true));
        return now;
    }

    public static void leaveOneHanded(Object entered) {
        NOW.set((Acting) entered);
    }

    /** {@link #offSlot} for the 1.12.2 classes, which mods of both kinds use: only while a handler of a mod that knows one hand runs. */
    public static int oneHandedSlot(Player player) {
        Acting now = NOW.get();
        return now != null && now.oneHanded() ? offSlot(player) : -1;
    }

    /** Whether the held item of {@code player} is the off hand's now ({@link #offSlot}). */
    public static boolean heldIsOff(Player player) {
        int slot = offSlot(player);
        return slot >= 0 && slot == player.getInventory().selected;
    }
}
