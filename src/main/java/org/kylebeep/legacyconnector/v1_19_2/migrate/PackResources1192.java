package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collection;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;

/**
 * {@code PackResources} up to 1.19.2: {@code getResource(type, id)} opened the stream, {@code hasResource(type, id)} asked first,
 * {@code getRootResource(name)} opened a root file and {@code getResources(type, namespace, path, filter)} listed ids. Since 1.19.3 {@code getResource}
 * and {@code getRootResource} answer a supplier, or null when the pack has no such file, and {@code listResources} hands each file to an output
 * (forward stage C). Calls of the old members: forward/1.19.2/mc-calls.tsv. A mod's own pack class keeps its 1.19.2 methods; the 1.21.1 ones are
 * bridged to them through the interfaces below (forward/1.19.2/mc-bridges.tsv).
 */
public final class PackResources1192 {
    private PackResources1192() {}

    /** A mod pack's 1.19.2 {@code getResource}. */
    public interface Open {
        InputStream getResource(PackType type, ResourceLocation id) throws IOException;
    }

    /** A mod pack's 1.19.2 {@code hasResource}. */
    public interface Has {
        boolean hasResource(PackType type, ResourceLocation id);
    }

    /** A mod pack's 1.19.2 {@code getRootResource}. */
    public interface Root {
        InputStream getRootResource(String name) throws IOException;
    }

    /** A mod pack's 1.18.2 {@code getResources}, with a depth limit and a filter on file names (forward/1.18.2/mc-bridges.tsv). */
    public interface Listing1182 {
        Collection<ResourceLocation> getResources(PackType type, String namespace, String path, int maxDepth, Predicate<String> filter);
    }

    /** A mod pack's 1.19.2 {@code getResources}. */
    public interface Listing {
        Collection<ResourceLocation> getResources(PackType type, String namespace, String path, Predicate<ResourceLocation> filter);
    }

    // ---- calls of the 1.19.2 members on any pack ----------------------------------------------------------------------------

    /**
     * A mod's pack answers with its own {@code hasResource}, as the call did in its version: it may take a null type (a pack of its own file kind).
     * A file the loader moved to today's folder is found through the 1.21.1 question.
     */
    public static boolean hasResource(PackResources pack, PackType type, ResourceLocation id) {
        if (pack instanceof Has own && !superCall(pack, "hasResource", boolean.class)) {
            if (own.hasResource(type, id)) return true;
            if (type == null) return false;
        }
        return pack.getResource(type, id) != null;
    }

    /** As {@link #hasResource}: a mod's pack opens the file itself, {@code hasResource} is not asked first (the game's own base class says no for it). */
    public static InputStream getResource(PackResources pack, PackType type, ResourceLocation id) throws IOException {
        if (pack instanceof Open own && !superCall(pack, "getResource", InputStream.class)) {
            try {
                return own.getResource(type, id);
            } catch (FileNotFoundException | java.nio.file.NoSuchFileException e) {
                IoSupplier<InputStream> moved = type == null ? null : pack.getResource(type, id);
                if (moved == null) throw e;
                return moved.get();
            }
        }
        IoSupplier<InputStream> supplier = pack.getResource(type, id);
        if (supplier == null) throw new FileNotFoundException(type.getDirectory() + "/" + id.getNamespace() + "/" + id.getPath() + " in " + pack.packId());
        return supplier.get();
    }

