package org.kylebeep.legacyconnector.mixin;

import java.nio.file.Path;
import java.util.function.BiConsumer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.FolderRepositorySource;
import net.minecraft.server.packs.repository.Pack;
import org.kylebeep.legacyconnector.v1_20_1.migrate.OldDataPacks1201;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** The data packs the game finds in a folder (the world's {@code datapacks}), folders and zips, may be written for 1.13 to 1.20.1 ({@link OldDataPacks1201}). */
@Mixin(FolderRepositorySource.class)
public abstract class FolderPacksOldData1201Mixin {
    @Shadow
    @Final
    private PackType packType;

    @ModifyArg(method = "loadPacks", index = 2, require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/server/packs/repository/FolderRepositorySource;"
            + "discoverPacks(Ljava/nio/file/Path;Lnet/minecraft/world/level/validation/DirectoryValidator;Ljava/util/function/BiConsumer;)V"))
    private BiConsumer<Path, Pack.ResourcesSupplier> legacyconnector$oldData(BiConsumer<Path, Pack.ResourcesSupplier> found) {
        return this.packType == PackType.SERVER_DATA ? (path, pack) -> found.accept(path, new OldDataPacks1201(pack)) : found;
    }
}
