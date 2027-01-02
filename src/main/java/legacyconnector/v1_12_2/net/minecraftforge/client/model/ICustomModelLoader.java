package legacyconnector.v1_12_2.net.minecraftforge.client.model;

import legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;

/** Forge 1.12.2 custom model loader: claims model locations and loads them as {@link IModel}s. */
public interface ICustomModelLoader extends legacyconnector.v1_12_2.net.minecraftforge.client.resource.ISelectiveResourceReloadListener {
    @Override
    void onResourceManagerReload(IResourceManager resourceManager);

    /** Told of a reload of some kinds of resources: a loader reloads when the models are among them. */
    @Override
    default void onResourceManagerReload(IResourceManager resourceManager,
            java.util.function.Predicate<legacyconnector.v1_12_2.net.minecraftforge.client.resource.IResourceType> resourcePredicate) {
        if (resourcePredicate.test(legacyconnector.v1_12_2.net.minecraftforge.client.resource.VanillaResourceType.MODELS)) onResourceManagerReload(resourceManager);
    }

    boolean accepts(ResourceLocation modelLocation);

    IModel loadModel(ResourceLocation modelLocation) throws Exception;
}
