package org.kylepitcock.legacyconnector.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.trading.MerchantOffers;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyNbtHooks1201;
import org.spongepowered.asm.mixin.Mixin;

/** The work point of 1.20.1's {@code MerchantOffers(CompoundTag)} ({@code K} row), called after a villager read its offers ({@code Merchant1201}). */
@Mixin(value = MerchantOffers.class, priority = 100)
public abstract class LegacyMerchantOffersMethodsMixin implements LegacyNbtHooks1201.Loaded {
    @Override
    public void lc$loaded(CompoundTag tag) {
    }
}
