package org.kylebeep.legacyconnector.core.pack;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import org.slf4j.LoggerFactory;

/**
 * An in-memory resource/data pack whose content is computed from the loaded legacy mods every time packs reload:
 * translated recipes, ore dictionary tags, mining tags, world generation hooks, and (client) block states, models
 * and code-registered translations. Always enabled and placed on top, except the translated recipes (and the item tags
 * they use): those are a second pack placed at the bottom, so world data packs and KubeJS replace or remove a legacy
 * recipe by its id like any mod's recipe. The dimensions made in code are a third one, also at the bottom: a file of the same dimension in a mod's
 * jar or in a data pack is used instead. Those registered after the old game had read the files are a fourth one, above every other pack.
 */
public final class GeneratedPack implements PackResources {
    /** Produces files for one pack type, keyed by full path ({@code data/ns/recipe/x.json}). */
    public interface Contributor {
        void contribute(PackType type, Map<String, Supplier<byte[]>> out);
    }

    private static final List<Contributor> CONTRIBUTORS = new CopyOnWriteArrayList<>();

    private final PackLocationInfo location;
    private final PackType type;
    /**
     * The pack's files. Several generators write the same tag file (the 1.7.10 and 1.12.2 tool tags both write {@code minecraft:pickaxes},
     * {@code enchantable/mining}, {@code mineable/pickaxe}, ...): a tag file written twice holds the values of both ({@link TagFileMap}),
     * so one legacy version's tags no longer replace another's.
     */
    private final TreeMap<String, Supplier<byte[]>> files = new TagFileMap();

    /** The blockstate files ({@code namespace:blockstates/name.json}) of the resource pack built last. */
    private static volatile Set<String> blockstates = Set.of();

    private static Set<String> blockstateNames(Set<String> paths) {
        String dir = PackType.CLIENT_RESOURCES.getDirectory() + "/";
        Set<String> out = new java.util.HashSet<>();
        for (String path : paths) {
            int slash = path.startsWith(dir) ? path.indexOf('/', dir.length()) : -1;
            if (slash > 0 && path.startsWith("/blockstates/", slash)) out.add(path.substring(dir.length(), slash) + ":" + path.substring(slash + 1));
        }
        return Set.copyOf(out);
    }

    /** Whether the generated resource pack holds this blockstate file, so that an old mod's file of the same name must not be read. */
    static boolean hasBlockstate(ResourceLocation file) {
        return blockstates.contains(file.toString());
    }

    private GeneratedPack(PackLocationInfo location, PackType type, boolean recipes) {
        this(location, type, recipes, false);
    }

