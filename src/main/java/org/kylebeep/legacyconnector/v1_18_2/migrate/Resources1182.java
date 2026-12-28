package org.kylebeep.legacyconnector.v1_18_2.migrate;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.kylebeep.legacyconnector.v1_20_1.migrate.PackPaths1201;

/**
 * Minecraft 1.18.2's resource API (1.19 made {@code Resource} a plain record of a pack entry: no stream of its own to close, no location; listing answers
 * a map and filters by location). Forward stage B (mc-calls.tsv) sends the old calls here.
 */
public final class Resources1182 {
    private Resources1182() {}

    /** {@code resource.close()}: a 1.19+ resource holds no open stream (the mod closes the one {@code open()} gave it). */
    public static void close(Resource resource) throws IOException {
        if (resource instanceof LegacyResource1182 own) own.close();
    }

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
    public static Identifier getLocation(Resource resource) {
        if (resource instanceof LegacyResource1182 own) return own.getLocation();
        Identifier loc = PackPaths1201.locationOf(resource);
        if (loc == null) throw new IllegalStateException("Legacy Connector: the location of resource " + resource.sourcePackId()
                + " is unknown (it did not come from ResourceManager.getResource/getResources)");
        return loc;
    }

    /** {@code resource.hasMetadata()}. */
    public static boolean hasMetadata(Resource resource) {
        if (resource instanceof LegacyResource1182 own) return own.hasMetadata();
        try {
            return resource.metadata() != net.minecraft.server.packs.resources.ResourceMetadata.EMPTY;
        } catch (IOException e) {
            return true; // there is a .mcmeta, it does not parse: 1.18.2 answered true and failed in getMetadata
        }
    }

    /** {@code resource.getMetadata(serializer)}: the section, or null. 1.18.2 threw an unchecked exception for an unreadable .mcmeta. */
    public static <T> T getMetadata(Resource resource, MetadataSectionSerializer<T> serializer) {
        if (resource instanceof LegacyResource1182 own) return own.getMetadata(serializer);
        try {
            return resource.metadata().getSection(serializer).orElse(null);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** {@code resourceManager.listResources(path, fileNameFilter)}: 1.18.2's filter saw the file name, the answer was the locations. */
    public static Collection<Identifier> listResources(ResourceManager manager, String path, Predicate<String> filter) {
        // a directory with a trailing slash (1.18.2 took one; 1.19.3 rejects it)
        // a 1.20.1 data folder name (structures/, loot_tables/): the 1.21.1 folder's files, named as the mod asked
        return org.kylebeep.legacyconnector.v1_20_1.migrate.PackPaths1201.listResources(manager,
                org.kylebeep.legacyconnector.v1_19_2.migrate.Packs1192.directory(path), location -> {
            String p = location.getPath();
            return filter.test(p.substring(p.lastIndexOf('/') + 1));
        }).keySet();
    }

    /** {@code resourceManager.hasResource(location)}. */
    public static boolean hasResource(ResourceManager manager, Identifier location) {
        return manager.getResource(location).isPresent();
    }

    /** A mod's own resource provider of 1.18.2 ({@code ResourceManager} implemented by the mod): its {@code getResource} answered a resource or threw. */
    public interface Provider1182 {
        Resource getResource(Identifier location) throws IOException;
    }

    /**
     * 1.21.1's {@code getResource(location)} of such a provider (mc-bridges.tsv): the mod's 1.18.2 method, a missing resource (FileNotFoundException, or
     * any I/O failure, which 1.21.1 callers do not expect) empty.
     */
    public static java.util.Optional<Resource> getResource1182(Object self, Identifier location) {
        try {
            return java.util.Optional.ofNullable(((Provider1182) self).getResource(location));
        } catch (IOException e) {
            return java.util.Optional.empty();
        }
    }

    /** Such a manager's {@code getResources(location)}: every pack's copy of a file, or a FileNotFoundException. */
    public interface Stack1182 {
        List<Resource> getResources(Identifier location) throws IOException;
    }

    /** Such a manager's {@code listResources(path, fileNameFilter)}. */
    public interface Listing1182 {
        Collection<Identifier> listResources(String path, Predicate<String> filter);
    }

    /** 1.21.1's {@code getResourceStack(location)} of such a manager: no copy is an empty list. */
    public static List<Resource> stack1182(Object self, Identifier location) {
        try {
            List<Resource> found = ((Stack1182) self).getResources(location);
            return found == null ? List.of() : found;
        } catch (IOException e) {
            return List.of();
        }
    }

    /** 1.21.1's {@code listResources(path, filter)} of such a manager: the locations it lists that pass, each with its resource. */
    public static Map<Identifier, Resource> list1182(Object self, String path, Predicate<Identifier> filter) {
        Map<Identifier, Resource> out = new TreeMap<>();
        for (Identifier id : listed(self, path, filter)) ((ResourceManager) self).getResource(id).ifPresent(r -> out.put(id, r));
        return out;
    }

    /** 1.21.1's {@code listResourceStacks(path, filter)} of such a manager. */
    public static Map<Identifier, List<Resource>> listStacks1182(Object self, String path, Predicate<Identifier> filter) {
        Map<Identifier, List<Resource>> out = new TreeMap<>();
        for (Identifier id : listed(self, path, filter)) {
            List<Resource> copies = ((ResourceManager) self).getResourceStack(id);
            if (!copies.isEmpty()) out.put(id, copies);
        }
        return out;
    }

    private static List<Identifier> listed(Object self, String path, Predicate<Identifier> filter) {
        Collection<Identifier> ids = ((Listing1182) self).listResources(path, name -> true);
        return ids == null ? List.of() : ids.stream().filter(filter).toList();
    }

    /** 1.18.2's {@code packType.getVersion(worldVersion)}: 1.19 asks the version for the pack type's format. */
    public static int getVersion(net.minecraft.server.packs.PackType type, net.minecraft.WorldVersion version) {
        return version.getPackVersion(type);
    }
}
