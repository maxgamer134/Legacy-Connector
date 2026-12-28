package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.neoforged.neoforge.client.model.obj.ObjLoader;
import org.kylebeep.legacyconnector.v1_20_1.migrate.PackPaths1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Forge 36-40 posted the stitch event with the resources loaded, so a mod could parse its OBJ model files there (IE's revolver collects its textures
 * that way). The layer posts it while the client packs are still being opened: NeoForge's OBJ loader then finds a mod's {@code .obj} and {@code .mtl}
 * in the mod's own files ({@link PackPaths1201#getEarlyAsset}).
 */
@Mixin(value = ObjLoader.class, remap = false)
public abstract class ObjLoaderEarlyAssetMixin {
    @WrapOperation(method = {"lambda$loadModel$0", "lambda$loadMaterialLibrary$1"}, require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/packs/resources/ResourceManager;getResource(Lnet/minecraft/resources/Identifier;)Ljava/util/Optional;"))
    private Optional<Resource> legacyconnector$earlyAsset(ResourceManager manager, Identifier location, Operation<Optional<Resource>> original) {
        return PackPaths1201.getEarlyAsset(manager, location);
    }
}