    /**
     * @param metadataOnly a pack opened only for its metadata ({@code Pack.ResourcesSupplier.openPrimary}: the pack format, feature
     *        flags and overlays, read once per pack repository scan): no content is generated, see {@code perf.lazyPackMetadata}
     */
    private GeneratedPack(PackLocationInfo location, PackType type, boolean recipes, boolean metadataOnly) {
        this.location = location;
        this.type = type;
        if (metadataOnly) return;
        if (recipes) recipesBuilt = true;
        if (type == PackType.CLIENT_RESOURCES) {
            GameResourcesFolderPack.setTranslatedBlockstates(Map.of());
            if (!recipes) ChosenBlockstates.publish(Map.of());
            GeneratedTranslations.contribute(files);
        }
        boolean late = location.id().equals(LATE_DIMENSIONS), dimensions = late || location.id().equals(DIMENSIONS);
        List<Contributor> all = new java.util.ArrayList<>(recipes ? RECIPE_CONTRIBUTORS : late ? LATE_DIMENSION_CONTRIBUTORS : dimensions ? DIMENSION_CONTRIBUTORS
                : CONTRIBUTORS);
        if (!recipes && !dimensions) all.addAll(LATE_CONTRIBUTORS);
        // a data pack holds no textures and is built on the server thread while the game draws: it must not put off what is drawn
        boolean resources = type == PackType.CLIENT_RESOURCES;
        if (resources && BUILDING.getAndIncrement() == 0) ChosenPacks.reopen();
        StringBuilder slow = new StringBuilder();
        long started = System.nanoTime();
        try {
            for (Contributor c : all) {
                long t = System.nanoTime();
                try {
                    c.contribute(type, files);
                } catch (RuntimeException | LinkageError e) {
                    LoggerFactory.getLogger("LegacyConnector/Pack").error("Generated pack contributor {} failed", c, e);
                }
                long ms = (System.nanoTime() - t) / 1_000_000;
                if (ms >= 100) slow.append(' ').append(contributorName(c)).append('=').append(ms);
            }
        } finally {
            if (resources) BUILDING.decrementAndGet();
        }
        if (type == PackType.CLIENT_RESOURCES && !recipes) {
            addLegacyAtlasFolders(files);
            addLateAtlasSprites(files);
            blockstates = blockstateNames(files.keySet());
        }
        LoggerFactory.getLogger("LegacyConnector/Pack").info("[LegacyConnector/Perf] {} pack built in {} ms; contributors over 100 ms:{}",
                type == PackType.SERVER_DATA ? "data" : "asset", (System.nanoTime() - started) / 1_000_000, slow.isEmpty() ? " none" : slow);
        dump();
        if (SPILL && !files.isEmpty()) {
            PackSpill spill = new PackSpill(location.id());
            files.replaceAll((path, data) -> spill.wrap(data));
        }
        LoggerFactory.getLogger("LegacyConnector/Pack").info("Generated {} {} file(s) for legacy mods (opened by {})", files.size(),
                type == PackType.SERVER_DATA ? "data" : "asset", openedBy());
    }

    /** A contributor's class, or for a lambda the class that declared it (its name up to "$$Lambda"). */
    /** Sprites of one atlas definition ({@code minecraft:blocks} for {@code assets/minecraft/atlases/blocks.json}), asked when the atlas loads. */
    public interface LateAtlasSprites {
        java.util.Collection<ResourceLocation> sprites(ResourceLocation definition);
    }

    private static final List<LateAtlasSprites> LATE_ATLAS_SPRITES = new CopyOnWriteArrayList<>();
    private static final Set<ResourceLocation> LATE_ATLAS_DEFINITIONS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * Sprites that are only known after the pack was built but before the atlases read their definitions, for the atlas definitions named: the
     * generated definition asks {@code provider} when the atlas loader opens it, not when the pack is built. A resource reload builds this pack first
     * and only then runs the reload listeners, and some of them (e.g. NeoForge's geometry loader event at the start of the model reload, which
     * carries legacy {@code ModelRegistryEvent}s) still name sprites before the atlases are scheduled.
     */
    public static void addLateAtlasSprites(java.util.Collection<ResourceLocation> definitions, LateAtlasSprites provider) {
        LATE_ATLAS_DEFINITIONS.addAll(definitions);
        LATE_ATLAS_SPRITES.add(provider);
    }

    /** Set while the atlas loader itself reads an atlas definition ({@code SpriteSourceList.load}, {@code AtlasDefinitionReadMixin}). */
    private static final ThreadLocal<Boolean> ATLAS_LOADER_READ = new ThreadLocal<>();

    /** The atlas loader starts reading a definition on this thread; returns the previous mark for {@link #atlasLoaderReadDone}. */
    public static Boolean atlasLoaderReadStart() {
        Boolean previous = ATLAS_LOADER_READ.get();
        ATLAS_LOADER_READ.set(Boolean.TRUE);
        return previous;
    }

    public static void atlasLoaderReadDone(Boolean previous) {
        if (previous == null) ATLAS_LOADER_READ.remove();
        else ATLAS_LOADER_READ.set(previous);
    }

