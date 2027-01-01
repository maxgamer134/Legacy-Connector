package org.kylebeep.legacyconnector.v1_18_2.migrate;

import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;

/**
 * 1.16-1.18's {@code PackResources.getResources(type, namespace, path, maxDepth, filter)}: the ids of the files under {@code path}, at most
 * {@code maxDepth} folders below it, whose file name passes {@code filter}. 1.19 dropped the depth and filtered by id, 1.19.3 made it
 * {@code listResources} with an output. The listing is 1.21.1's, filtered and limited as 1.16-1.18 did.
 */
public final class PackListing1182 {
    private PackListing1182() {}

    /** Made on first use: a helper class is initialised before the game's classes may be. */
    private static final class Old {
        static final MethodType BY_DEPTH = MethodType.methodType(Collection.class, PackType.class, String.class, String.class, int.class, Predicate.class);
        static final MethodType BY_LOCATION = MethodType.methodType(Collection.class, PackType.class, String.class, String.class, Predicate.class);
    }

    /** Whether the pack's class of the game answers {@code listResources} through its old listings: a super call of a mod's pack then means one of those. */
    private static boolean asksOldListing(PackResources pack) {
        return pack instanceof org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyAbstractPackResources1192
                || pack instanceof net.minecraft.server.packs.FilePackResources && org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyPackReads1201.hooked();
    }

    private static boolean superCall(PackResources pack, MethodType type) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.SuperCalls.pending(pack, "getResources" + type.toMethodDescriptorString());
    }

    public static Collection<ResourceLocation> getResources(PackResources pack, PackType type, String namespace, String path, int maxDepth,
            Predicate<String> filter) {
        if (asksOldListing(pack)) {
            var old = org.kylebeep.legacyconnector.v1_20_1.migrate.SuperCalls.oldSuper(pack, "getResources", Old.BY_DEPTH);
            if (old != null) return org.kylebeep.legacyconnector.v1_20_1.migrate.SuperCalls.run(old, type, namespace, path, maxDepth, filter);
        }
        // a pack of a mod's own file kind, asked with no pack type: no folder of it has another name today, it lists itself
        if (type == null && pack instanceof org.kylebeep.legacyconnector.v1_19_2.migrate.PackResources1192.Listing1182 own && !superCall(pack, Old.BY_DEPTH)) {
            return own.getResources(null, namespace, path, maxDepth, filter);
        }
        List<ResourceLocation> out = new ArrayList<>();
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
    public static Collection<ResourceLocation> getResources(PackResources pack, PackType type, String namespace, String path,
            Predicate<ResourceLocation> filter) {
        if (asksOldListing(pack)) {
            var old = org.kylebeep.legacyconnector.v1_20_1.migrate.SuperCalls.oldSuper(pack, "getResources", Old.BY_LOCATION);
            if (old != null) return org.kylebeep.legacyconnector.v1_20_1.migrate.SuperCalls.run(old, type, namespace, path, filter);
        }
        if (type == null && pack instanceof org.kylebeep.legacyconnector.v1_19_2.migrate.PackResources1192.Listing own && !superCall(pack, Old.BY_LOCATION)) {
            return own.getResources(null, namespace, path, filter);
        }
        List<ResourceLocation> out = new ArrayList<>();
        pack.listResources(type, namespace, path, (id, supplier) -> {
            if (filter.test(id)) out.add(id);
        });
        return out;
    }
}
