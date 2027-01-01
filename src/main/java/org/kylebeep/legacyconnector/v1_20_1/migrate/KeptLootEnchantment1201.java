package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.enchantment.Enchantment;

/**
 * The enchantment of a loot function or condition a mod keeps (a static {@code ApplyBonusCount.addOreBonusCount(Enchantments.BLOCK_FORTUNE).build()}, applied
 * by the mod itself). Before 1.21 an enchantment was one object for good; now each world has its own, and a tool is asked for its level by identity, so the
 * kept one, of an earlier world or of none, was never on the tool. When the loot rolls, the one of the same name in this world is asked for.
 */
public final class KeptLootEnchantment1201 {
    private KeptLootEnchantment1201() {}

    public static Holder<Enchantment> in(RegistryAccess world, Holder<Enchantment> kept) {
        var key = kept.unwrapKey();
        if (key.isEmpty() || world != null) return kept;
        var enchantments = world.registry(Registries.ENCHANTMENT);
        if (enchantments.isEmpty()) return kept;
        var own = enchantments.get().getHolder(key.get());
        return own.isPresent() ? own.get() : kept;
    }
}
