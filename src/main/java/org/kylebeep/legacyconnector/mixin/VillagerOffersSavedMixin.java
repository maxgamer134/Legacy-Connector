package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.trading.MerchantOffers;
import org.kylebeep.legacyconnector.v1_12_2.entity.VillagerTrades1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VillagerBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Up to 1.12.2 a villager made its trades when a player first asked for them, and saving wrote them only when they were there ({@code EntityVillager.writeEntityToNBT});
 * today's game makes them to save them. While a world closes a mod may have put away what its trades are made from: such a villager was saved without them for good.
 */
@Mixin(AbstractVillager.class)
public abstract class VillagerOffersSavedMixin {
    @WrapOperation(method = "addAdditionalSaveData", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/npc/villager/AbstractVillager;getOffers()Lnet/minecraft/world/item/trading/MerchantOffers;"), require = 0)
    private MerchantOffers legacyconnector$onlyOffersThatAreThere(AbstractVillager self, Operation<MerchantOffers> original) {
        if (self.offers == null && self instanceof Villager villager && (VillagerBridge.tradesOfMods(villager) || VillagerTrades1122.tradesOfMods(villager))) {
            return new MerchantOffers();
        }
        return original.call(self);
    }
}
