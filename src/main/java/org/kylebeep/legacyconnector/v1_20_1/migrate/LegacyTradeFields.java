package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.trading.VillagerTrades;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.SuspiciousStewEffects;

/**
 * Field reads of the vanilla trade listings whose 1.20.1 fields 1.21.1 folded into other values (an item and a count into an {@code ItemCost} or a
 * stack, one effect into {@code SuspiciousStewEffects}, the decoration enum into a holder). Mods that write their trades to a config file read them
 * this way (a codec getter per field); a missing field would read null and fail the encoding.
 */
public final class LegacyTradeFields {
    private LegacyTradeFields() {}

    /** {@code EmeraldForItems.item}: the item the villager buys. */
    public static Item emeraldForItemsItem(VillagerTrades.EmeraldForItems listing) {
        return listing.itemStack.item().value();
    }

    /** {@code EmeraldForItems.cost}: how many of it. */
    public static int emeraldForItemsCost(VillagerTrades.EmeraldForItems listing) {
        return listing.itemStack.count();
    }

    /** {@code SuspiciousStewForEmerald.effect}: the (first) effect of the stew, null when it has none. */
    public static MobEffect stewEffect(VillagerTrades.SuspiciousStewForEmerald listing) {
        SuspiciousStewEffects.Entry first = firstStewEffect(listing);
        return first == null ? null : first.effect().value();
    }

    /** {@code SuspiciousStewForEmerald.duration}: the (first) effect's duration in ticks. */
    public static int stewDuration(VillagerTrades.SuspiciousStewForEmerald listing) {
        SuspiciousStewEffects.Entry first = firstStewEffect(listing);
        return first == null ? 0 : first.duration();
    }

    private static SuspiciousStewEffects.Entry firstStewEffect(VillagerTrades.SuspiciousStewForEmerald listing) {
        var effects = listing.effects.effects();
        return effects.isEmpty() ? null : effects.get(0);
    }

    /** {@code TreasureMapForEmeralds.destinationType}: the legacy enum constant of the decoration. */
    public static LegacyMapDecorationType treasureMapDecoration(VillagerTrades.TreasureMapForEmeralds listing) {
        return LegacyMapDecorationType.of(listing.destinationType);
    }
}
