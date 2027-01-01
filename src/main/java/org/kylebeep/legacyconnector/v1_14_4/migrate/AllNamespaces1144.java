package org.kylebeep.legacyconnector.v1_14_4.migrate;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.FallbackResourceManager;
import net.minecraft.server.packs.resources.Resource;

/**
 * 1.13.2's and 1.14.4's {@code new FallbackResourceManager(type)}: it belonged to no namespace (1.15 added the parameter). Read in 1.14.4: it names no
 * namespace, answers a file of any, and lists the files of all namespaces of its packs.
 */
public final class AllNamespaces1144 extends FallbackResourceManager {
    private final PackType type;

    private AllNamespaces1144(PackType type) {
        super(type, "");
        this.type = type;
    }

    public static FallbackResourceManager of(PackType type) {
        return new AllNamespaces1144(type);
    }

    @Override
    public Set<String> getNamespaces() {
        return Set.of();
    }

    @Override
    public Map<ResourceLocation, Resource> listResources(String path, Predicate<ResourceLocation> filter) {
        Map<ResourceLocation, Resource> all = new TreeMap<>();
        for (String namespace : namespaces()) all.putAll(one(namespace).listResources(path, filter));
        return all;
    }

    @Override
    public Map<ResourceLocation, java.util.List<Resource>> listResourceStacks(String path, Predicate<ResourceLocation> filter) {
        Map<ResourceLocation, java.util.List<Resource>> all = new TreeMap<>();
        for (String namespace : namespaces()) all.putAll(one(namespace).listResourceStacks(path, filter));
        return all;
    }

    private Set<String> namespaces() {
        Set<String> names = new LinkedHashSet<>();
        this.listPacks().forEach(pack -> names.addAll(pack.getNamespaces(this.type)));
        return names;
    }

    private FallbackResourceManager one(String namespace) {
        FallbackResourceManager one = new FallbackResourceManager(this.type, namespace);
        one.fallbacks.addAll(this.fallbacks);
        return one;
    }
}
