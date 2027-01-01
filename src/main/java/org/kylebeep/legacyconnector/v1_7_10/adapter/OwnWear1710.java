package org.kylebeep.legacyconnector.v1_7_10.adapter;

import java.util.function.IntUnaryOperator;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.kylebeep.legacyconnector.core.LargeHits;
import org.kylebeep.legacyconnector.core.degraded.LegacyCall;
import org.kylebeep.legacyconnector.util.OwnMethods;

/**
 * The game's own wear ({@code ItemStack.hurtAndBreak}: worn armor, dispensers, other mods) on a hosted 1.7.10 item. 1.7.10 had one way for all wear,
 * {@code attemptDamageItem}: it asked the item for its damage, handed it the new one, read it again and broke the stack when that was past the maximum. The
 * modern game keeps the number in the stack and breaks it by the sum, which is the same for an item that leaves its damage to the game: those are not
 * touched. It never asked a class with a {@code getDamage} or {@code setDamage} of its own, and took nothing from an item whose maximum only the stack knows.
 */
public final class OwnWear1710 {
    private static final int BROKE = Integer.MAX_VALUE, STAYS = Integer.MIN_VALUE;

    private static final ClassValue<Boolean> OWN = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && c != Item.class; c = c.getSuperclass()) {
                if (OwnMethods.declaresAny(c, m -> !m.isStatic() && (m.name().equals("getDamage") && m.desc().equals(GET) || m.name().equals("setDamage") && m.desc().equals(SET)))) {
                    return true;
                }
            }
            return false;
        }
    };
    private static final String GET = "(" + ItemStack.class.descriptorString() + ")I", SET = "(" + ItemStack.class.descriptorString() + "I)V";

    private OwnWear1710() {}

    /** Whether the item's class answers or takes its damage itself. */
    public static boolean keepsItself(Item legacy) {
        return legacy != null && OWN.get(legacy.getClass());
    }

    /** {@link LargeHits#left} for a stack in {@code hurtAndBreak}, which adds the damage a hosted item has: never more than that sum can hold. */
    public static int left(net.minecraft.world.item.ItemStack stack, int amount, IntUnaryOperator unbreaking) {
        if (!(stack.getItem() instanceof LegacyItemHolder)) return unbreaking.applyAsInt(amount);
        return Math.min(LargeHits.left(amount, unbreaking), Integer.MAX_VALUE - Math.max(0, damage(stack, stack.getDamageValue())));
    }

    /** The 1.7.10 stack to wear in place of the modern one, or null where the game's own wear does the same (or nothing wears the stack). */
    public static ItemStack view(net.minecraft.world.item.ItemStack stack) {
        if (!(stack.getItem() instanceof LegacyItemHolder holder) || !(holder.legacyItem() instanceof Item legacy)) return null;
        if (!keepsItself(legacy) && stack.isDamageableItem()) return null;
        try {
            ItemStack view = ItemStack.mcc$wrap(stack);
            return view != null && view.isItemStackDamageable() ? view : null;
        } catch (RuntimeException | LinkageError e) {
            return LegacyCall.failed("getMaxDamage", legacy, e, null);
        }
    }

    /** The damage the stack has before a use: what the item says, where it is asked. */
    public static int damage(net.minecraft.world.item.ItemStack stack, int stored) {
        ItemStack view = view(stack);
        if (view == null) return stored;
        try {
            return view.getItemDamage();
        } catch (RuntimeException | LinkageError e) {
            return LegacyCall.failed("getDamage", view.getItem(), e, stored);
        }
    }

    /**
     * Wears the stack by the points left after Unbreaking, as the end of {@code attemptDamageItem}. The game compares the answer with the maximum:
     * {@link #BROKE} is past every maximum and {@link #STAYS} short of it; {@code sum}, where the wear is the game's.
     */
    public static int wear(net.minecraft.world.item.ItemStack stack, int sum, int amount) {
        ItemStack view = view(stack);
        if (view == null) return sum;
        Item legacy = view.getItem();
        try {
            boolean broke = view.mcc$wearTo((long) view.getItemDamage() + amount);
            if (broke && stack.getCount() > 1) view.mcc$clearDamage(); // the next of the stack is a whole one
            return broke ? BROKE : STAYS;
        } catch (RuntimeException | LinkageError e) {
            return LegacyCall.failed("setDamage", legacy, e, STAYS);
        }
    }

    /** Whether the game still has to store {@code damage}: not where {@link #wear} did. */
    public static boolean stores(net.minecraft.world.item.ItemStack stack, int damage) {
        return damage != STAYS && (damage != BROKE || view(stack) == null);
    }
}
