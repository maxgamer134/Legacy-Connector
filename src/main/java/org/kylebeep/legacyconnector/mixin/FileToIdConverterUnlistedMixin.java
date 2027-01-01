package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.kylebeep.legacyconnector.v1_19_2.migrate.UnlistedListing1192;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The {@code blockstates} and {@code models} listings include the files a 1.18.2/1.19.2 pack serves by id but does not list ({@link UnlistedListing1192}):
 * the maps the game, or a mod that builds them itself (ModernFix's dynamic resources), makes from these listings then have them.
 */
@Mixin(FileToIdConverter.class)
public abstract class FileToIdConverterUnlistedMixin {
    @Shadow @Final private String prefix;
    @Shadow @Final private String extension;

    @ModifyReturnValue(method = "listMatchingResources", at = @At("RETURN"), require = 0)
    private Map<ResourceLocation, Resource> legacyconnector$unlisted(Map<ResourceLocation, Resource> listed, ResourceManager manager) {
        return UnlistedListing1192.resources(prefix, extension, listed, manager);
    }

    @ModifyReturnValue(method = "listMatchingResourceStacks", at = @At("RETURN"), require = 0)
    private Map<ResourceLocation, List<Resource>> legacyconnector$unlistedStacks(Map<ResourceLocation, List<Resource>> listed, ResourceManager manager) {
        return UnlistedListing1192.resourceStacks(prefix, extension, listed, manager);
    }
}
