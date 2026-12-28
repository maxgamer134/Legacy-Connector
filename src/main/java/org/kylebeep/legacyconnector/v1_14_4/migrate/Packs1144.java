package org.kylebeep.legacyconnector.v1_14_4.migrate;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;
import org.kylebeep.legacyconnector.v1_18_2.migrate.PackListing1182;
import org.kylebeep.legacyconnector.v1_19_2.migrate.PackResources1192;
import org.kylebeep.legacyconnector.v1_20_1.migrate.PackPaths1201;

/**
 * 1.13's and 1.14's {@code pack.getResources(type, path, maxDepth, filter)} (MCP {@code getAllResourceLocations}): the files below {@code path} in every
 * namespace of the pack. 1.15 asks one namespace at a time ({@link PackResources1192} has the later shapes).
 */
public final class Packs1144 {
    private Packs1144() {}

    /** A mod pack with the 1.14 listing. */
    public interface Listing {
        Collection<Identifier> getResources(PackType type, String path, int maxDepth, Predicate<String> filter);
    }

    /** The 1.21.1 {@code listResources} of such a pack: what it lists in the namespace, each file opened through the pack. */
    public static void list(Object self, PackType type, String namespace, String path, PackResources.ResourceOutput out) {
        Collection<Identifier> ids = ((Listing) self).getResources(type, PackPaths1201.path(type, path), Integer.MAX_VALUE, name -> true);
        if (ids == null) return;
        for (Identifier id : ids) {
            if (!id.getNamespace().equals(namespace)) continue;
            IoSupplier<InputStream> in = self instanceof PackResources1192.Open open ? () -> open.getResource(type, id) : ((PackResources) self).getResource(type, id);
            if (in != null) PackResources1192.listed(type, path, id, in, out);
        }
    }

    /** A call of the old listing on any pack. */
    public static Collection<Identifier> getResources(PackResources pack, PackType type, String path, int maxDepth, Predicate<String> filter) {
        if (pack instanceof Listing own) return own.getResources(type, path, maxDepth, filter);
        List<Identifier> out = new ArrayList<>();
        for (String namespace : pack.getNamespaces(type)) out.addAll(PackListing1182.getResources(pack, type, namespace, path, maxDepth, filter));
        return out;
    }
}
