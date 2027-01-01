package org.kylebeep.legacyconnector.v1_12_2.adapter;

import legacyconnector.v1_12_2.net.minecraft.item.Item;
import org.kylebeep.legacyconnector.core.LegacyConfig;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.kylebeep.legacyconnector.v1_12_2.Assets1122;

/**
 * 1.8.9 had no attack cooldown and no sweep, but its mods run on 1.12.2's item classes, which have both. With {@code items.modernCombat = false} the
 * weapons of a 1.8 mod fight as in their game, like those of 1.7.10; mods made for 1.9 on keep what they were made with.
 */
public final class OldCombat189 {
    private OldCombat189() {}

    /** Whether the item is a 1.8 mod's and the player wants the old combat: a class of the mod's, or one of the game's that the mod registered. */
    public static boolean fights(Item item) {
        return !LegacyConfig.modernWeaponCombat() && made(item);
    }

    /** Whether a mob's sword lacks the point 1.9 took off for the cooldown ({@code ItemSword.mcc$oldPoint}). */
    public static boolean loweredSword(net.minecraft.world.item.ItemStack tool) {
        return LegacyConfig.modernWeaponCombat() && tool.getItem() instanceof Legacy1122Item item
                && item.legacy() instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemSword sword && made(sword);
    }

    private static boolean made(Item item) {
        if (item == null) return false;
        if (LegacyCallers.sourceVersion(item.getClass()).startsWith("1.8")) return true;
        var name = item.getRegistryName();
        return name != null && Assets1122.source189(name.getNamespace());
    }
}