    /**
     * A late atlas definition: the providers are asked only when the atlas loader reads it. Any other reader (a mod scanning the atlas
     * definitions while its own resources generate inside the reload) gets the definition without the late sprites, at once: the providers
     * post legacy stitch events that wait for the mods' client setup. Never cached ({@link PackSpill}): each read is asked again, so the atlas
     * read after such an early one still gets the full set, and a later reload gets the sprites added since.
     */
    private record LateAtlasDefinition(String path, ResourceLocation definition, Supplier<byte[]> existing) implements PackSpill.Uncached {
        @Override
        public byte[] get() {
            if (ATLAS_LOADER_READ.get() == null) {
                byte[] base = existing == null ? null : existing.get();
                return base != null ? base : "{\"sources\":[]}".getBytes(StandardCharsets.UTF_8);
            }
            return lateAtlasDefinition(path, definition, existing);
        }
    }

    private static void addLateAtlasSprites(Map<String, Supplier<byte[]>> out) {
        if (LATE_ATLAS_SPRITES.isEmpty()) return;
        for (ResourceLocation definition : LATE_ATLAS_DEFINITIONS) {
            String path = "assets/" + definition.getNamespace() + "/atlases/" + definition.getPath() + ".json";
            out.put(path, new LateAtlasDefinition(path, definition, out.get(path)));
        }
    }

