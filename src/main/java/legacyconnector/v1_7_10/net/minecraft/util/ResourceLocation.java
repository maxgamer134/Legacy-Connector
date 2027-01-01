package legacyconnector.v1_7_10.net.minecraft.util;

import org.kylebeep.legacyconnector.core.Ids;

/**
 * 1.7.10 resource locations allowed upper case and most characters. Paths are normalized the same way the
 * loader normalizes asset file names, so a legacy {@code "IC2:textures/Foo.png"} still finds its (renamed) file.
 */
public class ResourceLocation {
    private final String resourceDomain;
    private final String resourcePath;
    /**
     * Not legacy: the modern texture this location binds, worked out on its first bind (TextureLocations.modern), for a plain location
     * of a mod's namespace (renderers bind the same constant every frame: a new modern location per bind otherwise).
     */
    public net.minecraft.resources.ResourceLocation mcc$texture;
    /** {@code ClasspathTextures.generation()} when {@link #mcc$texture} was remembered. */
    public int mcc$textureGeneration;

    public ResourceLocation(String domain, String path) {
        this.resourceDomain = domain == null || domain.isEmpty() ? "minecraft" : domain;
        this.resourcePath = path;
    }

    public ResourceLocation(String location) {
        int colon = location.indexOf(':');
        if (colon >= 0) {
            // 1.7.10 takes a domain of one letter for none, and writes it in small letters here (not in the constructor of two parts)
            this.resourceDomain = colon <= 1 ? "minecraft" : location.substring(0, colon).toLowerCase(java.util.Locale.ROOT);
            this.resourcePath = location.substring(colon + 1);
        } else {
            this.resourceDomain = "minecraft";
            this.resourcePath = location;
        }
    }

    public String getResourcePath() {
        return resourcePath;
    }

    public String getResourceDomain() {
        return resourceDomain;
    }

    @Override
    public String toString() {
        return resourceDomain + ":" + resourcePath;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof ResourceLocation r && r.resourceDomain.equals(resourceDomain) && r.resourcePath.equals(resourcePath);
    }

    @Override
    public int hashCode() {
        return 31 * resourceDomain.hashCode() + resourcePath.hashCode();
    }

    public net.minecraft.resources.ResourceLocation mcc$modern() {
        String namespace = Ids.normalizePath(resourceDomain), path = Ids.normalizePath(resourcePath);
        org.kylebeep.legacyconnector.v1_7_10.PackNames.note(resourceDomain, resourcePath, namespace, path);
        return net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(namespace, path);
    }
}
