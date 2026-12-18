package org.kylepitcock.legacyconnector.v1_18_2.migrate;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Collection;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.PackPaths1201;

/**
 * Minecraft 1.18.2's resource API (1.19 made {@code Resource} a plain record of a pack entry: no stream of its own to close, no location; listing answers
 * a map and filters by location). Forward stage B (mc-calls.tsv) sends the old calls here.
 */
public final class Resources1182 {
    private Resources1182() {}

    /** {@code resource.close()}: a 1.19+ resource holds no open stream (the mod closes the one {@code open()} gave it). */
    public static void close(Resource resource) {}

    /**
     * commons-io's {@code IOUtils.closeQuietly(closeable)}, which 1.16 code (vanilla's own included) called with a resource: {@code IResource} was
     * {@code Closeable}, the 1.19+ class is not (the JVM fails the interface call inside commons-io). A resource has nothing to close; anything else closes.
     */
    public static void closeQuietly(java.io.Closeable closeable) {
        if ((Object) closeable instanceof Resource || closeable == null) return;
        try {
            closeable.close();
        } catch (IOException ignored) {
            // quietly, as commons-io
        }
    }

    /**
     * {@code resource.getLocation()}: the 1.19+ resource has none; the location the mod asked the manager for (getResource/getResources go through
     * {@link PackPaths1201}, which remembers it).
     */
    public static ResourceLocation getLocation(Resource resource) {
        ResourceLocation loc = PackPaths1201.locationOf(resource);
        if (loc == null) throw new IllegalStateException("Legacy Connector: the location of resource " + resource.sourcePackId()
                + " is unknown (it did not come from ResourceManager.getResource/getResources)");
        return loc;
    }

    /** {@code resource.hasMetadata()}. */
    public static boolean hasMetadata(Resource resource) {
        try {
            return resource.metadata() != net.minecraft.server.packs.resources.ResourceMetadata.EMPTY;
        } catch (IOException e) {
            return true; // there is a .mcmeta, it does not parse: 1.18.2 answered true and failed in getMetadata
        }
    }

    /** {@code resource.getMetadata(serializer)}: the section, or null. 1.18.2 threw an unchecked exception for an unreadable .mcmeta. */
    public static <T> T getMetadata(Resource resource, MetadataSectionSerializer<T> serializer) {
        try {
            return resource.metadata().getSection(serializer).orElse(null);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** {@code resourceManager.listResources(path, fileNameFilter)}: 1.18.2's filter saw the file name, the answer was the locations. */
    public static Collection<ResourceLocation> listResources(ResourceManager manager, String path, Predicate<String> filter) {
        // a directory with a trailing slash (1.18.2 took one; 1.19.3 rejects it)
        return manager.listResources(org.kylepitcock.legacyconnector.v1_19_2.migrate.Packs1192.directory(path), location -> {
            String p = location.getPath();
            return filter.test(p.substring(p.lastIndexOf('/') + 1));
        }).keySet();
    }

    /** {@code resourceManager.hasResource(location)}. */
    public static boolean hasResource(ResourceManager manager, ResourceLocation location) {
        return manager.getResource(location).isPresent();
    }
}
