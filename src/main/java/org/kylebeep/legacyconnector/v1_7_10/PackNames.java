package org.kylebeep.legacyconnector.v1_7_10;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;

/**
 * The names as mods wrote them of the files whose modern name differs (capitals, spaces). 1.7.10 asked its resource packs for exactly the name a mod gave
 * ("textures/icons/IS_boosters_0.png"). The loader renames the files in the mods' jars, but a pack a mod serves itself (an archive in a folder of its own) still has
 * them as they were, so that pack must be asked with the mod's own name.
 */
public final class PackNames {
    /** Modern "namespace:path" to the names mods used for it, in the order they came. */
    private static final Map<String, List<ResourceLocation>> WRITTEN = new ConcurrentHashMap<>();

    private PackNames() {}

    /** A mod named the file {@code domain:path}, which the modern game knows as {@code namespace:modernPath}. */
    public static void note(String domain, String path, String namespace, String modernPath) {
        if (domain == null || path == null || path.equals(modernPath) && domain.equals(namespace)) return;
        List<ResourceLocation> names = WRITTEN.computeIfAbsent(namespace + ":" + modernPath, k -> new CopyOnWriteArrayList<>());
        ResourceLocation name = new ResourceLocation(domain, path);
        if (!names.contains(name)) names.add(name);
    }

    /** The names to ask a pack for: those mods wrote, then the modern one. A file's {@code .mcmeta} has the name of the file it belongs to. */
    static List<ResourceLocation> of(String namespace, String path) {
        ResourceLocation modern = new ResourceLocation(namespace, path);
        if (WRITTEN.isEmpty()) return List.of(modern);
        List<ResourceLocation> names = WRITTEN.get(namespace + ":" + path);
        boolean meta = names == null && path.endsWith(META);
        if (meta) names = WRITTEN.get(namespace + ":" + path.substring(0, path.length() - META.length()));
        if (names == null) return List.of(modern);
        List<ResourceLocation> out = new java.util.ArrayList<>();
        for (ResourceLocation name : names) out.add(meta ? new ResourceLocation(name.getResourceDomain(), name.getResourcePath() + META) : name);
        out.add(modern);
        return out;
    }

    private static final String META = ".mcmeta";
}
