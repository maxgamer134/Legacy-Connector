package org.kylebeep.legacyconnector.mixin;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.npc.villager.Villager;
import org.kylebeep.legacyconnector.v1_12_2.entity.Professions1122;
import org.kylebeep.legacyconnector.v1_12_2.entity.VillagerTrades1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VillagerBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Forge 1.7.10 ran the trade handlers for each villager as it made its trades, and 1.8 to 1.12.2 gave each villager a career; NeoForge's trade event is
 * per profession, at load.
 */
@Mixin(Villager.class)
public abstract class VillagerOffersHookMixin {
    @Inject(method = "updateTrades", at = @At("TAIL"), require = 0)
    private void legacyconnector$legacyTradeHandlers(CallbackInfo ci) {
        VillagerBridge.offersMade((Villager) (Object) this);
        VillagerTrades1122.offersMade((Villager) (Object) this);
    }

    /** 1.8 to 1.12.2 named a villager after its career, of which a mod's profession can have several. */
    @Inject(method = "getTypeName", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$careerName(CallbackInfoReturnable<Component> cir) {
        Component name = Professions1122.name((Villager) (Object) this);
        if (name != null) cir.setReturnValue(name);
    }
}
