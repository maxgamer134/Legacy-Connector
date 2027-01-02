package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.world.item.Item;
import net.neoforged.fml.ModLoadingContext;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime;

/**
 * Whose tool with a tier of no uses is being made ({@code TieredItemZeroUsesMixin}). Only a translated mod's item gets the 1.20.1 meaning (no durability).
 * A native NeoForge mod's keeps 1.21.1's {@code max_damage} 0 and {@code damage} 0: NeoForge Tinkers' answers the maximum damage from the stack's stats,
 * and without those two components its tools had none (not damageable, never picked by Mending).
 */
public final class ZeroUsesTier1201 {
    private ZeroUsesTier1201() {}

    /** True when a translated mod makes the item: its code is on the stack, or it is the mod registering now (a bare {@code SwordItem::new}). */
    public static boolean madeByTranslatedMod() {
        if (LegacyCallers.calledFromTranslatedJar()) return true;
        var context = ModLoadingContext.get();
        return context != null && Forge1201Runtime.contentModIds().contains(context.getActiveNamespace());
    }

    /** {@code Item.Properties.durability(uses)} as the constructor of a {@code TieredItem} calls it, for a translated mod's item or another's. */
    public static Item.Properties durability(Item.Properties properties, int uses, boolean translated) {
        return uses > 0 || !translated ? properties.durability(uses) : MiscCompat.durability(properties, 0);
    }
}
