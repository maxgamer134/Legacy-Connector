package org.kylepitcock.legacyconnector.mixin;

import net.minecraft.core.MappedRegistry;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.20.1's {@code BIOME_SOURCE} and {@code CHUNK_GENERATOR} registries held codecs, 1.21.1's hold map codecs. A legacy mod that asks such a registry for
 * the key of the codec it got from {@code BiomeSource.codec()} (translated: EntityCompat.biomeSourceCodec) gets the key of the map codec it stands for.
 * Only a lookup that found nothing is retried, and only for those codecs.
 */
@Mixin(MappedRegistry.class)
public abstract class MappedRegistryCodecKeyMixin {
    @Inject(method = "getKey", at = @At("RETURN"), cancellable = true, require = 0)
    private void legacyconnector$keyOfLegacyCodec(Object value, CallbackInfoReturnable<ResourceLocation> ci) {
        if (ci.getReturnValue() != null) return;
        Object mapCodec = org.kylepitcock.legacyconnector.v1_20_1.migrate.EntityCompat.mapCodecFor(value);
        if (mapCodec != null) ci.setReturnValue(((MappedRegistry<Object>) (Object) this).getKey(mapCodec));
    }
}
