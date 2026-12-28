package org.kylebeep.legacyconnector.core;

import java.util.Objects;
import net.minecraft.core.component.predicates.DataComponentPredicate;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.trading.ItemCost;
import org.kylebeep.legacyconnector.core.data.CompatComponents;

/**
 * The price of a trade as the old versions compared it. The window shows the mod's own stack in all of them; what it takes differs:
 * up to 1.7.10 every stack of the item, whatever its number and tag ({@code MerchantRecipeList.canRecipeBeUsed}); from 1.8 to 1.20.1 the same item with the
 * same damage whose tag holds at least the price's ({@code areItemStacksExactlyEqual}, {@code MerchantOffer.isRequiredItem}). 1.21.1 asks for equal
 * components and builds the shown stack from them, so the rule travels among them (the trade is saved and sent whole) and is left out of the shown stack.
 */
public final class OldTradeCosts {
    private OldTradeCosts() {}

    private static final int ANY_KIND = 1;
    private static final int TAG_HELD = 2;

    /** Up to 1.7.10: any stack of the item. */
    public static ItemCost anyKind(ItemStack stack) {
        return cost(stack, ANY_KIND);
    }

    /** 1.8 to 1.20.1: the item in the same condition, its tag holding the price's. */
    public static ItemCost tagHeld(ItemStack stack) {
        return cost(stack, stack.isDamageableItem() || stack.has(DataComponents.CUSTOM_DATA) ? TAG_HELD : 0);
    }

    private static ItemCost cost(ItemStack stack, int rule) {
        var wanted = DataComponentPredicate.builder();
        for (var e : stack.getComponentsPatch().entrySet()) e.getValue().ifPresent(value -> expect(wanted, e.getKey(), value));
        if (rule != 0) wanted.expect(CompatComponents.TRADE_RULE, rule);
        return new ItemCost(stack.typeHolder(), Math.max(1, stack.getCount()), wanted.build());
    }

    @SuppressWarnings("unchecked")
    private static <T> void expect(DataComponentPredicate.Builder wanted, DataComponentType<T> type, Object value) {
        wanted.expect(type, (T) value);
    }

    /** Whether an old trade takes the stack; {@code own} is the game's answer, which stands for every other trade. */
    public static boolean takes(ItemCost cost, ItemStack given, boolean own) {
        var rule = cost.components().asPatch().getPatch(CompatComponents.TRADE_RULE);
        if (rule == null || rule.isEmpty() || given.isEmpty()) return own;
        ItemStack price = cost.itemStack();
        if (rule.get() == ANY_KIND) return given.is(price.getItem()) || legacyItem(given) == legacyItem(price);
        if (!given.is(price.getItem()) || price.isDamageableItem() && given.getDamageValue() != price.getDamageValue()) return false;
        for (var e : price.getComponentsPatch().entrySet()) {
            if (e.getKey() == DataComponents.DAMAGE || e.getKey() == CompatComponents.TRADE_RULE || e.getValue().isEmpty()) continue;
            boolean held = e.getKey() == DataComponents.CUSTOM_DATA ? NbtUtils.compareNbt(tag(price), tag(given), false)
                    : Objects.equals(e.getValue().get(), given.get(e.getKey()));
            if (!held) return false;
        }
        return true;
    }

    /** The stack the window shows, without the rule. */
    public static ItemStack shown(ItemStack stack) {
        stack.remove(CompatComponents.TRADE_RULE);
        return stack;
    }

    private static CompoundTag tag(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    /** The subtypes of a 1.7.10 item are items of their own here; the mod has one. */
    private static Object legacyItem(ItemStack stack) {
        var legacy = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack);
        var item = legacy == null ? null : legacy.getItem();
        return item == null ? stack.getItem() : item;
    }
}
