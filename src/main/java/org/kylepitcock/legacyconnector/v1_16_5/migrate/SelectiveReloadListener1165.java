package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import java.util.function.Predicate;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;

/**
 * Forge 36's {@code ISelectiveResourceReloadListener} (removed in Forge 37): a reload listener told which kinds of resources reload. Every reload
 * of the game reloads all of them (Forge 36 narrowed it only for its own {@code refreshResources(types)}), so the plain reload passes a predicate
 * that accepts every type, as Forge's default did outside such a call.
 */
public interface SelectiveReloadListener1165 extends ResourceManagerReloadListener {
    @Override
    default void onResourceManagerReload(ResourceManager manager) {
        onResourceManagerReload(manager, type -> true);
    }

    void onResourceManagerReload(ResourceManager manager, Predicate<ResourceType1165> types);
}
