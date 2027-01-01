package org.kylebeep.legacyconnector.mixin;

import java.nio.file.Path;
import net.minecraft.server.packs.repository.Pack;
import org.kylebeep.legacyconnector.core.pack.LegacyFormatPacks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Packs the game finds in a pack folder ({@code resourcepacks/}): one in the pack format of 1.6-1.12 is served through
 * {@link LegacyFormatPacks}, which presents its files the way that version read them (upper-case file names, sound names in the
 * file's own namespace). Modern packs keep the game's own supplier.
 */
@Mixin(targets = "net.minecraft.server.packs.repository.FolderRepositorySource$FolderPackDetector")
public abstract class FolderPackDetectorLegacyFormatMixin {
    @Inject(method = "createZipPack(Ljava/nio/file/Path;)Lnet/minecraft/server/packs/repository/Pack$ResourcesSupplier;", at = @At("RETURN"), cancellable = true, require = 0)
    private void legacyconnector$legacyZip(Path path, CallbackInfoReturnable<Pack.ResourcesSupplier> cir) {
        Pack.ResourcesSupplier adapted = LegacyFormatPacks.adapt(path, cir.getReturnValue());
        if (adapted != cir.getReturnValue()) cir.setReturnValue(adapted);
    }

    @Inject(method = "createDirectoryPack(Ljava/nio/file/Path;)Lnet/minecraft/server/packs/repository/Pack$ResourcesSupplier;", at = @At("RETURN"), cancellable = true, require = 0)
    private void legacyconnector$legacyFolder(Path path, CallbackInfoReturnable<Pack.ResourcesSupplier> cir) {
        Pack.ResourcesSupplier adapted = LegacyFormatPacks.adapt(path, cir.getReturnValue());
        if (adapted != cir.getReturnValue()) cir.setReturnValue(adapted);
    }
}
