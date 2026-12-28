package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.item.trading.MerchantOffers;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ClientOffers1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 1.20.1's {@code getOffers()} on the client for a translated 1.20.1 merchant: the list, built by {@code updateTrades()} when there is none ({@link ClientOffers1201}). */
@Mixin(AbstractVillager.class)
public abstract class AbstractVillagerClientOffers1201Mixin {
    @Shadow
    protected MerchantOffers offers;

    @Shadow
    protected abstract void updateTrades();

    @Inject(method = "getOffers", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$clientOffers1201(CallbackInfoReturnable<MerchantOffers> cir) {
        AbstractVillager self = (AbstractVillager) (Object) this;
        if (!self.level().isClientSide() || !ClientOffers1201.legacyMerchant(self.getClass())) return;
        if (offers == null) {
            offers = new MerchantOffers();
            updateTrades();
        }
        cir.setReturnValue(offers);
    }
}