    private static byte[] lateAtlasDefinition(String path, ResourceLocation definition, Supplier<byte[]> existing) {
        com.google.gson.JsonObject atlas;
        try {
            atlas = existing == null ? new com.google.gson.JsonObject()
                    : com.google.gson.JsonParser.parseString(new String(existing.get(), StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (RuntimeException e) {
            LoggerFactory.getLogger("LegacyConnector/Pack").warn("The generated atlas configuration {} could not be read; the late sprites go into a new one", path, e);
            atlas = new com.google.gson.JsonObject();
        }
        com.google.gson.JsonArray sources = atlas.has("sources") ? atlas.getAsJsonArray("sources") : new com.google.gson.JsonArray();
        Set<String> seen = new HashSet<>();
        for (var source : sources) {
            if (source.isJsonObject() && source.getAsJsonObject().has("resource")) seen.add(source.getAsJsonObject().get("resource").getAsString());
        }
        for (LateAtlasSprites provider : LATE_ATLAS_SPRITES) {
            java.util.Collection<ResourceLocation> sprites;
            try {
                sprites = provider.sprites(definition);
            } catch (RuntimeException | LinkageError e) {
                LoggerFactory.getLogger("LegacyConnector/Pack").warn("Late atlas sprites of {} failed for {}: {}", provider, definition, e.toString());
                continue;
            }
            if (sprites == null) continue;
            for (ResourceLocation sprite : sprites) {
                if (!seen.add(sprite.toString())) continue;
                com.google.gson.JsonObject single = new com.google.gson.JsonObject();
                single.addProperty("type", "single");
                single.addProperty("resource", sprite.toString());
                sources.add(single);
            }
        }
        atlas.add("sources", sources);
        return atlas.toString().getBytes(StandardCharsets.UTF_8);
    }

    /**
     * The legacy texture folders ({@code textures/blocks}, {@code textures/items}) join the modern block atlas as directory sources, once.
     * Translated jars used to carry these sources each; the atlas merges the configuration of every pack, so a pack with a hundred
     * legacy jars listed every pack two hundred times while the resources reloaded (seconds, on one thread).
     */
    private static void addLegacyAtlasFolders(Map<String, Supplier<byte[]>> out) {
        String path = "assets/minecraft/atlases/blocks.json";
        Supplier<byte[]> existing = out.get(path);
        com.google.gson.JsonObject atlas;
        try {
            atlas = existing == null ? new com.google.gson.JsonObject()
                    : com.google.gson.JsonParser.parseString(new String(existing.get(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (RuntimeException e) {
            LoggerFactory.getLogger("LegacyConnector/Pack").warn("The generated block atlas configuration could not be read; the legacy folders are added to a new one", e);
            atlas = new com.google.gson.JsonObject();
        }
        com.google.gson.JsonArray sources = atlas.has("sources") ? atlas.getAsJsonArray("sources") : new com.google.gson.JsonArray();
        com.google.gson.JsonArray merged = new com.google.gson.JsonArray();
        for (String folder : new String[] {"blocks", "items"}) {
            if (org.kylebeep.legacyconnector.core.client.SuffixedSprites.registered()) {
                com.google.gson.JsonObject suffixed = new com.google.gson.JsonObject();
                suffixed.addProperty("type", org.kylebeep.legacyconnector.core.client.SuffixedSprites.ID.toString());
                suffixed.addProperty("source", folder);
                merged.add(suffixed);
            }
            com.google.gson.JsonObject dir = new com.google.gson.JsonObject();
            dir.addProperty("type", "directory");
            dir.addProperty("source", folder);
            dir.addProperty("prefix", folder + "/");
            merged.add(dir);
        }
        for (var s : sources) if (!merged.contains(s)) merged.add(s);
        atlas.add("sources", merged);
        byte[] bytes = atlas.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
        out.put(path, () -> bytes);
    }

    /** The recipe pack was built in this game (a singleplayer world's data, or an earlier join). */
    private static volatile boolean recipesBuilt;

    private static String contributorName(Contributor c) {
        String n = c.getClass().getName();
        int lambda = n.indexOf("$$Lambda");
        if (lambda >= 0) n = n.substring(0, lambda);
        return n.substring(n.lastIndexOf('.') + 1);
    }

    /**
     * The game code that opened the pack (the first frames outside this class and the pack machinery): every build translates all legacy
     * assets or data again, so an unexpected extra build shows in the log with its cause.
     */
    private static String openedBy() {
        try {
            return StackWalker.getInstance().walk(frames -> frames
                    .filter(f -> !f.getClassName().startsWith("org.kylebeep.legacyconnector.core.pack.")
                            && !f.getClassName().startsWith("net.minecraft.server.packs.")
                            && !f.getClassName().startsWith("java.") && !f.getClassName().startsWith("jdk."))
                    .limit(3)
                    .map(f -> f.getClassName().substring(f.getClassName().lastIndexOf('.') + 1) + "." + f.getMethodName())
                    .collect(java.util.stream.Collectors.joining(" < ")));
        } catch (RuntimeException e) {
            return "?";
        }
    }

    /** perf.packSpill: file contents leave the heap once read (see PackSpill). */
    private static final boolean SPILL = org.kylebeep.legacyconnector.core.LegacyConfig.perfPackSpill();

    private static final java.util.concurrent.atomic.AtomicInteger BUILDING = new java.util.concurrent.atomic.AtomicInteger();

    /**
     * Whether a generated resource pack (not a data pack) is being built right now. Legacy mods' TextureStitchEvent.Pre handlers run then (the sprites they
     * register become atlas sources), before the resources being reloaded are visible: a texture they bind or load at that
     * moment (OpenComputers preloads its model textures) could not be found (FileNotFoundException logged for files that exist).
     */
    public static boolean building() {
        return BUILDING.get() > 0;
    }

    /** Runs code that must see {@link #building()} as true (legacy handlers that run before any resources are visible). */
    public static void whileBuilding(Runnable action) {
        BUILDING.incrementAndGet();
        try {
            action.run();
        } finally {
            BUILDING.decrementAndGet();
        }
    }

    public static void addContributor(Contributor c) {
        CONTRIBUTORS.add(c);
    }

    private static final List<Contributor> LATE_CONTRIBUTORS = new CopyOnWriteArrayList<>();

    private static final List<Contributor> RECIPE_CONTRIBUTORS = new CopyOnWriteArrayList<>();

    /** A contributor of translated recipes and the item tags they use (server data only), served by the bottom pack. */
    public static void addRecipeContributor(Contributor c) {
        RECIPE_CONTRIBUTORS.add(c);
    }

    /** The pack of dimensions made in code, below every other pack. */
    public static final String DIMENSIONS = "legacyconnector_legacy_dimensions";

    private static final List<Contributor> DIMENSION_CONTRIBUTORS = new CopyOnWriteArrayList<>();

    /** A contributor of dimensions and dimension types (server data only), served by a bottom pack. */
    public static void addDimensionContributor(Contributor c) {
        DIMENSION_CONTRIBUTORS.add(c);
    }

    /** The pack of dimensions registered in code after the packs' files had been read, above every other pack. */
    public static final String LATE_DIMENSIONS = "legacyconnector_late_dimensions";

    private static final List<Contributor> LATE_DIMENSION_CONTRIBUTORS = new CopyOnWriteArrayList<>();

    /**
     * A contributor of dimensions and dimension types that count whatever file there is (server data only). Their pack stays on top: it is never in a world's
     * list of packs, where a pack added later would go above it, and the game puts a required pack that is not in the list at its fixed place.
     */
    public static void addLateDimensionContributor(Contributor c) {
        LATE_DIMENSION_CONTRIBUTORS.add(c);
    }

    /** A contributor that runs after all others (it reads what they generated or collected, e.g. sprites for the block atlas). */
    public static void addLateContributor(Contributor c) {
        LATE_CONTRIBUTORS.add(c);
    }

    public static void onAddPackFinders(AddPackFindersEvent event) {
        PackType type = event.getPackType();
        if (type == PackType.SERVER_DATA && event.isTrusted()) {
            // The client's known packs, asked on every join: files it need not be sent because it has them as well. A required pack is always selected
            // there and was built in full on the main thread, though the server never names a generated pack as known and sends what is in it. The top
            // pack is of no use there. Building the recipe pack also fills the tables a client reads the server's recipes by (RecipeBridge), so
            // it is built if this game has not done so yet, or recipes changed since: once, for a client that joins a dedicated server.
            if (!recipesBuilt || LegacyRecipeSync.changed()) addPack(event, "legacyconnector_legacy_recipes", "Legacy Connector: legacy mod recipes", type, true, Pack.Position.BOTTOM);
            return;
        }
        String id = type == PackType.SERVER_DATA ? "legacyconnector_legacy_data" : GeneratedPackOrder.ASSETS;
        addPack(event, id, "Legacy Connector: legacy mod content", type, false, Pack.Position.TOP);
        if (type == PackType.CLIENT_RESOURCES) LegacyRuntimePacks1122.onAddPackFinders(event);
        if (type == PackType.CLIENT_RESOURCES) ChosenBlockstates.onAddPackFinders(event);
        if (type == PackType.SERVER_DATA) addPack(event, "legacyconnector_legacy_recipes", "Legacy Connector: legacy mod recipes", type, true, Pack.Position.BOTTOM);
        if (type == PackType.SERVER_DATA) addPack(event, DIMENSIONS, "Legacy Connector: legacy mod dimensions", type, false, Pack.Position.BOTTOM);
        if (type == PackType.SERVER_DATA && !LATE_DIMENSION_CONTRIBUTORS.isEmpty()) {
            Pack late = pack(LATE_DIMENSIONS, "Legacy Connector: legacy mod dimensions", type, false, NEVER_LISTED, new PackSelectionConfig(true, Pack.Position.TOP, true));
            if (late != null) event.addRepositorySource(consumer -> consumer.accept(late.hidden()));
        }
    }

    /** Not written into a world's list of packs by itself. */
    private static final PackSource NEVER_LISTED = PackSource.create(java.util.function.UnaryOperator.identity(), false);

    private static void addPack(AddPackFindersEvent event, String id, String title, PackType type, boolean recipes, Pack.Position position) {
        Pack pack = pack(id, title, type, recipes, PackSource.BUILT_IN, new PackSelectionConfig(true, position, false));
        if (pack != null) event.addRepositorySource(consumer -> consumer.accept(pack));
    }

    private static Pack pack(String id, String title, PackType type, boolean recipes, PackSource source, PackSelectionConfig place) {
        PackLocationInfo info = new PackLocationInfo(id, Component.literal(title), source, Optional.empty());
        Pack.ResourcesSupplier supplier = new Pack.ResourcesSupplier() {
            @Override
            public PackResources openPrimary(PackLocationInfo location) {
                // read for the pack metadata only (Pack.readPackMetadata, NeoForge's readMeta), which needs no generated file
                return new GeneratedPack(location, type, recipes, org.kylebeep.legacyconnector.core.LegacyConfig.perfLazyPackMetadata());
            }

            @Override
            public PackResources openFull(PackLocationInfo location, Pack.Metadata metadata) {
                return new GeneratedPack(location, type, recipes);
            }
        };
        return Pack.readMetaAndCreate(info, supplier, type, place);
    }

    private static IoSupplier<InputStream> stream(Supplier<byte[]> data) {
        return () -> {
            try {
                return new ByteArrayInputStream(data.get());
            } catch (java.io.UncheckedIOException e) {
                throw e.getCause();
            }
        };
    }

    @Override
    public IoSupplier<InputStream> getRootResource(String... elements) {
        if (elements.length == 1 && elements[0].equals(PACK_META)) {
            int format = SharedConstants.getCurrentVersion().getPackVersion(type);
            byte[] meta = ("{\"pack\":{\"pack_format\":" + format + ",\"description\":\"Legacy Connector legacy content\"}}").getBytes(StandardCharsets.UTF_8);
            return () -> new ByteArrayInputStream(meta);
        }
        return null;
    }

    @Override
    public IoSupplier<InputStream> getResource(PackType packType, ResourceLocation location) {
        if (packType != type) return null;
        Supplier<byte[]> data = files.get(packType.getDirectory() + "/" + location.getNamespace() + "/" + location.getPath());
        return data == null ? null : stream(data);
    }

    @Override
    public void listResources(PackType packType, String namespace, String path, ResourceOutput output) {
        if (packType != type) return;
        String prefix = packType.getDirectory() + "/" + namespace + "/" + path + "/";
        String root = packType.getDirectory() + "/" + namespace + "/";
        for (var e : files.tailMap(prefix, true).entrySet()) {
            if (!e.getKey().startsWith(prefix)) break;
            ResourceLocation rl = ResourceLocation.tryBuild(namespace, e.getKey().substring(root.length()));
            if (rl != null) output.accept(rl, stream(e.getValue()));
        }
    }

    @Override
    public Set<String> getNamespaces(PackType packType) {
        Set<String> out = new HashSet<>();
        if (packType != type) return out;
        String dir = packType.getDirectory() + "/";
        for (String k : files.keySet()) {
            int slash = k.indexOf('/', dir.length());
            if (k.startsWith(dir) && slash > 0) out.add(k.substring(dir.length(), slash));
        }
        return out;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getMetadataSection(MetadataSectionSerializer<T> serializer) {
        if (serializer.getMetadataSectionName().equals("pack")) {
            return (T) new PackMetadataSection(Component.literal("Legacy Connector legacy content"), SharedConstants.getCurrentVersion().getPackVersion(type));
        }
        if (serializer.getMetadataSectionName().equals(net.minecraft.server.packs.resources.ResourceFilterSection.TYPE.getMetadataSectionName())) {
            return (T) blockstateFilter();
        }
        return null;
    }

    /**
     * A pack filter hiding the legacy mods' own blockstate files that this pack replaces. Modern Minecraft loads the blockstate file of
     * every pack and merges them, bottom pack first, and one file that fails to parse aborts the whole stack: a 1.12 Forge blockstate
     * ("forge_marker": 1 with an "inventory": [{}] variant that takes its model from "defaults") made the block's translated
     * {@code meta=N} file in this pack unread, so the block drew as the missing model (Scape and Run: Parasites' gore piles "goresim",
     * stairs, double slabs, bushes; #110). The translation is complete, so the legacy file below is dropped. Vanilla's own namespace is
     * never filtered.
     */
    private net.minecraft.server.packs.resources.ResourceFilterSection blockstateFilter() {
        if (type != PackType.CLIENT_RESOURCES) return null;
        Set<String> namespaces = new java.util.TreeSet<>();
        Set<String> names = new java.util.TreeSet<>();
        Map<String, StringBuilder> original = new TreeMap<>();
        String dir = type.getDirectory() + "/";
        for (String k : files.keySet()) {
            if (!k.startsWith(dir) || !k.endsWith(".json")) continue;
            int slash = k.indexOf('/', dir.length());
            if (slash < 0 || !k.startsWith("/blockstates/", slash) || k.indexOf('/', slash + "/blockstates/".length()) >= 0) continue;
            String namespace = k.substring(dir.length(), slash);
            if (namespace.equals("minecraft")) continue;
            String name = k.substring(slash + "/blockstates/".length(), k.length() - ".json".length());
            namespaces.add(namespace);
            names.add(name);
            StringBuilder sb = original.computeIfAbsent(namespace, n -> new StringBuilder());
            if (sb.length() > 0) sb.append('|');
            sb.append(java.util.regex.Pattern.quote(name));
        }
        if (names.isEmpty()) return null;
        com.google.gson.JsonArray block = new com.google.gson.JsonArray();
        // MultiPackResourceManager tests namespace and path predicates independently. Its
        // isPathFiltered checks every expression, even those for other namespaces. This single
        // prefix-factored union preserves those exact predicates without scanning one regex per mod.
        String namespaceRegex = ExactRegexAlternation.of(namespaces);
        String pathRegex = ExactRegexAlternation.of(names);
        if (namespaceRegex != null && pathRegex != null) {
            com.google.gson.JsonObject pattern = new com.google.gson.JsonObject();
            pattern.addProperty("namespace", "^(?:" + namespaceRegex + ")$");
            pattern.addProperty("path", "^blockstates/(?:" + pathRegex + ")\\.json$");
            block.add(pattern);
        } else {
            // Unusually long or non-BMP names keep the previous filter representation.
            for (var e : original.entrySet()) {
                com.google.gson.JsonObject pattern = new com.google.gson.JsonObject();
                pattern.addProperty("namespace", "^" + java.util.regex.Pattern.quote(e.getKey()) + "$");
                pattern.addProperty("path", "^blockstates/(?:" + e.getValue() + ")\\.json$");
                block.add(pattern);
            }
        }
        com.google.gson.JsonObject section = new com.google.gson.JsonObject();
        section.add("block", block);
        try {
            return net.minecraft.server.packs.resources.ResourceFilterSection.TYPE.fromJson(section);
        } catch (RuntimeException e) {
            LoggerFactory.getLogger("LegacyConnector/Pack").warn("Could not build the blockstate filter of the generated pack", e);
            return null;
        }
    }

    @Override
    public PackLocationInfo location() {
        return location;
    }

    @Override
    public void close() {
    }

    /** {@code debug.dumpPacks}: writes this pack's files to {@code <folder>/<pack id>/}, replacing the previous dump of the same pack. */
    private void dump() {
        java.nio.file.Path root = org.kylebeep.legacyconnector.core.LegacyConfig.dumpPacksDir();
        if (root == null || files.isEmpty()) return;
        java.nio.file.Path dir = root.resolve(location.id().replaceAll("[^A-Za-z0-9._-]", "_") + (type == PackType.SERVER_DATA ? "_data" : "_assets"));
        int written = 0;
        try {
            if (java.nio.file.Files.isDirectory(dir)) {
                try (var walk = java.nio.file.Files.walk(dir)) {
                    for (java.nio.file.Path p : (Iterable<java.nio.file.Path>) walk.sorted(java.util.Comparator.reverseOrder())::iterator) java.nio.file.Files.deleteIfExists(p);
                }
            }
            for (var e : files.entrySet()) {
                java.nio.file.Path out = dir.resolve(e.getKey()).normalize();
                if (!out.startsWith(dir)) continue;
                byte[] bytes;
                try {
                    bytes = e.getValue().get();
                } catch (RuntimeException ex) {
                    continue;
                }
                if (bytes == null) continue;
                java.nio.file.Files.createDirectories(out.getParent());
                java.nio.file.Files.write(out, bytes);
                written++;
            }
            LoggerFactory.getLogger("LegacyConnector/Pack").info("Dumped {} generated file(s) to {}", written, dir.toAbsolutePath());
        } catch (java.io.IOException | RuntimeException e) {
            LoggerFactory.getLogger("LegacyConnector/Pack").warn("Could not dump the generated pack to {}: {}", dir.toAbsolutePath(), e.toString());
        }
    }

    /** A file map that unions the values of a tag file written more than once, instead of keeping only one copy. */
    static final class TagFileMap extends TreeMap<String, Supplier<byte[]>> {
        static boolean isTag(String path) {
            return path.startsWith("data/") && path.contains("/tags/") && path.endsWith(".json");
        }

        @Override
        public Supplier<byte[]> put(String key, Supplier<byte[]> value) {
            Supplier<byte[]> old = super.get(key);
            if (old == null || value == null || !isTag(key)) return super.put(key, value);
            return super.put(key, union(old, value));
        }

        @Override
        public Supplier<byte[]> merge(String key, Supplier<byte[]> value, java.util.function.BiFunction<? super Supplier<byte[]>, ? super Supplier<byte[]>, ? extends Supplier<byte[]>> fn) {
            if (!isTag(key)) return super.merge(key, value, fn);
            Supplier<byte[]> old = super.get(key);
            Supplier<byte[]> merged = old == null ? value : union(old, value);
            super.put(key, merged);
            return merged;
        }

        static Supplier<byte[]> union(Supplier<byte[]> a, Supplier<byte[]> b) {
            return () -> {
                byte[] x = a.get(), y = b.get();
                try {
                    com.google.gson.JsonObject jx = com.google.gson.JsonParser.parseString(new String(x, StandardCharsets.UTF_8)).getAsJsonObject();
                    com.google.gson.JsonObject jy = com.google.gson.JsonParser.parseString(new String(y, StandardCharsets.UTF_8)).getAsJsonObject();
                    com.google.gson.JsonObject out = new com.google.gson.JsonObject();
                    boolean replace = (jx.has("replace") && jx.get("replace").getAsBoolean()) || (jy.has("replace") && jy.get("replace").getAsBoolean());
                    out.addProperty("replace", replace);
                    com.google.gson.JsonArray values = new com.google.gson.JsonArray();
                    Set<String> seen = new HashSet<>();
                    for (com.google.gson.JsonObject j : List.of(jx, jy)) {
                        if (!j.has("values")) continue;
                        for (com.google.gson.JsonElement v : j.getAsJsonArray("values")) {
                            String id = v.isJsonObject() ? v.getAsJsonObject().get("id").getAsString() : v.getAsString();
                            if (seen.add(id)) values.add(v);
                        }
                    }
                    out.add("values", values);
                    // NeoForge's "remove": what either copy takes out of the tag stays taken out
                    com.google.gson.JsonArray removed = new com.google.gson.JsonArray();
                    for (com.google.gson.JsonObject j : List.of(jx, jy)) {
                        if (j.has("remove")) for (com.google.gson.JsonElement v : j.getAsJsonArray("remove")) if (!removed.contains(v)) removed.add(v);
                    }
                    if (!removed.isEmpty()) out.add("remove", removed);
                    return out.toString().getBytes(StandardCharsets.UTF_8);
                } catch (RuntimeException e) {
                    return y; // not a tag file after all: the later copy, as before
                }
            };
        }
    }
}
