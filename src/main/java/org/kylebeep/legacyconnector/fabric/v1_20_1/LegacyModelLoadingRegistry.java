package org.kylebeep.legacyconnector.fabric.v1_20_1;

import java.util.function.Function;
import net.minecraft.server.packs.resources.ResourceManager;

/** Fabric API's {@code ModelLoadingRegistry} of 1.20.1 (deprecated there): everything goes through a {@code ModelLoadingPlugin}. */
public interface LegacyModelLoadingRegistry {
    LegacyModelLoadingRegistry INSTANCE = FabricModels::extraModels;

    void registerModelProvider(LegacyExtraModelProvider provider);

    default void registerAppender(LegacyModelAppender appender) {
        registerModelProvider(appender::appendAll);
    }

    default void registerResourceProvider(Function<ResourceManager, LegacyModelResourceProvider> provider) {
        FabricModels.resourceProvider(provider);
    }

    default void registerVariantProvider(Function<ResourceManager, LegacyModelVariantProvider> provider) {
        FabricModels.variantProvider(provider);
    }
}
