package org.kylebeep.legacyconnector.fabric.v1_20_1;

import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.Identifier;

/** Fabric API's {@code ModelProviderContext} of 1.20.1. */
public interface LegacyModelProviderContext {
    UnbakedModel loadModel(Identifier id);
}
