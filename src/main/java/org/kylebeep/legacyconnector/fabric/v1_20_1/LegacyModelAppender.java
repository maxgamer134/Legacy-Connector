package org.kylebeep.legacyconnector.fabric.v1_20_1;

import java.util.function.Consumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Fabric API 1.16's {@code ModelAppender}: extra models named by block state or item ({@code ModelIdentifier}, which the layer has as a
 * {@code ResourceLocation} of its own), appended as the extra models of {@link LegacyExtraModelProvider}.
 */
@FunctionalInterface
public interface LegacyModelAppender {
    void appendAll(ResourceManager manager, Consumer<ResourceLocation> out);
}
