package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.io.IOException;
import java.io.InputStream;
import net.minecraft.server.packs.resources.FallbackResourceManager;
import net.minecraft.server.packs.resources.ResourceMetadata;
import org.kylebeep.legacyconnector.core.client.PictureNotes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** {@link PictureNotes}: the .mcmeta of a resource is read as leniently as the old games did when it can not be read strictly. */
@Mixin(FallbackResourceManager.class)
public abstract class FallbackResourceManagerPictureNotesMixin {
    @WrapOperation(method = "parseMetadata", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/packs/resources/ResourceMetadata;fromJsonStream(Ljava/io/InputStream;)Lnet/minecraft/server/packs/resources/ResourceMetadata;"))
    private static ResourceMetadata legacyconnector$readAsTheOldGames(InputStream in, Operation<ResourceMetadata> original) throws IOException {
        return PictureNotes.read(in, original::call);
    }
}
