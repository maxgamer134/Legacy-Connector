package org.kylebeep.legacyconnector.v1_8_9.client;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.ICustomModelLoader;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.IModel;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.obj.OBJLoader;

/**
 * Forge 1.8.9's {@code OBJLoader} as a class mods extend (the loader's {@code ObjLoaderSubclass189}): every loader knows its own domains, and the mod
 * registers it itself. The files are read by the one loader of the layer.
 */
public class ObjLoader189 implements ICustomModelLoader {
    private final Set<String> enabledDomains = new HashSet<>();

    public ObjLoader189() {}

    public void addDomain(String domain) {
        enabledDomains.add(domain.toLowerCase(Locale.ROOT));
    }

    @Override
    public void onResourceManagerReload(IResourceManager resourceManager) {
        OBJLoader.INSTANCE.onResourceManagerReload(resourceManager);
    }

    @Override
    public boolean accepts(ResourceLocation modelLocation) {
        return enabledDomains.contains(modelLocation.getNamespace()) && modelLocation.getPath().endsWith(".obj");
    }

    @Override
    public IModel loadModel(ResourceLocation modelLocation) throws Exception {
        return OBJLoader.INSTANCE.loadModel(modelLocation);
    }
}
