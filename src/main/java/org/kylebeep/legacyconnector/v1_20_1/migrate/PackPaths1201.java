package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.kylebeep.legacyconnector.util.Declared;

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

    /** The data folder ({@code loot_table}) under its 1.20.1 name; any other name as it is. */
    static String oldFolder(String folder) {
        int s = folder.indexOf('/');
        String old = DIRS.get(s < 0 ? folder : folder.substring(0, s));
        return old == null ? folder : s < 0 ? old : old + folder.substring(s);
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

    /** The folder a mod gives its own {@code TagLoader} ({@code tags/items}), where the game's files are now. */
    public static String modernFolder(String folder) {
        return folder == null ? null : toModern(folder);
    }

    /**
     * A mixin's shadow of {@code TagLoader.directory} (loader {@code ShadowFieldValues1201}): the 1.20.1 spelling ({@code "tags/items"}), which the
     * mixin compares against; other directories (a mod's own registry, {@code "tags/my_registry"}) are unchanged.
     */
    public static String legacyTagDirectory(String directory) {
        return directory == null ? null : toLegacy(directory);
    }

    /**
     * The namespaces of a pack that takes them from the mod list: Forge itself was a mod there, {@code forge}, and {@code neoforge} stands in that place
     * now. Without it the game never asks such a pack for its {@code forge:} tags.
     */
    public static java.util.Set<String> namespaces(java.util.Set<String> own) {
        if (own == null || !own.contains("neoforge") || own.contains("forge")) return own;
        java.util.Set<String> out = new java.util.LinkedHashSet<>(own);
        out.add("forge");
        return out;
    }

    public static ResourceLocation location(PackType type, ResourceLocation loc) {
        return type == PackType.SERVER_DATA ? ResourceLocation.fromNamespaceAndPath(loc.getNamespace(), toLegacy(loc.getPath())) : loc;
    }

    public static String path(PackType type, String path) {
        return type == PackType.SERVER_DATA ? toLegacy(path) : path;
    }

    /** A data location an old pack lists ({@code recipes/a.json}) in the 1.21.1 spelling ({@code recipe/a.json}); other pack types unchanged. */
    public static ResourceLocation modernLocation(PackType type, ResourceLocation loc) {
        if (type != PackType.SERVER_DATA) return loc;
        String path = toModern(loc.getPath());
        return path.equals(loc.getPath()) ? loc : ResourceLocation.fromNamespaceAndPath(loc.getNamespace(), path);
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

    /**
     * {@code resourceManager.listResources(directory, filter)} of a mod naming a 1.20.1 data folder ({@code structures/trees}): the 1.21.1 folder's
     * files and the folder as written, answered in the spelling the mod asked for (it strips that prefix, then reads each with {@link #getResource}).
     */
    public static Map<ResourceLocation, Resource> listResources(ResourceManager manager, String directory, java.util.function.Predicate<ResourceLocation> filter) {
        String modern = toModern(directory);
        if (modern.equals(directory)) return manager.listResources(directory, filter);
        Map<ResourceLocation, Resource> out = new java.util.LinkedHashMap<>();
        manager.listResources(modern, loc -> filter.test(ResourceLocation.fromNamespaceAndPath(loc.getNamespace(), toLegacy(loc.getPath()))))
                .forEach((loc, r) -> {
                    ResourceLocation asked = ResourceLocation.fromNamespaceAndPath(loc.getNamespace(), toLegacy(loc.getPath()));
                    out.put(asked, legacyRecipe(asked, r));
                });
        manager.listResources(directory, filter).forEach(out::putIfAbsent);
        return out;
    }

    /** {@code resourceManager.listResourceStacks(directory, filter)}, the same: under one name the files of the folder as written come first, those of today's above them. */
    public static Map<ResourceLocation, List<Resource>> listResourceStacks(ResourceManager manager, String directory, java.util.function.Predicate<ResourceLocation> filter) {
        String modern = toModern(directory);
        if (modern.equals(directory)) return manager.listResourceStacks(directory, filter);
        Map<ResourceLocation, List<Resource>> out = new java.util.LinkedHashMap<>();
        manager.listResourceStacks(directory, filter).forEach((loc, all) -> out.put(loc, new java.util.ArrayList<>(all)));
        manager.listResourceStacks(modern, loc -> filter.test(ResourceLocation.fromNamespaceAndPath(loc.getNamespace(), toLegacy(loc.getPath())))).forEach((loc, all) -> {
            ResourceLocation asked = ResourceLocation.fromNamespaceAndPath(loc.getNamespace(), toLegacy(loc.getPath()));
            List<Resource> into = out.computeIfAbsent(asked, k -> new java.util.ArrayList<>());
            for (Resource r : all) into.add(legacyRecipe(asked, r));
        });
        return out;
    }

    /** {@code converter.listMatchingResources(manager)} of a converter for a 1.20.1 folder ({@code FileToIdConverter.json("loot_tables")}); it cuts that name off again. */
    public static Map<ResourceLocation, Resource> listMatchingResources(FileToIdConverter converter, ResourceManager manager) {
        String[] ends = ends(converter);
        return listResources(manager, ends[0], loc -> loc.getPath().endsWith(ends[1]));
    }

    public static Map<ResourceLocation, List<Resource>> listMatchingResourceStacks(FileToIdConverter converter, ResourceManager manager) {
        String[] ends = ends(converter);
        return listResourceStacks(manager, ends[0], loc -> loc.getPath().endsWith(ends[1]));
    }

    /** The folder and the ending of a converter, from what it makes of an id. */
    private static String[] ends(FileToIdConverter converter) {
        String file = converter.idToFile(ResourceLocation.fromNamespaceAndPath("a", "a")).getPath();
        int slash = file.lastIndexOf("/a");
        return new String[] {file.substring(0, slash), file.substring(slash + 2)};
    }

    /** {@code ResourceProvider.getResource(location)}. */
    public static Optional<Resource> getResource(ResourceProvider provider, ResourceLocation loc) {
        ResourceLocation modern = modern(loc);
        if (modern != null) {
            Optional<Resource> found = provider.getResource(modern);
            if (found.isPresent()) return remember(found.map(r -> legacyRecipe(loc, r)), loc);
        }
        Optional<Resource> found = provider.getResource(loc);
        if (found.isEmpty() && EARLY_CLIENT_EVENT.get() != null) found = fromModFiles(loc);
        return remember(found, loc);
    }

    /**
     * An asset the game's own code reads for a legacy event the layer posts early ({@link #duringEarlyClientEvent}): NeoForge's OBJ loader reading a
     * mod's {@code .obj}/{@code .mtl} for a model file the mod parses in its stitch handler. Outside such an event, the provider's answer.
     */
    public static Optional<Resource> getEarlyAsset(ResourceProvider provider, ResourceLocation loc) {
        Optional<Resource> found = provider.getResource(loc);
        return found.isEmpty() && EARLY_CLIENT_EVENT.get() != null ? fromModFiles(loc) : found;
    }

    /** Set while the layer posts a Forge client event earlier than Forge did ({@link #duringEarlyClientEvent}). */
    private static final ThreadLocal<Boolean> EARLY_CLIENT_EVENT = new ThreadLocal<>();

    /**
     * Runs {@code event}, a Forge client event the layer posts while the client packs are still being opened (Forge 36 to 40's
     * {@code TextureStitchEvent.Pre}, which Forge posted once the resources were loaded): on the first load the client's resource manager has no mod
     * pack yet, so an asset a mod reads there (a machine mod's color maps) is looked up in the mods' own files when the manager does not have it.
     */
    public static void duringEarlyClientEvent(Runnable event) {
        Boolean outer = EARLY_CLIENT_EVENT.get();
        EARLY_CLIENT_EVENT.set(Boolean.TRUE);
        try {
            event.run();
        } finally {
            if (outer == null) EARLY_CLIENT_EVENT.remove();
        }
    }

    /** An asset in a mod's own file: the file of the mod named like the namespace first, then every mod file. */
    static Optional<Resource> fromModFiles(ResourceLocation loc) {
        String[] path = ("assets/" + loc.getNamespace() + "/" + loc.getPath()).split("/");
        try {
            net.neoforged.fml.ModList mods = net.neoforged.fml.ModList.get();
            if (mods == null) return Optional.empty();
            List<net.neoforged.neoforgespi.language.IModFileInfo> files = new java.util.ArrayList<>();
            net.neoforged.neoforgespi.language.IModFileInfo own = mods.getModFileById(loc.getNamespace());
            if (own != null) files.add(own);
            files.addAll(mods.getModFiles());
            for (net.neoforged.neoforgespi.language.IModFileInfo info : files) {
                java.nio.file.Path file = info.getFile().findResource(path);
                // the vanilla pack stands in as the source: the pack of the mod is not open yet, and callers read the stream only
                if (java.nio.file.Files.isRegularFile(file)) return Optional.of(new Resource(net.minecraft.client.Minecraft.getInstance().getVanillaPackResources(),
                        () -> java.nio.file.Files.newInputStream(file)));
            }
        } catch (RuntimeException | LinkageError e) {
            // not found
        }
        return Optional.empty();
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
        // a bridged pack whose subclass is bridged too (its listResources calls super's): one translation, so a recipe is converted once
        if (type != PackType.SERVER_DATA || out instanceof ModernOutput) return out;
        return new ModernOutput(type, out);
    }

    /**
     * The listing output of a bridged pack asked for {@code asked}. A caller that asked in the 1.20.1 spelling ({@code "recipes"}: a 1.20.1 mod's own
     * reload listener over the recipe folder) gets the pack's 1.20.1 locations as they are. Respelt to {@code recipe/...}, its id converter, which strips
     * the prefix it asked for, cut a character too many ({@code recipe/miner/x} became the id {@code iner/x}).
     */
    public static PackResources.ResourceOutput output(PackType type, String asked, PackResources.ResourceOutput out) {
        if (type != PackType.SERVER_DATA || out instanceof ModernOutput) return out;
        if (asked != null && !toModern(asked).equals(asked)) return out;
        return new ModernOutput(type, out);
    }

    /** The {@code getResource} of a mod's pack as the mod wrote it. */
    @FunctionalInterface
    public interface Getter {
        IoSupplier<InputStream> get(PackType type, ResourceLocation location);
    }

    /** The {@code listResources} of a mod's pack as the mod wrote it. */
    @FunctionalInterface
    public interface Lister {
        void list(PackType type, String namespace, String path, PackResources.ResourceOutput out);
    }

    /**
     * {@code getResource} of a mod's pack that stands on one of the game's pack classes. What it serves may come from the mod's code, which knows the
     * 1.20.1 folders, or from files the loader has moved to the 1.21.1 ones (its own jar): asked by the old name first, then by the name the game used.
     */
    public static IoSupplier<InputStream> get(Getter own, PackType type, ResourceLocation asked) {
        ResourceLocation old = location(type, asked);
        IoSupplier<InputStream> found = own.get(type, old);
        // under today's name the pack can only hold a file the loader has converted
        return found != null || old.equals(asked) ? content(found, type, asked) : own.get(type, asked);
    }

    /** {@code listResources} of such a pack: the files under the old folder, then those of today's folder that were not among them. */
    public static void list(Lister own, PackType type, String namespace, String asked, PackResources.ResourceOutput out) {
        String old = path(type, asked);
        if (old.equals(asked)) {
            own.list(type, namespace, old, output(type, asked, out));
            return;
        }
        java.util.Set<ResourceLocation> seen = new java.util.HashSet<>();
        PackResources.ResourceOutput modern = output(type, out);
        own.list(type, namespace, old, (loc, in) -> {
            seen.add(modernLocation(type, loc));
            modern.accept(loc, in);
        });
        own.list(type, namespace, asked, (loc, in) -> {
            // a pack that compares beginnings lists recipes/ for recipe too
            if (loc.getPath().startsWith(asked + "/") && seen.add(loc)) out.accept(loc, in);
        });
    }

    /** The listing a bridged pack hands to the caller's output: 1.20.1 locations in the 1.21.1 spelling, recipes in the 1.21.1 shape. */
    private record ModernOutput(PackType type, PackResources.ResourceOutput out) implements PackResources.ResourceOutput {
        @Override
        public void accept(ResourceLocation loc, IoSupplier<InputStream> in) {
            ResourceLocation modern = ResourceLocation.fromNamespaceAndPath(loc.getNamespace(), toModern(loc.getPath()));
            out.accept(modern, content(in, type, modern));
        }
    }

    // ---- the content a mod's own pack serves ---------------------------------------------------------------------------------------------------
    // A pack the mod fills at run time (GTCEu's dynamic data pack: every generated recipe) or serves from a folder of the instance (KubeJS's
    // kubejs/data, written for the pack's own version) holds JSON the loader's data converter never saw: recipes and loot tables are converted here
    // as the loader converts those files of a jar (DataConverter1201).

    private static volatile java.lang.invoke.MethodHandle convert;
    private static volatile boolean convertLooked;

    /**
     * {@code PackResources.getResource(type, location)} of a mod's own pack (the bridge passes the 1.21.1 location asked for): a recipe is handed out
     * or loot table is handed out in the 1.21.1 shape; anything else, and a file the converter cannot read, unchanged.
     */
    public static IoSupplier<InputStream> content(IoSupplier<InputStream> in, PackType type, ResourceLocation location) {
        if (in == null || type != PackType.SERVER_DATA || location == null || !converted(location.getPath())
                || !location.getPath().endsWith(".json") || converter() == null) return in;
        return () -> {
            byte[] bytes;
            try (InputStream raw = in.get()) {
                bytes = raw.readAllBytes();
            }
            return new java.io.ByteArrayInputStream(convertRecipe(location, bytes));
        };
    }

    private static boolean converted(String path) {
        return path.startsWith("recipe/") || path.startsWith("loot_table/") || path.startsWith("advancement/");
    }

    /** A recipe or loot table file the mod wrote, in the shape the loader gives those files of a jar; the bytes themselves when it cannot be converted. */
    static byte[] convertRecipe(ResourceLocation location, byte[] bytes) {
        java.lang.invoke.MethodHandle h = converter();
        if (h == null) return bytes;
        String modern = "data/" + location.getNamespace() + "/" + location.getPath();
        try {
            List<?> out = (List<?>) h.invoke("data/" + location.getNamespace() + "/" + toLegacy(location.getPath()), bytes);
            byte[] first = null;
            for (Object o : out) {
                java.lang.reflect.Method path = Declared.publicMethod(o.getClass(), "path");
                String at = (String) path.invoke(o);
                boolean named = modern.equals(at);
                // a conditional recipe of several choices is several files (name_alt1, ...): under this one name, the first whose conditions hold
                if (!named && (out.size() == 1 || !at.startsWith(modern.substring(0, modern.length() - ".json".length()) + "_alt"))) continue;
                byte[] data = (byte[]) Declared.publicMethod(o.getClass(), "data").invoke(o);
                if (out.size() == 1 || holds(data)) return data;
                if (named) first = data;
            }
            if (first != null) return first;
        } catch (Throwable notConverted) {
            // served as the mod wrote it
        }
        return bytes;
    }

    /** Whether the conditions a converted recipe file carries hold in the reload that reads it. */
    private static boolean holds(byte[] data) {
        var json = com.google.gson.JsonParser.parseString(new String(data, java.nio.charset.StandardCharsets.UTF_8));
        return !json.isJsonObject() || legacyconnector.v1_20_1.net.minecraftforge.common.crafting.CraftingHelper.processConditions(json.getAsJsonObject(), "neoforge:conditions", null);
    }

    /**
     * A data or asset file somebody wrote for an older version ({@code data/x/recipes/a.json}), as the loader converts the same file of a jar: path to
     * bytes, more than one entry when the converter splits it; the file itself without the loader or when it cannot be converted.
     */
    public static Map<String, byte[]> convertFile(String path, byte[] bytes) {
        java.lang.invoke.MethodHandle h = converter();
        if (h == null) return Map.of(path, bytes);
        try {
            Map<String, byte[]> out = new java.util.LinkedHashMap<>();
            for (Object o : (List<?>) h.invoke(path, bytes)) {
                out.put((String) Declared.publicMethod(o.getClass(), "path").invoke(o), (byte[]) Declared.publicMethod(o.getClass(), "data").invoke(o));
            }
            return out;
        } catch (Throwable notConverted) {
            return Map.of(path, bytes);
        }
    }

    /** {@code DataConverter1201.convert(path, data, new Stats())} of the loader (not on this side at compile time), or null without the loader. */
    private static java.lang.invoke.MethodHandle converter() {
        if (convertLooked) return convert;
        synchronized (PackPaths1201.class) {
            if (!convertLooked) {
                try {
                    Class<?> c = Class.forName("org.kylebeep.legacyconnector.loader.resource.DataConverter1201", true, PackPaths1201.class.getClassLoader());
                    Class<?> stats = Class.forName("org.kylebeep.legacyconnector.loader.resource.DataConverter1201$Stats", true, c.getClassLoader());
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

    /** {@code FilePackResources.SPLITTER}: the path splitter of the 1.20.1 class (a private constant that 1.21.1 no longer has). */
    public static com.google.common.base.Splitter filePackSplitter() {
        return com.google.common.base.Splitter.on('/').omitEmptyStrings().limit(3);
    }
}
