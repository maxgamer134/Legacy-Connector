package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import org.kylebeep.legacyconnector.core.problems.LegacyProblems;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A legacy mod's merchant may hold a trade with an empty stack (an air item or a count of 0: an item its mod failed to register), which the old
 * versions saved and showed as an empty slot. 1.21's offer codec rejects such a trade, and the failure aborts saving the whole entity: the merchant is
 * lost, and one placed by a structure during generation leaves its chunk unfinished (the server waits for it). Those trades, which no player can make,
 * are left out of a legacy merchant's offers before it is saved, logged once per entity type. Vanilla and modern mods' merchants are untouched.
 */
@Mixin(AbstractVillager.class)
public abstract class LegacyMerchantOffersSaveMixin {
    private static final Set<EntityType<?>> LOGGED = ConcurrentHashMap.newKeySet();

    @Shadow protected MerchantOffers offers;

    @Inject(method = "addAdditionalSaveData", at = @At("HEAD"))
    private void legacyconnector$dropEmptyOffers(CompoundTag tag, CallbackInfo ci) {
        AbstractVillager self = (AbstractVillager) (Object) this;
        EntityType<?> type = self.getType();
        if (!LegacyProblems.isLegacyNamespace(BuiltInRegistries.ENTITY_TYPE.getKey(type).getNamespace())) return;
        // the save reads getOffers(), which makes the trades on first use (updateTrades): the same list, made here first
        MerchantOffers list = offers != null ? offers : self.getOffers();
        if (list == null || list.isEmpty()) return;
        int before = list.size();
        list.removeIf(LegacyMerchantOffersSaveMixin::unsaveable);
        if (list.size() != before && LOGGED.add(type)) {
            LoggerFactory.getLogger("LegacyConnector/Merchants").warn("Legacy merchant {} had {} trade(s) with an empty item (air or a count of 0,"
                    + " often an item its mod did not register); Minecraft 1.21.1 cannot save them, they are left out", BuiltInRegistries.ENTITY_TYPE.getKey(type),
                    before - list.size());
        }
    }

    private static boolean unsaveable(MerchantOffer offer) {
        if (offer == null || offer.getResult().isEmpty()) return true;
        var cost = offer.getItemCostA();
        if (cost.count() < 1 || cost.item().value() == net.minecraft.world.item.Items.AIR) return true;
        return offer.getItemCostB().map(b -> b.count() < 1 || b.item().value() == net.minecraft.world.item.Items.AIR).orElse(false);
    }
}
