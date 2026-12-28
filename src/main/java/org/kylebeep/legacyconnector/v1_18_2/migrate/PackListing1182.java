package org.kylebeep.legacyconnector.v1_18_2.migrate;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;

/**
 * 1.16-1.18's {@code PackResources.getResources(type, namespace, path, maxDepth, filter)}: the ids of the files under {@code path}, at most
 * {@code maxDepth} folders below it, whose file name passes {@code filter}. 1.19 dropped the depth and filtered by id, 1.19.3 made it
 * {@code listResources} with an output. The listing is 1.21.1's, filtered and limited as 1.16-1.18 did.
 */
public final class PackListing1182 {
    private PackListing1182() {}

    public static Collection<Identifier> getResources(PackResources pack, PackType type, String namespace, String path, int maxDepth,
            Predicate<String> filter) {
        List<Identifier> out = new ArrayList<>();
        String base = path.endsWith("/") ? path : path + "/";
        pack.listResources(type, namespace, path, (id, supplier) -> {
            String p = id.getPath();
            String rest = p.startsWith(base) ? p.substring(base.length()) : p;
            int depth = (int) rest.chars().filter(c -> c == '/').count() + 1;
            String file = p.substring(p.lastIndexOf('/') + 1);
            if (depth <= maxDepth && filter.test(file)) out.add(id);
        });
        return out;
    }

    /** 1.19-1.19.2's {@code getResources(type, namespace, path, filter)}: every file under {@code path} whose id passes {@code filter}. */
    public static Collection<Identifier> getResources(PackResources pack, PackType type, String namespace, String path,
            Predicate<Identifier> filter) {
        List<Identifier> out = new ArrayList<>();
        pack.listResources(type, namespace, path, (id, supplier) -> {
            if (filter.test(id)) out.add(id);
        });
        return out;
    }
}
