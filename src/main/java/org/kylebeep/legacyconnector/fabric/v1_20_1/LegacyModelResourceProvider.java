package org.kylebeep.legacyconnector.fabric.v1_20_1;

import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.Identifier;

/** Fabric API's {@code ModelResourceProvider} of 1.20.1: a model for a model file's id, or null. */
@FunctionalInterface
public interface LegacyModelResourceProvider {
    UnbakedModel loadModelResource(Identifier id, LegacyModelProviderContext context) throws LegacyModelProviderException;
}