    /** Whether the question is a pack's {@code super.<name>(type, id)}: its own method is the one asking, so the class above it answers. */
    private static boolean superCall(PackResources pack, String name, Class<?> returns) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.SuperCalls.pending(pack,
                name + java.lang.invoke.MethodType.methodType(returns, PackType.class, ResourceLocation.class).toMethodDescriptorString());
    }

    // ---- the 1.21.1 members of a mod's 1.19.2 pack class ----------------------------------------------------------------------

    /**
     * The 1.21.1 {@code getResource} of a mod pack: null when its {@code hasResource} says no (or, without one, when opening finds nothing), else a
     * supplier that opens the file through its own {@code getResource}.
     */
    public static IoSupplier<InputStream> supplier(Object self, PackType type, ResourceLocation id) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.PackPaths1201.get((t, asked) -> plainSupplier(self, t, asked), type, id);
    }

    private static IoSupplier<InputStream> plainSupplier(Object self, PackType type, ResourceLocation id) {
        Open open = (Open) self;
        if (self instanceof Has has) {
            if (!has.hasResource(type, id)) return null;
        } else if (!opens(() -> open.getResource(type, id))) {
            return null;
        }
        return () -> open.getResource(type, id);
    }

    /** The 1.21.1 {@code getRootResource(path...)}: the path's parts joined with '/', as the 1.19.2 packs named root files. */
    public static IoSupplier<InputStream> root(Object self, String[] path) {
        Root root = (Root) self;
        String name = String.join("/", path);
        if (!opens(() -> root.getRootResource(name))) return null;
        return () -> root.getRootResource(name);
    }

    /**
     * The 1.21.1 {@code listResources}: every id the pack's {@code getResources} lists, each opened through the pack's (1.21.1) getResource. The pack
     * keeps data under the old folder names ({@code recipes}, {@code tags/blocks}), so it is asked in that spelling and its files are handed over in the
     * 1.21.1 one ({@link #listed}).
     */
    public static void list(Object self, PackType type, String namespace, String path, PackResources.ResourceOutput out) {
        // 1.19.2's resource manager opened a listed file with the pack's getResource and never asked hasResource first: a pack that keeps its files
        // apart from data and assets lists and opens them with no pack type (Dynamic Trees), and the base class's hasResource needs one
        listBoth(type, path, folder -> ((Listing) self).getResources(type, namespace, folder, id -> true),
                id -> self instanceof Open open ? () -> open.getResource(type, id) : ((PackResources) self).getResource(type, id), out);
    }

    /** The 1.21.1 {@code listResources} of a 1.18.2 pack: every id its {@code getResources} lists at any depth, each opened through the pack. */
    public static void list1182(Object self, PackType type, String namespace, String path, PackResources.ResourceOutput out) {
        // a pack on the game's base class has no getResource(type, id) of its own (LegacyAbstractPackResources1192 answers the 1.21.1 one)
        listBoth(type, path, folder -> ((Listing1182) self).getResources(type, namespace, folder, Integer.MAX_VALUE, name -> true),
                id -> self instanceof Open open ? () -> open.getResource(type, id) : ((PackResources) self).getResource(type, id), out);
    }

    /**
     * The files under the old folder name, then those under today's that were not among them: a pack over the mod's own jar finds its files there, the
     * loader has moved and converted them.
     */
    private static void listBoth(PackType type, String path, java.util.function.Function<String, Collection<ResourceLocation>> ids,
            java.util.function.Function<ResourceLocation, IoSupplier<InputStream>> open, PackResources.ResourceOutput out) {
        String old = org.kylebeep.legacyconnector.v1_20_1.migrate.PackPaths1201.path(type, path);
        java.util.Set<ResourceLocation> seen = new java.util.HashSet<>();
        Collection<ResourceLocation> found = ids.apply(old);
        if (found != null) for (ResourceLocation id : found) {
            IoSupplier<InputStream> in = open.apply(id);
            if (in == null) continue;
            seen.add(org.kylebeep.legacyconnector.v1_20_1.migrate.PackPaths1201.modernLocation(type, id));
            listed(type, path, id, in, out);
        }
        if (old.equals(path)) return;
        found = ids.apply(path);
        if (found != null) for (ResourceLocation id : found) {
            if (!id.getPath().startsWith(path + "/") || seen.contains(id)) continue;
            IoSupplier<InputStream> in = open.apply(id);
            if (in != null) out.accept(id, in);
        }
    }

    /**
     * One file of an old pack's listing, under its 1.21.1 location and, for a recipe, in the 1.21.1 shape (the JSON the mod's code wrote at run time,
     * which the loader's converter never saw). A pack that matches by prefix lists a neighbouring folder too ({@code recipe} finds {@code recipes/...}):
     * only files inside the folder asked for are handed over (Selene's generated packs: ids {@code /name} and unread {@code result.item} before).
     */
    public static void listed(PackType type, String path, ResourceLocation id, IoSupplier<InputStream> in, PackResources.ResourceOutput out) {
        ResourceLocation modern = org.kylebeep.legacyconnector.v1_20_1.migrate.PackPaths1201.modernLocation(type, id);
        if (!path.isEmpty() && !modern.getPath().equals(path) && !modern.getPath().startsWith(path.endsWith("/") ? path : path + "/")) return;
        out.accept(modern, org.kylebeep.legacyconnector.v1_20_1.migrate.PackPaths1201.content(in, type, modern));
    }

    /** Whether opening finds the file: a stream (closed again at once), not null or a missing-file exception. */
    private static boolean opens(IoSupplier<InputStream> open) {
        try (InputStream in = open.get()) {
            return in != null;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    private static volatile java.lang.reflect.Field fallbackType;

    /**
     * 1.19.2's {@code FallbackResourceManager.createResourceGetter(id, pack)} (removed in 1.19.3; a mod reaches it through an {@code @Invoker}, Repurposed
     * Structures reading every pack's copy of a file): a supplier that opens {@code id} in {@code pack} for the manager's pack type, failing as 1.19.2 did
     * (FileNotFoundException on open) when the pack lacks it.
     */
    public static IoSupplier<InputStream> createResourceGetter(net.minecraft.server.packs.resources.FallbackResourceManager manager, ResourceLocation id,
            PackResources pack) {
        PackType type = typeOf(manager);
        return () -> {
            IoSupplier<InputStream> supplier = pack.getResource(type, id);
            if (supplier == null) throw new FileNotFoundException(id.toString());
            return supplier.get();
        };
    }

    private static PackType typeOf(net.minecraft.server.packs.resources.FallbackResourceManager manager) {
        try {
            java.lang.reflect.Field f = fallbackType;
            if (f == null) {
                for (java.lang.reflect.Field c : net.minecraft.server.packs.resources.FallbackResourceManager.class.getDeclaredFields()) {
                    if (c.getType() == PackType.class && !java.lang.reflect.Modifier.isStatic(c.getModifiers())) {
                        c.setAccessible(true);
                        f = c;
                    }
                }
                fallbackType = f;
            }
            if (f != null && f.get(manager) instanceof PackType type) return type;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // the server's data is what such mods read
        }
        return PackType.SERVER_DATA;
    }

    /**
     * {@code FallbackResourceManager.fallbacks} of 1.18.2 code (the packs; 1.19 made it a list of the manager's own pack entries, which carry a filter): the
     * packs in the same order. A copy: what a mod adds to it does not reach the manager.
     */
    public static java.util.List<net.minecraft.server.packs.PackResources> fallbacks(net.minecraft.server.packs.resources.FallbackResourceManager manager) {
        return manager.listPacks().toList();
    }

    /**
     * {@code FallbackResourceManager.getWrappedResource(location, pack)} (protected until 1.19.2, gone in 1.19.3): the resource of the manager's pack type
     * opened from that pack; {@link java.io.FileNotFoundException} when the pack has none, as the pack's own lookup threw then.
     */
    public static InputStream getWrappedResource(net.minecraft.server.packs.resources.FallbackResourceManager manager, ResourceLocation location,
            PackResources pack) throws java.io.IOException {
        IoSupplier<InputStream> in = pack.getResource(typeOf(manager), location);
        if (in == null) throw new FileNotFoundException(location + " in " + pack.packId());
        return in.get();
    }
}
