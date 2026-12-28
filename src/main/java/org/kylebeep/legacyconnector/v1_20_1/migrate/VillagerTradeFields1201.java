package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.reflect.Field;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.trading.VillagerTrades;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SuspiciousStewEffects;
import net.minecraft.world.item.trading.ItemCost;
import net.neoforged.fml.util.ObfuscationReflectionHelper;

/**
 * Fields of the vanilla trade listings ({@code VillagerTrades.EmeraldForItems}, ...) that 1.20.5 folded into item costs and stacks, read the 1.20.1 way: a
 * plain read of the old field and a mixin {@code @Accessor} of it (mc-calls {@code $get$} rows) both land here. The 1.21.1 fields are private: each is
 * looked up once.
 */
public final class VillagerTradeFields1201 {
    private VillagerTradeFields1201() {}

    private static final Field EMERALD_FOR_ITEMS_COST = field(VillagerTrades.EmeraldForItems.class, "itemStack");
    private static final Field TO_ITEMS_FROM = field(VillagerTrades.ItemsAndEmeraldsToItems.class, "fromItem");
    private static final Field TO_ITEMS_TO = field(VillagerTrades.ItemsAndEmeraldsToItems.class, "toItem");
    private static final Field FOR_EMERALDS_STACK = field(VillagerTrades.ItemsForEmeralds.class, "itemStack");
    private static final Field STEW_EFFECTS = field(VillagerTrades.SuspiciousStewForEmerald.class, "effects");

    private static Field field(Class<?> owner, String name) {
        try {
            return ObfuscationReflectionHelper.findField(owner, name);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static Object read(Field f, Object owner) {
        if (f == null || owner == null) return null;
        try {
            return f.get(owner);
        } catch (IllegalAccessException e) {
            return null;
        }
    }

    /** {@code EmeraldForItems.item} (1.21.1: the item of its cost). */
    public static Item emeraldForItemsItem(Object trade) {
        return read(EMERALD_FOR_ITEMS_COST, trade) instanceof ItemCost c ? c.item().value() : net.minecraft.world.item.Items.AIR;
    }

    /** {@code EmeraldForItems.cost} (1.21.1: the count of its cost). */
    public static int emeraldForItemsCost(Object trade) {
        return read(EMERALD_FOR_ITEMS_COST, trade) instanceof ItemCost c ? c.count() : 0;
    }

    /** {@code ItemsAndEmeraldsToItems.fromItem} (an ItemStack in 1.20.1, an ItemCost in 1.21.1). */
    public static ItemStack toItemsFromItem(Object trade) {
        return read(TO_ITEMS_FROM, trade) instanceof ItemCost c ? c.itemStack() : ItemStack.EMPTY;
    }

    /** {@code ItemsAndEmeraldsToItems.fromCount} (1.21.1: the count of the cost). */
    public static int toItemsFromCount(Object trade) {
        return read(TO_ITEMS_FROM, trade) instanceof ItemCost c ? c.count() : 0;
    }

    /** {@code ItemsAndEmeraldsToItems.toCount} (1.21.1: the count of the result stack). */
    public static int toItemsToCount(Object trade) {
        return read(TO_ITEMS_TO, trade) instanceof ItemStack s ? s.getCount() : 0;
    }

    /** {@code ItemsForEmeralds.numberOfItems} (1.21.1: the count of the sold stack). */
    public static int forEmeraldsNumberOfItems(Object trade) {
        return read(FOR_EMERALDS_STACK, trade) instanceof ItemStack s ? s.getCount() : 0;
    }

    /** {@code SuspiciousStewForEmerald.effect} (1.21.1: a list of effects; the first one). */
    public static MobEffect stewEffect(Object trade) {
        return read(STEW_EFFECTS, trade) instanceof SuspiciousStewEffects e && !e.effects().isEmpty() ? e.effects().get(0).effect().value() : MobEffects.MOVEMENT_SPEED.value();
    }

    /** {@code SuspiciousStewForEmerald.duration} (1.21.1: the first effect's duration). */
    public static int stewDuration(Object trade) {
        return read(STEW_EFFECTS, trade) instanceof SuspiciousStewEffects e && !e.effects().isEmpty() ? e.effects().get(0).duration() : 0;
    }
}
