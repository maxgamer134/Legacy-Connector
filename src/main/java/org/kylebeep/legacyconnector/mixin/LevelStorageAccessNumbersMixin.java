package org.kylebeep.legacyconnector.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.kylebeep.legacyconnector.core.numbers.SavedNumbers;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Old blocks' and items' numbers go into every {@code level.dat} the game writes, also of a world it did not open. */
@Mixin(LevelStorageSource.LevelStorageAccess.class)
public abstract class LevelStorageAccessNumbersMixin {
    @Shadow
    @Final
    LevelStorageSource.LevelDirectory levelDirectory;

    /** Where the file goes is known here, what the loader and the layer add to it is not made yet. */
    @Inject(method = "saveDataTag(Lnet/minecraft/core/RegistryAccess;Lnet/minecraft/world/level/storage/WorldData;Lnet/minecraft/nbt/CompoundTag;)V", at = @At("HEAD"))
    private void legacyconnector$writing(net.minecraft.core.RegistryAccess registries, net.minecraft.world.level.storage.WorldData data, CompoundTag player, CallbackInfo ci) {
        org.kylebeep.legacyconnector.core.UnreadWorld.writing(levelDirectory.path());
    }

    @Inject(method = "saveLevelData", at = @At("HEAD"))
    private void legacyconnector$numbers(CompoundTag tag, CallbackInfo ci) {
        SavedNumbers.onLevelWrite(tag, levelDirectory.dataFile());
        org.kylebeep.legacyconnector.core.original.OriginalIds.onLevelWrite(tag, levelDirectory.dataFile());
        org.kylebeep.legacyconnector.core.WorldNotes.onLevelWrite(tag, levelDirectory.path(),
                net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer() != null);
    }
}
