package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceProvider;

/**
 * A {@code PackResources} written for 1.20.1 serves data under the 1.20.1 directory names ({@code recipes}, {@code tags/items}, {@code loot_tables} ...);
 * 1.21.1 asks for and lists the singular ones. The loader renames the pack's {@code getResource}/{@code listResources} and puts bridges calling these
 * helpers in front of them: requests are translated to the 1.20.1 names and listed locations back to the 1.21.1 ones.
 */
public final class PackPaths1201 {
    private static final Map<String, String> DIRS = Map.of("recipe", "recipes", "loot_table", "loot_tables", "advancement", "advancements",
            "structure", "structures", "function", "functions", "item_modifier", "item_modifiers", "predicate", "predicates");
    private static final Map<String, String> TAGS = Map.of("block", "blocks", "item", "items", "fluid", "fluids", "entity_type", "entity_types",
            "game_event", "game_events", "function", "functions");

    /**
     * The location each resource handed out here was asked for by: up to 1.18.2 a {@code Resource} knew its location ({@code getLocation()}), the
     * 1.19+ class does not. Weak keys (a resource is a pack entry the mod drops after reading); identity, {@code Resource} keeps {@code Object.equals}.
     */
    private static final Map<Resource, ResourceLocation> LOCATIONS = java.util.Collections.synchronizedMap(new WeakHashMap<>());

    private PackPaths1201() {}

    /** The location a resource from {@link #getResource}/{@link #getResourceStack} was asked for by, or null for one that came another way. */
    public static ResourceLocation locationOf(Resource resource) {
        return LOCATIONS.get(resource);
    }

    /** A 1.21.1 data path in the 1.20.1 spelling. */
    static String toLegacy(String path) {
        int s = path.indexOf('/');
        String head = s < 0 ? path : path.substring(0, s);
        String rest = s < 0 ? "" : path.substring(s);
        if (head.equals("tags")) {
            if (rest.isEmpty()) return path;
            int e = rest.indexOf('/', 1);
            String type = e < 0 ? rest.substring(1) : rest.substring(1, e);
            String plural = TAGS.get(type);
            return plural == null ? path : "tags/" + plural + (e < 0 ? "" : rest.substring(e));
        }
        String plural = DIRS.get(head);
        return plural == null ? path : plural + rest;
    }

    /** A 1.20.1 data path in the 1.21.1 spelling. */
    static String toModern(String path) {
        int s = path.indexOf('/');
        String head = s < 0 ? path : path.substring(0, s);
        String rest = s < 0 ? "" : path.substring(s);
        if (head.equals("tags")) {
            if (rest.isEmpty()) return path;
            int e = rest.indexOf('/', 1);
            String type = e < 0 ? rest.substring(1) : rest.substring(1, e);
            for (Map.Entry<String, String> en : TAGS.entrySet()) {
                if (en.getValue().equals(type)) return "tags/" + en.getKey() + (e < 0 ? "" : rest.substring(e));
            }
            return path;
        }
        for (Map.Entry<String, String> en : DIRS.entrySet()) {
            if (en.getValue().equals(head)) return en.getKey() + rest;
        }
        return path;
    }

    /**
     * A mixin's shadow of {@code TagLoader.directory} (loader {@code ShadowFieldValues1201}): the 1.20.1 spelling ({@code "tags/items"}), which the
     * mixin compares against; other directories (a mod's own registry, {@code "tags/my_registry"}) are unchanged.
     */
    public static String legacyTagDirectory(String directory) {
        return directory == null ? null : toLegacy(directory);
    }

    public static ResourceLocation location(PackType type, ResourceLocation loc) {
        return type == PackType.SERVER_DATA ? ResourceLocation.fromNamespaceAndPath(loc.getNamespace(), toLegacy(loc.getPath())) : loc;
    }

    public static String path(PackType type, String path) {
        return type == PackType.SERVER_DATA ? toLegacy(path) : path;
    }

    // ---- a mod's own reads ----------------------------------------------------------------------------------------------------------------------
    // A 1.20.1 mod that reads data directly (a structure template under structures/, a loot table under loot_tables/) names the 1.20.1 folder, and its
    // translated jar keeps that data under the 1.21.1 one. These look the 1.21.1 spelling up first and the path as written after it, so asset reads and
    // paths that still exist are unchanged.

    /** A location in the 1.21.1 spelling, or null when it is already spelt that way. */
    private static ResourceLocation modern(ResourceLocation loc) {
        String path = toModern(loc.getPath());
        return path.equals(loc.getPath()) ? null : ResourceLocation.fromNamespaceAndPath(loc.getNamespace(), path);
    }

    /** {@code ResourceProvider.getResource(location)}. */
    public static Optional<Resource> getResource(ResourceProvider provider, ResourceLocation loc) {
        ResourceLocation modern = modern(loc);
        if (modern != null) {
            Optional<Resource> found = provider.getResource(modern);
            if (found.isPresent()) return remember(found.map(r -> legacyRecipe(loc, r)), loc);
        }
        return remember(provider.getResource(loc), loc);
    }

    /**
     * A recipe file the mod asked for under the 1.20.1 folder ({@code recipes/}): the data converter wrote it in the 1.21.1 shape ({@code result.id}),
     * the mod parses it itself in the shape it wrote (a library reading a recipe as a template for its generated ones reads {@code result.item}).
     * The file is handed over in that shape ({@link RecipeCompat#legacyFile}); a file that is not JSON is handed over unchanged.
     */
    static Resource legacyRecipe(ResourceLocation asked, Resource found) {
        if (!asked.getPath().startsWith("recipes/") || !asked.getPath().endsWith(".json")) return found;
        return new Resource(found.source(), () -> {
            byte[] bytes;
            try (InputStream in = found.open()) {
                bytes = in.readAllBytes();
            }
            try {
                com.google.gson.JsonElement json = com.google.gson.JsonParser.parseString(new String(bytes, java.nio.charset.StandardCharsets.UTF_8));
                if (json instanceof com.google.gson.JsonObject o) {
                    bytes = RecipeCompat.legacyFile(o).toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
                }
            } catch (RuntimeException notJson) {
                // handed over as it is
            }
            return new java.io.ByteArrayInputStream(bytes);
        }, found::metadata);
    }

