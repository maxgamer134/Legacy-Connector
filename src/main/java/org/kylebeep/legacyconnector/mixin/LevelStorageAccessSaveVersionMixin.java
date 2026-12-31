package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.WorldData;
import org.kylebeep.legacyconnector.core.save.SaveVersion;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The number of the layer's saved data ({@link SaveVersion}): looked at before any other part of the layer reads the world, and written into every {@code level.dat}. */
@Mixin(LevelStorageSource.LevelStorageAccess.class)
public abstract class LevelStorageAccessSaveVersionMixin {
    @Shadow
    @Final
    LevelStorageSource.LevelDirectory levelDirectory;

    @Shadow
    private void checkLock() {
        throw new AssertionError();
    }

    @Inject(method = "readAdditionalLevelSaveData", at = @At("HEAD"))
    private void legacyconnector$beforeRead(boolean fallback, CallbackInfo ci) {
        checkLock(); // as the game does next: a change that was cut short is finished only in a world that is ours
        SaveVersion.beforeRead(levelDirectory.path(), fallback);
    }

    @ModifyArg(method = "readAdditionalLevelSaveData", at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/common/CommonHooks;readAdditionalLevelSaveData(Lnet/minecraft/nbt/CompoundTag;Lnet/minecraft/world/level/storage/LevelStorageSource$LevelDirectory;)V"))
    private CompoundTag legacyconnector$todaysForm(CompoundTag root) {
        return SaveVersion.onLevelRead(root);
    }

    /** The file being written is made from what the game knows; a rename writes what it has read. */
    @Unique
    private boolean legacyconnector$anew;

    @Inject(method = "saveDataTag(Lnet/minecraft/core/RegistryAccess;Lnet/minecraft/world/level/storage/WorldData;Lnet/minecraft/nbt/CompoundTag;)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/storage/LevelStorageSource$LevelStorageAccess;saveLevelData(Lnet/minecraft/nbt/CompoundTag;)V"))
    private void legacyconnector$madeAnew(RegistryAccess registries, WorldData data, CompoundTag player, CallbackInfo ci) {
        legacyconnector$anew = true;
    }

    /** After what the other parts add at the method's head. */
    @Inject(method = "saveLevelData", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/storage/LevelStorageSource$LevelDirectory;path()Ljava/nio/file/Path;", ordinal = 0))
    private void legacyconnector$saveNumber(CompoundTag tag, CallbackInfo ci) {
        boolean anew = legacyconnector$anew;
        legacyconnector$anew = false;
        SaveVersion.onLevelWrite(tag, levelDirectory.path(), anew);
    }
}
