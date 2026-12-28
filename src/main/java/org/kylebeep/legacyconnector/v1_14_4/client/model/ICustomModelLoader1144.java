package org.kylebeep.legacyconnector.v1_14_4.client.model;

import java.util.function.Predicate;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ResourceType1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.SelectiveReloadListener1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.VanillaResourceType1165;

/** Forge 28's {@code ICustomModelLoader} (gone in Forge 31): asked for every model by its name ({@code mod:models/item/name}), see {@link ModelLoaderRegistry1144}. */
public interface ICustomModelLoader1144 extends SelectiveReloadListener1165 {
    @Override
    void onResourceManagerReload(ResourceManager manager);

    @Override
    default void onResourceManagerReload(ResourceManager manager, Predicate<ResourceType1165> types) {
        if (types.test(getResourceType())) onResourceManagerReload(manager);
    }

    boolean accepts(Identifier location);

    UnbakedModel loadModel(Identifier location) throws Exception;

    @Override
    default ResourceType1165 getResourceType() {
        return VanillaResourceType1165.MODELS;
    }
}