    /** {@code ResourceProvider.getResourceOrThrow(location)}: the exception names the location as the mod asked for it. */
    public static Resource getResourceOrThrow(ResourceProvider provider, ResourceLocation loc) throws FileNotFoundException {
        return getResource(provider, loc).orElseThrow(() -> new FileNotFoundException(loc.toString()));
    }

    /** {@code ResourceProvider.open(location)}. */
    public static InputStream open(ResourceProvider provider, ResourceLocation loc) throws IOException {
        return getResourceOrThrow(provider, loc).open();
    }

    /** {@code ResourceManager.getResourceStack(location)}. */
    public static List<Resource> getResourceStack(ResourceManager manager, ResourceLocation loc) {
        ResourceLocation modern = modern(loc);
        if (modern != null) {
            List<Resource> found = manager.getResourceStack(modern);
            if (!found.isEmpty()) return remember(found.stream().map(r -> legacyRecipe(loc, r)).toList(), loc);
        }
        return remember(manager.getResourceStack(loc), loc);
    }

    private static Optional<Resource> remember(Optional<Resource> resource, ResourceLocation loc) {
        resource.ifPresent(r -> LOCATIONS.put(r, loc));
        return resource;
    }

    private static List<Resource> remember(List<Resource> resources, ResourceLocation loc) {
        for (Resource r : resources) LOCATIONS.put(r, loc);
        return resources;
    }

    public static PackResources.ResourceOutput output(PackType type, PackResources.ResourceOutput out) {
        if (type != PackType.SERVER_DATA) return out;
        return (ResourceLocation loc, IoSupplier<InputStream> in) -> {
            ResourceLocation modern = ResourceLocation.fromNamespaceAndPath(loc.getNamespace(), toModern(loc.getPath()));
            out.accept(modern, content(in, type, modern));
        };
    }

    // ---- the content a mod's own pack serves ---------------------------------------------------------------------------------------------------
    // A pack the mod fills at run time (GTCEu's dynamic data pack: every generated recipe) holds the JSON the mod's 1.20.1 code wrote, which the
    // loader's data converter never saw: recipes are converted here as the loader converts the recipe files of a jar (DataConverter1201).

    private static volatile java.lang.invoke.MethodHandle convert;
    private static volatile boolean convertLooked;

    /**
     * {@code PackResources.getResource(type, location)} of a mod's own pack (the bridge passes the 1.21.1 location asked for): a recipe is handed out
     * in the 1.21.1 shape; anything else, and a recipe the converter cannot read, unchanged.
     */
    public static IoSupplier<InputStream> content(IoSupplier<InputStream> in, PackType type, ResourceLocation location) {
        if (in == null || type != PackType.SERVER_DATA || location == null || !location.getPath().startsWith("recipe/")
                || !location.getPath().endsWith(".json") || converter() == null) return in;
        return () -> {
            byte[] bytes;
            try (InputStream raw = in.get()) {
                bytes = raw.readAllBytes();
            }
            return new java.io.ByteArrayInputStream(convertRecipe(location, bytes));
        };
    }

    /** A recipe file the mod wrote, in the shape the loader gives the recipe files of a jar; the bytes themselves when it cannot be converted. */
    static byte[] convertRecipe(ResourceLocation location, byte[] bytes) {
        java.lang.invoke.MethodHandle h = converter();
        if (h == null) return bytes;
        String modern = "data/" + location.getNamespace() + "/" + location.getPath();
        try {
            List<?> out = (List<?>) h.invoke("data/" + location.getNamespace() + "/" + toLegacy(location.getPath()), bytes);
            for (Object o : out) {
                java.lang.reflect.Method path = o.getClass().getMethod("path");
                if (modern.equals(path.invoke(o))) return (byte[]) o.getClass().getMethod("data").invoke(o);
            }
        } catch (Throwable notConverted) {
            // served as the mod wrote it
        }
        return bytes;
    }

    /** {@code DataConverter1201.convert(path, data, new Stats())} of the loader (not on this side at compile time), or null without the loader. */
    private static java.lang.invoke.MethodHandle converter() {
        if (convertLooked) return convert;
        synchronized (PackPaths1201.class) {
            if (!convertLooked) {
                try {
                    Class<?> c = Class.forName("org.kylepitcock.legacyconnector.loader.resource.DataConverter1201", true, PackPaths1201.class.getClassLoader());
                    Class<?> stats = Class.forName("org.kylepitcock.legacyconnector.loader.resource.DataConverter1201$Stats", true, c.getClassLoader());
                    java.lang.invoke.MethodHandles.Lookup l = java.lang.invoke.MethodHandles.publicLookup();
                    java.lang.invoke.MethodHandle h = l.findStatic(c, "convert", java.lang.invoke.MethodType.methodType(List.class, String.class, byte[].class, stats));
                    java.lang.invoke.MethodHandle newStats = l.findConstructor(stats, java.lang.invoke.MethodType.methodType(void.class));
                    convert = java.lang.invoke.MethodHandles.collectArguments(h, 2, newStats);
                } catch (ReflectiveOperationException | LinkageError e) {
                    convert = null;
                }
                convertLooked = true;
            }
        }
        return convert;
    }
}
