package org.kylebeep.legacyconnector.fabric.v1_20_1;

import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyModelResourceLocation;

/** Fabric API's {@code ModelVariantProvider} of 1.20.1: a model for a block state or an item, or null. */
@FunctionalInterface
public interface LegacyModelVariantProvider {
    UnbakedModel loadModelVariant(LegacyModelResourceLocation id, LegacyModelProviderContext context) throws LegacyModelProviderException;
}
