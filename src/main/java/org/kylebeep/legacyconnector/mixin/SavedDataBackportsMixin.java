package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.storage.SavedDataStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Stacks of the copies in what a mod or the game keeps for the whole world (compat/backport), and a list of the loaded data that generation threads may
 * use too: old generators load and store their structures while they make a chunk, and the server thread may be saving the list then.
 */
@Mixin(SavedDataStorage.class)
public abstract class SavedDataBackportsMixin {
    @Shadow
    @Final
    private HolderLookup.Provider registries;

    @Shadow
    @Final
    @Mutable
    private java.util.Map<String, net.minecraft.world.level.saveddata.SavedData> cache;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void legacyconnector$sharedCache(CallbackInfo ci) {
        cache = new org.kylebeep.legacyconnector.core.SharedMap<>(cache);
    }

    @Inject(method = "readTagFromDisk", at = @At("RETURN"))
    private void legacyconnector$backports(String name, DataFixTypes fix, int version, CallbackInfoReturnable<CompoundTag> cir) {
        org.kylebeep.legacyconnector.compat.backport.BackportItems.savedData(cir.getReturnValue(), registries);
    }
}
