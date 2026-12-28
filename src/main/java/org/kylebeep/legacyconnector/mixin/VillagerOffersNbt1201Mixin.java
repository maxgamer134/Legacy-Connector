package org.kylebeep.legacyconnector.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import org.kylebeep.legacyconnector.v1_20_1.migrate.Merchant1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Where a villager's offers are read and written: the put-back NBT work points of the offers ({@link Merchant1201}). */
@Mixin(AbstractVillager.class)
public abstract class VillagerOffersNbt1201Mixin {
    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void legacyconnector$offersLoaded(CompoundTag tag, CallbackInfo ci) {
        Merchant1201.loaded(((AbstractVillager) (Object) this).offers, tag);
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void legacyconnector$offersSaved(CompoundTag tag, CallbackInfo ci) {
        Merchant1201.saved(((AbstractVillager) (Object) this).offers, tag);
    }
}
