package org.kylebeep.legacyconnector.v1_12_2.adapter;

import java.util.function.IntUnaryOperator;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.core.LargeHits;

/**
 * A hosted item whose class may answer {@code getMaxDamage(stack)}, {@code getDamage} or {@code setDamage} itself. 1.12.2's {@code attemptDamageItem} set the damage, read it again and
 * broke the tool when that was past its maximum: one that stops there, or pays with energy, stays. The modern game breaks it by the sum it worked out before.
 */
public interface OwnWear1122 extends org.kylebeep.legacyconnector.core.LegacyDurability.OneMore {
    /** Whether the stack can be damaged though the modern item has no durability: only the legacy item knows its maximum. */
    boolean mcc$damageable(ItemStack stack);

    /** Whether the stack is worn out by the damage it has now; null when the class leaves its damage to the game. */
    Boolean mcc$wornOut(ItemStack stack);

    /** The damage {@code ItemStack.hurtAndBreak} compares with the maximum after it set it: past every maximum, or short of it, for such an item. */
    static int reached(ItemStack stack, int reached) {
        Boolean worn = stack.getItem() instanceof OwnWear1122 item ? item.mcc$wornOut(stack) : null;
        if (worn == null) return reached;
        // 1.12.2 took one off the stack and left the others whole
        if (worn && stack.getCount() > 1) org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.storeDamage(stack, 0);
        return worn ? Integer.MAX_VALUE : Integer.MIN_VALUE;
    }

    static boolean damageable(ItemStack stack) {
        return stack.getItem() instanceof OwnWear1122 item && item.mcc$damageable(stack);
    }

    /** {@link LargeHits#left} for a hosted item's stack in {@code ItemStack.hurtAndBreak}, which adds the damage it has: never more than that sum can hold. */
    static int left(ItemStack stack, int amount, IntUnaryOperator enchantments) {
        if (!(stack.getItem() instanceof OwnWear1122)) return enchantments.applyAsInt(amount);
        return Math.min(LargeHits.left(amount, enchantments), Integer.MAX_VALUE - Math.max(0, stack.getDamageValue()));
    }

    /**
     * The amount to call {@code hurtAndBreak} with. A hosted item gets all of it: one that pays with energy pays for all. For any other item, whose
     * enchantments roll for every point, a very large hit is cut to one that still breaks the stack for certain.
     */
    static int hit(ItemStack stack, int amount) {
        if (amount <= LargeHits.POINTS || stack.getItem() instanceof OwnWear1122) return amount;
        int level = 0;
        for (var e : stack.getTagEnchantments().entrySet()) level = Math.max(level, e.getIntValue());
        long needed = Math.max(0L, (long) stack.getMaxDamage() - stack.getDamageValue());
        return (int) Math.min(amount, Math.max(LargeHits.POINTS, (needed * 4 + 64) * (level + 1L)));
    }
}
