package org.kylebeep.legacyconnector.fabric.v1_20_1;

import java.util.function.Consumer;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

/** Fabric API's {@code ExtraModelProvider} of 1.20.1. */
@FunctionalInterface
public interface LegacyExtraModelProvider {
    void provideExtraModels(ResourceManager manager, Consumer<Identifier> out);
}
