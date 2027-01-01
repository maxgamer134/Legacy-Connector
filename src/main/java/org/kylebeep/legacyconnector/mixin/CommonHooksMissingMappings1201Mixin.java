package org.kylebeep.legacyconnector.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.WorldData;
import net.neoforged.neoforge.common.CommonHooks;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MissingMappings1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Forge 1.20.1 read and wrote a registry snapshot with {@code level.dat} at these two points, and posted the missing-mappings event from it before any
 * chunk loaded; NeoForge 1.21.1 reads and writes only the mod list here. {@link MissingMappings1201} does the rest,
 * {@code MissingContent} the same for the mods of 1.7.10 to 1.12.2.
 */
@Mixin(CommonHooks.class)
public abstract class CommonHooksMissingMappings1201Mixin {
    @Inject(method = "readAdditionalLevelSaveData", at = @At("HEAD"))
    private static void legacyconnector$missingMappings(CompoundTag rootTag, LevelStorageSource.LevelDirectory levelDirectory, CallbackInfo ci) {
        org.kylebeep.legacyconnector.core.WorldQuestion.begin();
        org.kylebeep.legacyconnector.core.OriginalWorld.onLevelRead(rootTag, levelDirectory.path());
        org.kylebeep.legacyconnector.core.original.OriginalIds.onLevelRead(rootTag, levelDirectory.dataFile());
        MissingMappings1201.onLevelRead(rootTag);
        // Forge's id mapping event, posted at the end of the same step
        org.kylebeep.legacyconnector.v1_20_1.migrate.IdMappings1201.onLevelRead();
        org.kylebeep.legacyconnector.core.UnitWorlds.onLevelRead(rootTag, levelDirectory.path());
        org.kylebeep.legacyconnector.core.MissingContent.onLevelRead(rootTag);
        org.kylebeep.legacyconnector.core.AbsentBlocks.onLevelRead(rootTag);
        org.kylebeep.legacyconnector.core.WorldNotes.onLevelRead(rootTag, levelDirectory.path());
        org.kylebeep.legacyconnector.core.numbers.SavedNumbers.onLevelRead(rootTag, levelDirectory.dataFile());
        org.kylebeep.legacyconnector.core.UnreadWorld.onLevelRead(levelDirectory.path());
    }

    @Inject(method = "writeAdditionalLevelSaveData", at = @At("TAIL"))
    private static void legacyconnector$registrySnapshot(WorldData worldData, CompoundTag levelTag, CallbackInfo ci) {
        if (org.kylebeep.legacyconnector.core.UnreadWorld.keep(levelTag)) return;
        MissingMappings1201.onLevelWrite(levelTag);
        org.kylebeep.legacyconnector.core.MissingContent.onLevelWrite(levelTag);
        org.kylebeep.legacyconnector.core.AbsentBlocks.onLevelWrite(levelTag);
        org.kylebeep.legacyconnector.core.UnitWorlds.onLevelWrite(levelTag);
    }
}
