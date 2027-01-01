package org.kylebeep.legacyconnector.v1_12_2;

import org.kylebeep.legacyconnector.core.flags.Flags;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.properties.IProperty;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import org.kylebeep.legacyconnector.core.Ids;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Generated client assets for 1.12.2 blocks: a modern block keeps its legacy state as one META property, so each block's own
 * blockstate file is rewritten to variants keyed by {@code meta=N}.
 *
 * <p>Every meta of every block gets a model that exists. The state of a meta is the one the block's {@code getMetaFromState} maps to it
 * (several states share a meta: the one closest to the block's default state is drawn). A state's variant is built the way Forge 1.12
 * read a blockstate file: the {@code defaults}, then {@code normal}, then the entry of each of the state's properties in file order
 * (a property name with a table of values), with textures and custom data merged, rotations added ({@code x}/{@code y} or a Forge
 * {@code transform} rotation) and the other keys replaced; {@code submodel}s and vanilla {@code multipart} files become modern multipart
 * on {@code meta}. Models in custom loaders ({@code forge:multi-layer} names the real variant in its custom data, {@code forge:fluid})
 * and models that do not exist fall back to a plain cube with the variant's first texture, never a missing model. The log prints how
 * many blockstates were translated and how many fell back.</p>
 */
public final class Assets1122 implements GeneratedPack.Contributor {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Assets");
    private static final Gson GSON = new Gson();

    private static final class Stats {
        int translated;
        int fellBack;
        int cutout;
        int translucent;
        int solid;
        final List<String> fallbacks = new ArrayList<>();
    }

    /** The variant of one state while it is built: the weighted alternatives, and the submodels that are drawn in addition. */
    private static final class Acc {
        List<JsonObject> alts = new ArrayList<>();
        List<JsonObject> subs = new ArrayList<>();
    }

    /** The result for one meta: the variant JSON (object or weighted array, null when only parts are drawn) and the extra multipart models. */
    private static final class Res {
        JsonElement model;
        final List<JsonElement> parts = new ArrayList<>();
        String fallback;
        boolean empty;
        /** Nothing names a model or a submodel for the state: {@code model} is the stand-in cube. */
        boolean modelless;
        /** No part of a multipart file applies to the state: a model without faces, with the particles and the display of the file's first part. */
        JsonElement nothing;
        /** Of a metadata's look that is another state's: the one of the state itself ({@link #nothing}), which 1.12 drew there. */
        JsonElement ofStored;

        /** All that is drawn in the world. */
        List<JsonElement> drawn() {
            if (ofStored != null) return List.of(ofStored);
            List<JsonElement> all = new ArrayList<>();
            if (model != null) all.add(model);
            all.addAll(parts);
            if (all.isEmpty() && nothing != null) all.add(nothing);
            return all;
        }
    }

    @Override
    public void contribute(PackType type, Map<String, Supplier<byte[]>> out) {
        String selfTest = Flags.ASSETS_SELF_TEST.get();
        if (type == PackType.SERVER_DATA && selfTest != null) {
            // a dedicated server never loads client assets: the self test runs the translation anyway and can write the result to a directory
            Map<String, Supplier<byte[]>> files = new TreeMap<>();
            translateAll(files, false);
            if (!selfTest.equals("true") && !selfTest.isEmpty()) {
                for (var e : files.entrySet()) {
                    try {
                        java.nio.file.Path path = java.nio.file.Path.of(selfTest, e.getKey());
                        java.nio.file.Files.createDirectories(path.getParent());
                        java.nio.file.Files.write(path, e.getValue().get());
                    } catch (IOException | RuntimeException ex) {
                        LOG.warn("Could not write {}: {}", e.getKey(), ex.toString());
                    }
                }
            }
            return;
        }
        if (type != PackType.CLIENT_RESOURCES) return;
        translateAll(out, true);
        org.kylebeep.legacyconnector.v1_12_2.bridge.Pictures1122.assets(out);
        org.kylebeep.legacyconnector.v1_7_10.client.LegacyGuiTextures.toasts(out);
    }

    /**
     * perf.shareBlockModels: generated variant models (a model with the variant's textures) by namespace and content, so variants
     * that name the same model and textures (the metadata values of one look) share one file and one baked model.
     */
    private static final boolean SHARE_MODELS = org.kylebeep.legacyconnector.core.LegacyConfig.perfShareBlockModels();
    private static final Map<String, String> GENERATED_MODELS = new java.util.concurrent.ConcurrentHashMap<>();

    /** A model's key in {@link #GENERATED_MODELS}: a digest of its text, since the texts of a large pack's models took 30 MB for as long as the game ran. */
    private static String modelKey(String namespace, String json) {
        return namespace + "|" + com.google.common.hash.Hashing.sha256().hashString(json, StandardCharsets.UTF_8);
    }

    /** A block variant whose model a mod's own ModelLoader loads ({@code ns:path} is the model below models/, with the block/ folder). */
    /** {@code state} is null for the variant of a metadata state, else the legacy state beyond the metadata whose variant it is (a connection state). */
    /** {@code alternative} is its place in a list of weighted alternatives (one is picked by position), 0 when the variant is no list. */
    public record LoaderVariant(ResourceLocation block, int meta, String ns, String path, JsonObject source, IBlockState state, int alternative) {
        /** The alternative's weight in its list. */
        public int weight() {
            return source.has("weight") && source.get("weight").isJsonPrimitive() ? Math.max(1, source.get("weight").getAsInt()) : 1;
        }
    }

    /** The state beyond a block's metadata whose variant is being resolved (see stateModels). */
    private static final ThreadLocal<IBlockState> LOADER_STATE = new ThreadLocal<>();

    /**
     * The loader variants, submodels and stand-in states of the run being translated. A translation can run while the previous result is
     * being baked on a resource-reload worker (a pack listing rebuilt during startup's model bake), so readers get the result of the last
     * finished run ({@link #publishTranslation}), never a list that run is still clearing and refilling: the bake read an empty list once
     * and every custom-loader block (The Betweenlands' grass and plants, Blockcraftery, JAOPCA...) kept its stand-in cube.
     */
    private static final List<LoaderVariant> LOADER_VARIANTS = java.util.Collections.synchronizedList(new ArrayList<>());
    /** What the two lists hold, by block, metadata, state and place: a block's connections can be tens of thousands. */
    private static final Set<List<Object>> LOADER_KEYS = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static volatile List<LoaderVariant> publishedLoaderVariants = List.of();
    private static volatile List<LoaderSub> publishedLoaderSubs = List.of();
    private static volatile java.util.Set<String> publishedFallbackStates = java.util.Set.of();

    private static void publishTranslation() {
        publishedLoaderVariants = List.copyOf(LOADER_VARIANTS);
        publishedLoaderSubs = List.copyOf(LOADER_SUBS);
        publishedFallbackStates = java.util.Set.copyOf(FALLBACK_STATES);
    }

    /**
     * A submodel of a block variant whose model a mod's own ModelLoader loads (Forge's "submodel": drawn in addition to the variant's model;
     * The Betweenlands' poison ivy has a blank model and one submodel per connected side). {@code index} is the order in the variant.
     * {@code alternative} is the weighted alternative the submodel belongs to, -1 for one of all of them, and {@code choice} the entry of a list
     * submodel (one of the list is drawn), 0 when it is no list.
     */
    public record LoaderSub(ResourceLocation block, int meta, int index, String ns, String path, JsonObject source, IBlockState state, int alternative,
            int choice) {}

    /** What a model key made by {@link #finish} names: the metadata or state, the weighted alternative, the choice of a list submodel, the submodel. */
    private static final java.util.regex.Pattern MODEL_KEY =
            java.util.regex.Pattern.compile("(?:meta_(?<meta>\\d+)|state_\\d+)(?:_(?<alt>\\d+))?(?:_c(?<choice>\\d+))?(?:_sub(?<sub>\\d+))?");

    /** The loader submodel a key names; one of an alternative's own has a choice in its key, and one without belongs to every alternative. */
    static LoaderSub loaderSub(java.util.regex.Matcher key, ResourceLocation block, int meta, String ns, String path, JsonObject source, IBlockState state) {
        boolean own = key.group("choice") != null;
        int alternative = !own ? -1 : key.group("alt") == null ? 0 : Integer.parseInt(key.group("alt"));
        return new LoaderSub(block, meta, Integer.parseInt(key.group("sub")), ns, path, source, state, alternative,
                own ? Integer.parseInt(key.group("choice")) : 0);
    }

    /** Matches a model key (see {@link #MODEL_KEY}). */
    static java.util.regex.Matcher modelKey(String key) {
        return MODEL_KEY.matcher(key);
    }

    private static void addLoaderSub(LoaderSub sub) {
        if (LOADER_KEYS.add(Arrays.asList(sub.block(), sub.meta(), sub.state(), sub.alternative(), sub.choice(), sub.index()))) LOADER_SUBS.add(sub);
    }

    /** Whether the variant a submodel belongs to (its own alternative, or any of them) is baked from a mod's loader. */
    private static boolean ofLoaderVariant(LoaderSub sub) {
        return LOADER_KEYS.contains(Arrays.asList(sub.block(), sub.meta(), sub.state(), sub.alternative() < 0 ? "any" : (Object) sub.alternative()));
    }

    private static final List<LoaderSub> LOADER_SUBS = java.util.Collections.synchronizedList(new ArrayList<>());

    /** The loader submodels of all block variants. */
    public static List<LoaderSub> loaderSubs() {
        // a translation still running (translateAll holds the class lock) is waited for: its result is the one the bake must use
        synchronized (Assets1122.class) {
            return publishedLoaderSubs;
        }
    }

    /**
     * Modern state locations ("ns:block#meta=N") drawn by a stand-in cube because the legacy block had no usable model json (1.12 drew the missing model there),
     * and the locations ("ns:item#inventory") of items without a model file that got the empty built-in model, a flat model of their texture or their
     * block's stand-in cube.
     */
    private static final java.util.Set<String> FALLBACK_STATES = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** Whether a state location has only a stand-in model (see {@link #FALLBACK_STATES}). */
    public static boolean isStandIn(net.minecraft.client.resources.model.ModelResourceLocation location) {
        return publishedFallbackStates.contains(location.id() + "#" + location.variant());
    }

    /**
     * The item locations ("ns:name#variant") drawn from a {@code forge:forgebucket} variant. The json written for them is a flat stand-in; on the client
     * CustomModels1122 puts Forge's dynamic bucket in its place, also when no mod has a model loader.
     */
    private static final java.util.Set<String> DYNAMIC_BUCKETS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** Whether any item is drawn by Forge's dynamic bucket (waits for a translation still running, as {@link #loaderSubs}). */
    public static boolean hasDynamicBuckets() {
        synchronized (Assets1122.class) {
            return !DYNAMIC_BUCKETS.isEmpty();
        }
    }

    /** The block variants whose models come from the mods' custom model loaders. */
    public static List<LoaderVariant> loaderVariants() {
        synchronized (Assets1122.class) {
            return publishedLoaderVariants;
        }
    }

    /** Whether a mod's code in the game's own reader of model files makes a model of its own of a file that is there. */
    private static boolean readerMakes(String ns, String path) {
        return legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoaderRegistry.mcc$readerMakes(
                new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(ns, "models/" + path));
    }

    private static boolean loaderAccepts(String ns, String path) {
        try {
            return legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoaderRegistry.mcc$loaderFor(
                    new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(ns, "models/" + path)) != null;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** Translation caches are shared, so serialize builds and discard thread-local file views even on failure. */
    private static synchronized void translateAll(Map<String, Supplier<byte[]>> out, boolean clientPack) {
        try {
            if (clientPack) openItemSourcePacks();
            translateAllLocked(out, clientPack);
            publishTranslation();
        } finally {
            closeItemSourcePacks();
            FORGE_MARKER.remove();
            EXTERNAL_BLOCKSTATES.remove();
            USED_EXTERNAL_BLOCKSTATES.remove();
        }
    }

    /** A reload-local view of the selected raw packs, highest priority first. */
    private record ItemSourcePack(net.minecraft.server.packs.PackResources resources, Set<String> namespaces,
            net.minecraft.server.packs.resources.ResourceFilterSection filter) { }
    private static final ThreadLocal<java.util.List<ItemSourcePack>> ITEM_SOURCE_PACKS = new ThreadLocal<>();
    private static final ThreadLocal<Map<ResourceLocation, java.util.Optional<JsonObject>>> ITEM_SOURCE_CACHE = new ThreadLocal<>();

    private static void openItemSourcePacks() {
        java.util.List<ItemSourcePack> opened = new java.util.ArrayList<>();
        try {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc == null || mc.getResourcePackRepository() == null) return;
            var packs = new java.util.ArrayList<>(mc.getResourcePackRepository().getSelectedPacks());
            java.util.Collections.reverse(packs);
            for (var pack : packs) {
                // Opening the pack currently being generated would recurse; the runtime
                // model pack contains our synthetic models rather than source blockstates.
                if (pack.getId().equals("legacyconnector_legacy_assets") || pack.getId().equals("legacyconnector_runtime_models")) continue;
                var resources = pack.open();
                try {
                    net.minecraft.server.packs.resources.ResourceFilterSection filter = null;
                    try { filter = resources.getMetadataSection(net.minecraft.server.packs.resources.ResourceFilterSection.TYPE); }
                    catch (IOException ignored) { /* the host ignores malformed pack filters too */ }
                    opened.add(new ItemSourcePack(resources, resources.getNamespaces(net.minecraft.server.packs.PackType.CLIENT_RESOURCES), filter));
                } catch (RuntimeException | LinkageError e) {
                    try { resources.close(); } catch (Exception ignored) { }
                    throw e;
                }
            }
            ITEM_SOURCE_PACKS.set(opened);
            ITEM_SOURCE_CACHE.set(new java.util.HashMap<>());
        } catch (RuntimeException | LinkageError e) {
            for (var pack : opened) try { pack.resources().close(); } catch (Exception ignored) { }
            LOG.warn("Cannot inspect the selected resource packs for legacy item variants; keeping existing item models", e);
        }
    }

    private static void closeItemSourcePacks() {
        var packs = ITEM_SOURCE_PACKS.get();
        ITEM_SOURCE_PACKS.remove();
        ITEM_SOURCE_CACHE.remove();
        if (packs != null) for (var pack : packs) try { pack.resources().close(); } catch (Exception ignored) { }
    }

    /** Returns the winning unconverted blockstate; failures never select a lower pack. */
    private static JsonObject winningItemBlockstate(ResourceLocation id) {
        var cache = ITEM_SOURCE_CACHE.get();
        if (cache == null) return null;
        JsonObject source = cache.computeIfAbsent(id, key -> java.util.Optional.ofNullable(findWinningItemBlockstate(key))).orElse(null);
        return source == null ? null : source.deepCopy();
    }

    private static JsonObject findWinningItemBlockstate(ResourceLocation id) {
        var packs = ITEM_SOURCE_PACKS.get();
        if (packs == null) return null;
        ResourceLocation file = id.withPrefix("blockstates/").withSuffix(".json");
        for (var entry : packs) {
            try {
                var pack = entry.resources();
                var resource = !entry.namespaces().contains(file.getNamespace()) ? null
                        : pack instanceof org.kylebeep.legacyconnector.core.pack.GameResourcesFolderPack folder
                                ? folder.rawResource(file) : pack.getResource(net.minecraft.server.packs.PackType.CLIENT_RESOURCES, file);
                if (resource != null) {
                    try (var in = resource.get(); var reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                        var json = JsonParser.parseReader(reader);
                        return json.isJsonObject() ? json.getAsJsonObject() : null;
                    }
                }
                // FallbackResourceManager returns a pack's own resource first, then
                // stops if that pack filters lower-priority copies of the path.
                var filter = entry.filter();
                if (filter != null && filter.isNamespaceFiltered(file.getNamespace()) && filter.isPathFiltered(file.getPath())) return null;
            } catch (IOException | RuntimeException e) {
                return null;
            }
        }
        return null;
    }

    /**
     * Reads and parses, on every core, the files of the legacy mods' namespaces the serial translation below reads one at a time: model
     * and blockstate JSON (into the parsed-file cache), OBJ/MTL text, and whether block textures have transparent texels. The translation
     * itself stays serial (it calls mods' state code and fills one ordered file map); it then finds these in the caches. A blockstate a
     * resource pack replaces at run time is left to the translation, which reads the replacement.
     */
    private static void preload() {
        long t0 = System.nanoTime();
        java.util.Set<String> namespaces = new java.util.HashSet<>();
        for (Block block : Registries1122.BLOCKS.getValues()) {
            if (block.getRegistryName() != null) namespaces.add(UnitIds1122.own(block.getRegistryName().getNamespace()));
        }
        for (var item : Registries1122.ITEMS.getValues()) {
            if (item.getRegistryName() != null) namespaces.add(UnitIds1122.own(item.getRegistryName().getNamespace()));
        }
        java.util.Set<String> lower = new java.util.HashSet<>();
        for (String ns : namespaces) lower.add(UnitIds1122.namespace(ns));
        namespaces.addAll(lower);
        namespaces.remove("minecraft");
        var external = EXTERNAL_BLOCKSTATES.get();
        List<Runnable> work = new ArrayList<>();
        for (String ns : namespaces) {
            for (String path : org.kylebeep.legacyconnector.core.pack.ModAssetIndex.paths(ns)) {
                String rest = path.substring(8 + ns.length());
                if (rest.startsWith("models/")) {
                    if (path.endsWith(".json")) work.add(() -> readJson(path));
                    else if (path.endsWith(".obj") || path.endsWith(".mtl")) work.add(() -> ObjAssets1122.preload(path));
                } else if (rest.startsWith("blockstates/") && path.endsWith(".json")) {
                    var id = net.minecraft.resources.ResourceLocation.tryBuild(ns, rest);
                    if (id != null && !external.containsKey(id)) work.add(() -> readJson(path));
                } else if ((rest.startsWith("textures/blocks/") || rest.startsWith("textures/block/")) && path.endsWith(".png")) {
                    String ref = rest.substring("textures/".length(), rest.length() - ".png".length());
                    if (Ids.normalizePath(ref).equals(ref)) work.add(() -> hasTransparentTexels(ns + ":" + ref));
                }
            }
        }
        if (work.isEmpty()) return;
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        var pool = new java.util.concurrent.ForkJoinPool(Math.max(2, Runtime.getRuntime().availableProcessors()));
        try {
            pool.submit(() -> work.parallelStream().forEach(task -> {
                Thread thread = Thread.currentThread();
                ClassLoader previous = thread.getContextClassLoader();
                thread.setContextClassLoader(loader);
                try {
                    task.run();
                } catch (RuntimeException | LinkageError ignored) {
                    // the serial translation reads it again and reports what fails
                } finally {
                    thread.setContextClassLoader(previous);
                }
            })).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (java.util.concurrent.ExecutionException e) {
            LOG.debug("1.12.2 asset preload stopped early: {}", e.toString());
        } finally {
            pool.shutdown();
        }
        LOG.info("[LegacyConnector/Perf] 1.12.2 assets: preloaded {} file(s) of {} namespace(s) in {} ms", work.size(), namespaces.size(),
                (System.nanoTime() - t0) / 1_000_000);
    }

    private static void translateAllLocked(Map<String, Supplier<byte[]>> out, boolean clientPack) {
        long t0 = System.nanoTime();
        if (clientPack) org.kylebeep.legacyconnector.core.pack.GameResourcesFolderPack.setTranslatedBlockstates(java.util.Map.of());
        LOADER_VARIANTS.clear();
        LOADER_SUBS.clear();
        LOADER_KEYS.clear();
        DYNAMIC_BUCKETS.clear();
        FALLBACK_STATES.clear();
        MOD_MODEL_COPIES.clear();
        GENERATED_MODELS.clear();
        RESOURCE_EXISTS.clear();
        JSON_FILES.clear();
        JSON_EXTERNAL_FILES.clear();
        STATE_MODELS_BUILDING.clear();
        LIKE_META_BUILDING.clear();
        STATE_MODELS_WANTED.clear();
        STATE_LOOKS_BUILDING.clear();
        STATE_WORK_USED.set(0);
        org.kylebeep.legacyconnector.core.pack.BlockAssetClaims.clear();
        EXTERNAL_BLOCKSTATES.set(org.kylebeep.legacyconnector.core.pack.GameResourcesFolderPack.legacyBlockstates(net.neoforged.fml.loading.FMLPaths.GAMEDIR.get()));
        preload();
        clientProxies();
        vanillaModelAliases(out);
        addedDomains = clientPack ? addedDomains() : java.util.Set.of();
        itemModels(out);
        foreignParentTextures(out);
        displayKeys18(out);
        orphanObjVariants(out);
        long itemsMs = (System.nanoTime() - t0) / 1_000_000;
        Stats stats = new Stats();
        java.util.Map<net.minecraft.resources.ResourceLocation, org.kylebeep.legacyconnector.core.pack.GameResourcesFolderPack.ConvertedBlockstate> translatedExternal = new java.util.HashMap<>();
        java.util.Set<net.minecraft.resources.ResourceLocation> chosen = new java.util.HashSet<>();
        for (Block block : Registries1122.BLOCKS.getValues()) {
            if (block instanceof org.kylebeep.legacyconnector.v1_12_2.bridge.HybridBlock1122 && block.mcc$modern != null) {
                hybrid(block, out, stats);
                continue;
            }
            if (!(block.mcc$modern instanceof Legacy1122Block modern)) continue;
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(modern.block());
            boolean translated = false;
            var sourceId = legacyFileId(block, id);
            var externalId = net.minecraft.resources.ResourceLocation.tryBuild(sourceId.getNamespace(), "blockstates/" + sourceId.getPath() + ".json");
            var selected = externalId == null ? null : EXTERNAL_BLOCKSTATES.get().get(externalId);
            USED_EXTERNAL_BLOCKSTATES.get().clear();
            boolean collision = out.containsKey("assets/" + id.getNamespace() + "/blockstates/" + id.getPath() + ".json");
            String classpathState = "assets/" + sourceId.getNamespace() + "/blockstates/" + sourceId.getPath() + ".json";
            boolean jarState = org.kylebeep.legacyconnector.core.pack.ModAssetIndex.exists(classpathState, Thread.currentThread().getContextClassLoader());
            try {
                // Bound fluids are drawn by the native fluid renderer, not their legacy block model.
                // Translate only the simple folder declaration naming that exact fluid; retain its
                // still texture as the block-model particle and leave custom or unbound fluids alone.
                boolean fluidState = false;
                if (clientPack && !collision && !jarState && selected != null && sourceId.equals(id)
                        && !"minecraft".equals(id.getNamespace())
                        && modern instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122FluidBlock fluidBlock
                        && fluidBlock.mcc$fluid() != null) {
                    var original = readOriginal(sourceId);
                    if (USED_EXTERNAL_BLOCKSTATES.get().contains(selected)) {
                        fluidState = FluidFolderBlockstate1122.write(original, fluidBlock.mcc$fluid(), id, out);
                    }
                }
                if (fluidState) {
                    translated = true;
                    stats.translated++;
                } else {
                    translated = translate(block, id, out, stats);
                }
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Could not translate the blockstate of {}: {}", id, e.toString());
                stats.fellBack++;
                stats.fallbacks.add(id + " (" + e + ")");
                org.kylebeep.legacyconnector.core.degraded.Degraded.note(org.kylebeep.legacyconnector.core.degraded.Degraded.Category.ASSET_FALLBACK, id.getNamespace(), id.getPath() + " blockstate",
                        "blockstate could not be translated, every metadata draws a plain cube: " + e);
                try {
                    fallbackBlockstate(id, null, out);
                } catch (RuntimeException ignored) {
                    // nothing more to do for this block
                }
            }
            // whatever came of the translation (also a fallback, or another file a state mapper named): the pack's own file is nothing today's game can read
            if (clientPack && externalId != null && sourceId.equals(id) && !"minecraft".equals(id.getNamespace())
                    && org.kylebeep.legacyconnector.core.pack.ChosenBlockstates.decides(externalId)) chosen.add(externalId);
            if (translated && !collision && !jarState && selected != null && USED_EXTERNAL_BLOCKSTATES.get().contains(selected) && !"minecraft".equals(id.getNamespace()) && sourceId.equals(id)) {
                var contents = out.get("assets/" + id.getNamespace() + "/blockstates/" + id.getPath() + ".json");
                if (contents != null) {
                    translatedExternal.put(externalId, new org.kylebeep.legacyconnector.core.pack.GameResourcesFolderPack.ConvertedBlockstate(selected, contents));
                }
            }
        }
        itemFallbackModels(out);
        if (clientPack) VanillaLooks1122.write(out);
        LOG.info("[LegacyConnector/Perf] 1.12.2 assets: item models {} ms, blockstates {} ms", itemsMs, (System.nanoTime() - t0) / 1_000_000 - itemsMs);
        grantStateModels();
        stateModels = Map.copyOf(STATE_MODELS_BUILDING);
        likeMeta = java.util.Set.copyOf(LIKE_META_BUILDING);
        stateLooks = java.util.Collections.unmodifiableMap(new java.util.IdentityHashMap<>(STATE_LOOKS_BUILDING));
        if (!stateModels.isEmpty()) LOG.info("1.12.2 state models: {} block state(s) beyond their metadata got a model of their own", stateModels.size());
        if (clientPack) TwinOreAssets1122.contribute(out);
        LOG.info("1.12.2 render types: {} cutout, {} translucent, {} solid", stats.cutout, stats.translucent, stats.solid);
        LOG.info("1.12.2 blockstates: {} translated, {} fell back to a plain model{}", stats.translated, stats.fellBack,
                stats.fallbacks.isEmpty() ? "" : " (" + String.join("; ", stats.fallbacks.subList(0, Math.min(60, stats.fallbacks.size())))
                        + (stats.fallbacks.size() > 60 ? "; ... " + (stats.fallbacks.size() - 60) + " more" : "") + ")");
        // Publish only after all translation succeeded. The folder serves these states at its own priority;
        // keep their generated models, but avoid a duplicate blockstate at this pack's priority.
        if (clientPack) {
            org.kylebeep.legacyconnector.core.pack.ChosenBlockstates.publish(org.kylebeep.legacyconnector.core.pack.ChosenBlockstates.withHidden(chosen, out));
            org.kylebeep.legacyconnector.core.pack.GameResourcesFolderPack.setTranslatedBlockstates(translatedExternal);
            for (var id : translatedExternal.keySet()) out.remove("assets/" + id.getNamespace() + "/" + id.getPath());
        }
        // every mod's parsed files, many times their size on disk: a later question reads its file again
        JSON_FILES.clear();
    }

    /**
     * A 1.12.2 add-on's block that is another version's block (a hybrid: Incorporeal's red string liar is a 1.7.10 Botania red string): its own
     * blockstate file, read with the states of its parent's 1.12.2 release (HybridStates1122), becomes the blockstate of its modern block, whose
     * {@code meta} is the parent's metadata. The hosting version's assets then leave the block alone (BlockAssetClaims); its item model there
     * names {@code block/<name>_m<meta>}, which become the translated models. A hybrid without a blockstate file of its own (Botania Tweaks'
     * replacements keep Botania's names and files) keeps its parent's look.
     */
    private static void hybrid(Block block, Map<String, Supplier<byte[]>> out, Stats stats) {
        if (!(block.mcc$modern instanceof net.minecraft.world.level.block.Block modern)) return;
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(modern);
        if (id == null || readOriginal(id) == null) return;
        boolean translated;
        try {
            translated = translate(block, id, out, stats) || out.containsKey("assets/" + id.getNamespace() + "/blockstates/" + id.getPath() + ".json");
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("Could not translate the blockstate of {} (a block of another version): {}", id, e.toString());
            return;
        }
        if (!translated) return;
        org.kylebeep.legacyconnector.core.pack.BlockAssetClaims.claim(id);
        JsonObject state;
        try {
            state = JsonParser.parseString(new String(out.get("assets/" + id.getNamespace() + "/blockstates/" + id.getPath() + ".json").get(), StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (RuntimeException e) {
            return;
        }
        for (int meta = 0; meta < 16; meta++) {
            String model = null;
            if (state.has("variants") && state.getAsJsonObject("variants").has("meta=" + meta)) model = modelOf(state.getAsJsonObject("variants").get("meta=" + meta));
            if (model == null) continue;
            JsonObject alias = new JsonObject();
            alias.addProperty("parent", model);
            byte[] bytes = alias.toString().getBytes(StandardCharsets.UTF_8);
            out.put("assets/" + id.getNamespace() + "/models/block/" + id.getPath() + "_m" + meta + ".json", () -> bytes);
            Chain chain = new Chain();
            chainOf(model, out, chain, 0);
            for (String texture : chain.textures) renamedTexture(texture, out);
        }
    }

    /**
     * Textures a 1.12.2 add-on's own models name in the namespace of a hosted mod of ANOTHER version (ExtraBotany's lenses draw
     * {@code botania:items/lens} over hosted 1.7.10 Botania): each missing one goes through {@link #renamedTexture}. Runs only when mods of
     * another version are loaded, and reads only the 1.12.2 mods' own model files.
     */
    /**
     * 1.8 models name their camera transforms {@code thirdperson} and {@code firstperson} (one hand); 1.9 split them into
     * {@code ..._righthand}/{@code ..._lefthand} and the game now reads only those, so a 1.8 block's item drew with no transform
     * (an upright, oversized or mis-turned block in the inventory, hand and on the ground).
     * The same pass keeps the faces' texture coordinates on their own texture ({@link ModelUv1122}).
     */
    private static void displayKeys18(Map<String, Supplier<byte[]>> out) {
        for (org.kylebeep.legacyconnector.core.LegacyModRecord r : org.kylebeep.legacyconnector.core.LegacyMods.all()) {
            if (r.legacyId == null || !"1.12.2".equals(org.kylebeep.legacyconnector.core.LegacyMods.family(r.version))) continue;
            boolean source189 = r.metadata != null && r.metadata.has("sourceVersion") && "1.8.9".equals(r.metadata.get("sourceVersion").getAsString());
            String ns = UnitIds1122.namespace(r.legacyId.toLowerCase(java.util.Locale.ROOT));
            Set<String> files = new java.util.LinkedHashSet<>(org.kylebeep.legacyconnector.core.pack.ModAssetIndex.paths(ns));
            files.addAll(MOD_MODEL_COPIES);
            for (String file : files) {
                if (!file.endsWith(".json") || !file.startsWith("assets/" + ns + "/models/")) continue;
                boolean copy = MOD_MODEL_COPIES.contains(file);
                if (out.containsKey(file) && !copy) continue;
                JsonObject json;
                try {
                    json = copy ? JsonParser.parseString(new String(out.get(file).get(), StandardCharsets.UTF_8)).getAsJsonObject() : readJson(file);
                } catch (RuntimeException e) {
                    continue; // the game reports a file it cannot read
                }
                if (json == null || !(convertDisplay18(json, source189, parent -> readJson(modelFile(
                        parent.endsWith(SHADOW) ? parent.substring(0, parent.length() - SHADOW.length()) : parent, ns))) | ModelUv1122.contain(json))) continue;
                byte[] bytes = GSON.toJson(json).getBytes(StandardCharsets.UTF_8);
                out.put(file, () -> bytes);
            }
        }
    }

    /**
     * A model file of a mod's jar as the mod's own code reads it (a custom model loader that parses its json): the camera transforms of a 1.8 mod in the
     * form the generated pack gives the game ({@link #convertDisplay18}). Read as they are, such a model was drawn with 1.8's numbers: far too large in the hand.
     * Every other file is returned as it is. {@code path} is below {@code assets/<ns>/}.
     */
    public static byte[] ownModelRead(String ns, String path, byte[] bytes) {
        if (!path.startsWith("models/") || !path.endsWith(".json") || !source189(ns)) return bytes;
        return display18(bytes, parent -> readJson(modelFile(parent, ns)));
    }

    /** Whether the namespace belongs to a mod made for 1.8.x. */
    public static boolean source189(String ns) {
        ns = UnitIds1122.own(ns);
        for (org.kylebeep.legacyconnector.core.LegacyModRecord r : org.kylebeep.legacyconnector.core.LegacyMods.all()) {
            if (r.legacyId != null && r.metadata != null && r.metadata.has("sourceVersion") && "1.8.9".equals(r.metadata.get("sourceVersion").getAsString())
                    && ns.equals(UnitIds1122.namespace(r.legacyId.toLowerCase(java.util.Locale.ROOT)))) return true;
        }
        return false;
    }

    /**
     * A model a mod hands to the game's reader as text of its own, not through a resource ({@link #ownModelRead} converts those): 1.8's hand keys count when
     * the mod was {@code writtenFor} 1.8, and are left where they are for 1.9 to 1.12.2, whose reader did not know them.
     *
     * <p>Limit: a text whose display names no hand (only gui, head, ground or fixed) keeps its numbers. It looks the same as a file of today's game or
     * one {@link #ownModelRead} rewrote, and those must not be rewritten.</p>
     */
    public static void ownText(JsonObject json, java.util.function.Supplier<String> writtenFor) {
        if (!json.has("display") || !json.get("display").isJsonObject()) return;
        JsonObject display = json.getAsJsonObject("display");
        boolean old = false;
        for (String k : new String[] {"thirdperson", "firstperson"}) old |= display.has(k) && !display.has(k + "_righthand");
        if (old && writtenFor.get().startsWith("1.8")) convertDisplay18(json, true, parent -> readJson(modelFile(parent, "minecraft")));
    }

    /** Whether the parent is one of the game's own block models: none of 1.8.9's 1080 had a transform, today's hold a block in the hands. */
    private static boolean gamesBlock(JsonObject json) {
        if (!json.has("parent") || !json.get("parent").isJsonPrimitive()) return false;
        String parent = json.get("parent").getAsString();
        String path = parent.startsWith("minecraft:") ? parent.substring(10) : parent;
        return path.startsWith("block/") && !in189Jar("assets/minecraft/models/" + path + ".json");
    }

    private static final Map<String, Boolean> IN_189_JAR = new java.util.concurrent.ConcurrentHashMap<>();

    /** Whether a 1.8 mod's own jar has the file. The game's files are listed beside the mods', so that a file is found says nothing about whose it is. */
    private static boolean in189Jar(String path) {
        return IN_189_JAR.computeIfAbsent(path, p -> {
            for (var r : org.kylebeep.legacyconnector.core.LegacyMods.all()) {
                if (r.container == null || r.metadata == null || !r.metadata.has("sourceVersion") || !"1.8.9".equals(r.metadata.get("sourceVersion").getAsString())) continue;
                var file = r.container.getModInfo().getOwningFile().getFile().findResource(p.split("/"));
                if (file != null && java.nio.file.Files.isRegularFile(file)) return true;
            }
            return false;
        });
    }

    /** A 1.8 model file with its camera transforms in 1.9+ form; the same bytes when there are none or the file cannot be read. */
    static byte[] display18(byte[] bytes, java.util.function.Function<String, JsonObject> parents) {
        try {
            JsonElement json = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
            if (!json.isJsonObject() || !convertDisplay18(json.getAsJsonObject(), true, parents)) return bytes;
            return GSON.toJson(json).getBytes(StandardCharsets.UTF_8);
        } catch (RuntimeException e) {
            return bytes; // the reader reports a file it cannot read
        }
    }

    /** The file of a model a parent entry names ({@code mod:block/x}, {@code block/x} = minecraft). */
    private static String modelFile(String parent, String fallbackNs) {
        int colon = parent.indexOf(':');
        String ns = colon < 0 ? "minecraft" : parent.substring(0, colon);
        return "assets/" + ns + "/models/" + parent.substring(colon + 1) + ".json";
    }

    /*
     * 1.8 camera transforms in the 1.9+ form. Derived from 1.8.9's client code (ItemCameraTransforms.applyTransform, RenderItem, ItemRenderer,
     * LayerHeldItem) against 1.21.1's (ItemTransform.apply, ItemRenderer, ItemInHandRenderer, ItemInHandLayer, GuiGraphics.renderItem):
     *
     * - A transform: 1.8 is translate, rotate y, x, z, scale (translation x 1/16 clamped to 1.5 blocks); 1.9+ is translate, rotate x, y, z, scale.
     * - 1.8 drew every model at scale 0.5 before its -0.5 centring (RenderItem.renderItem); 1.9+ dropped that half.
     * - GUI, 3D model: 1.8 under scale(1,1,-1) 0.5 40 rotate x 210, y -135; 1.21 under scale(16,-16,16). Equal when the new transform is
     *   P * old with P = Rx(30) Ry(225), translation 1.25 P t, scale 0.625 s (identity gives block/block.json's gui exactly).
     *   GUI, flat (builtin/generated) model: 1.8 scale 64 rotate x 180: the same rotation and scale, translation 2 t.
     * - Third person: 1.8 arm, translate (-1, 7, 1)/16, scale 2 for a 3D model; 1.21 arm, Rx(-90) Ry(180), translate (1, 2, -10)/16. New rotation
     *   Q^-1 R (Q^-1 = Ry(180) Rx(90)), scale s, translation Q^-1 ((-1, 7, 1) + 2 t) - (1, 2, -10).
     * - First person: 1.8 translate (0.56, -0.52, -0.72), rotate y 45, scale 0.4, scale 2 for a 3D model; 1.21 the same translation. New rotation
 *   Ry(45) R, scale 0.4 s, translation 0.8 Ry(45) t.
 *
 * - Dropped item (the lift by the ground scale included): 3D model 0.5 t + (0, 3 sy, 0), scale 0.25 s; flat t + (0, 2 sy, 0), scale 0.5 s.
 * - Item frame: 3D model t, scale 0.5 s; flat Ry(180) R, 2 Ry(180) t, scale s. Head: 2 t, scale s.
 * - builtin/entity: RenderItem turned the item Ry(180) after the transform.
 * - The factor 2 of the hands: ItemRenderer.renderItem scales gui3d models, RenderItem.preTransform the flat ones, so both have it.
 *
 * Checked against Mojang's own 1.8 -> 1.9 conversion of its models (see Display18Test): stone's third person, block/block.json's other contexts
 * and item/generated's (apple) and item/handheld's (iron sword) all come out exactly (rotations to 1 degree), except the flat items'
 * third-person facing (1.8's turn gives Ry(180) from item/generated's [0,0,0]; the thin slab looks the same, the sprite mirrored; 1.8's facing
 * is kept).
 */
    private static final double[][] GUI_BASE = mul(rot('x', 30), rot('y', 225));
    private static final double[][] THIRD_INV = mul(rot('y', 180), rot('x', 90));
    private static final double[][] FIRST_BASE = rot('y', 45);

    /**
     * A 1.8 model's camera transforms in 1.9+ form, see above. A jar of another source version (1.9-1.12) is left alone: its game did not know
     * {@code thirdperson}/{@code firstperson} and drew the item by the parent model's transforms, so numbers left over from 1.8 (a first-person
     * scale of 1.7) must not come into effect. {@code parents} gives the JSON of a parent model or null;
     * it decides whether the model is flat (its chain ends in builtin/generated). The left hand is the right one: the game mirrors it.
     * Returns whether the model changed.
     */
    static boolean convertDisplay18(JsonObject json, boolean source189, java.util.function.Function<String, JsonObject> parents) {
        JsonObject display = json.has("display") && json.get("display").isJsonObject() ? json.getAsJsonObject("display") : null;
        if (!source189) return false;
        Kind18 kind = flat18(json, parents) ? Kind18.FLAT : builtin18(json, parents) ? Kind18.ENTITY : Kind18.BLOCK;
        // 1.8 took a transform no model of the chain has as the identity, which the newer game draws at another size and turn: the first model of the
        // chain (1.8 allowed elements or a parent, not both) gets those written out, the models under it inherit them
        boolean root = json.has("elements") || !json.has("parent") || json.get("parent").isJsonPrimitive() && json.get("parent").getAsString().replace("minecraft:", "").startsWith("builtin/")
                || gamesBlock(json);
        boolean changed = false;
        for (String k : new String[] {"thirdperson", "firstperson", "gui", "ground", "fixed", "head"}) {
            boolean hand = k.endsWith("person");
            boolean own = display != null && display.has(k) && display.get(k).isJsonObject();
            if (hand && display != null && display.has(k + "_righthand") || !own && !root) continue;
            if (display == null) json.add("display", display = new JsonObject());
            JsonObject converted = context18(k, own ? display.getAsJsonObject(k) : new JsonObject(), kind);
            if (hand) {
                display.add(k + "_righthand", converted);
                if (!display.has(k + "_lefthand")) display.add(k + "_lefthand", converted.deepCopy());
            } else {
                display.add(k, converted);
            }
            changed = true;
        }
        return changed;
    }

    /** What 1.8 drew a model as: a 3D model, a flat item (builtin/generated) or a tile entity item renderer (builtin/entity). */
    enum Kind18 { BLOCK, FLAT, ENTITY }

    /** One 1.8 transform (empty = the identity) of a display context in the 1.9+ form, see the derivation above. */
    static JsonObject context18(String context, JsonObject t, Kind18 kind) {
        boolean flat = kind == Kind18.FLAT;
        double[][] none = rot('x', 0);
        // 1.8 turned a builtin/entity item half round after its transform (RenderItem.renderItem), 1.9+ does not
        double[][] post = kind == Kind18.ENTITY ? rot('y', 180) : none;
        double sy = vec3(t, "scale", 1, 4)[1];
        return switch (context) {
            case "thirdperson" -> transform18(t, THIRD_INV, 2, new double[] {-1, 7, 1}, new double[] {1, 2, -10}, 1, post);
            case "firstperson" -> transform18(t, FIRST_BASE, 0.8, null, null, 0.4, post);
            case "gui" -> flat ? transform18(t, none, 2, null, null, 1, post) : transform18(t, GUI_BASE, 1.25, null, null, 0.625, post);
            case "ground" -> flat ? transform18(t, none, 1, null, new double[] {0, -2 * sy, 0}, 0.5, post)
                    : transform18(t, none, 0.5, null, new double[] {0, -3 * sy, 0}, 0.25, post);
            case "fixed" -> flat ? transform18(t, rot('y', 180), 2, null, null, 1, post) : transform18(t, none, 1, null, null, 0.5, post);
            default -> transform18(t, none, 2, null, null, 1, post);
        };
    }

    /** Whether the model's parent chain ends in builtin/entity (drawn by a tile entity item renderer). */
    static boolean builtin18(JsonObject json, java.util.function.Function<String, JsonObject> parents) {
        JsonObject m = json;
        for (int depth = 0; depth < 16 && m != null; depth++) {
            if (!m.has("parent") || !m.get("parent").isJsonPrimitive()) return false;
            String parent = m.get("parent").getAsString();
            if (parent.equals("builtin/entity") || parent.equals("minecraft:builtin/entity")) return true;
            m = parents == null ? null : parents.apply(parent);
        }
        return false;
    }

    /** Whether 1.8 baked the model as a flat item (ItemModelGenerator: not gui3d): its parent chain ends in builtin/generated. */
    static boolean flat18(JsonObject json, java.util.function.Function<String, JsonObject> parents) {
        JsonObject m = json;
        for (int depth = 0; depth < 16 && m != null; depth++) {
            if (!m.has("parent") || !m.get("parent").isJsonPrimitive()) return false;
            String parent = m.get("parent").getAsString();
            String path = parent.startsWith("minecraft:") ? parent.substring(10) : parent;
            if (path.equals("builtin/generated") || path.equals("item/generated") || path.equals("item/handheld")) return true;
            if (path.startsWith("builtin/")) return false;
            m = parents == null ? null : parents.apply(parent);
        }
        return false;
    }

    private static double[] vec3(JsonObject o, String key, double def, double limit) {
        double[] v = {def, def, def};
        if (o.has(key) && o.get(key).isJsonArray() && o.getAsJsonArray(key).size() == 3) {
            for (int i = 0; i < 3; i++) v[i] = Math.max(-limit, Math.min(limit, o.getAsJsonArray(key).get(i).getAsDouble()));
        }
        return v;
    }

    private static double[][] mul(double[][] a, double[][] b) {
        double[][] r = new double[3][3];
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) for (int k = 0; k < 3; k++) r[i][j] += a[i][k] * b[k][j];
        return r;
    }

    private static double[] apply(double[][] m, double[] v) {
        return new double[] {m[0][0] * v[0] + m[0][1] * v[1] + m[0][2] * v[2], m[1][0] * v[0] + m[1][1] * v[1] + m[1][2] * v[2],
                m[2][0] * v[0] + m[2][1] * v[1] + m[2][2] * v[2]};
    }

    private static double[][] rot(char axis, double degrees) {
        double c = Math.cos(Math.toRadians(degrees)), s = Math.sin(Math.toRadians(degrees));
        return switch (axis) {
            case 'x' -> new double[][] {{1, 0, 0}, {0, c, -s}, {0, s, c}};
            case 'y' -> new double[][] {{c, 0, s}, {0, 1, 0}, {-s, 0, c}};
            default -> new double[][] {{c, -s, 0}, {s, c, 0}, {0, 0, 1}};
        };
    }

    /** 1.8's gui transform of a 3D model as the 1.9+ one (see above): rotation P R, translation 1.25 P t, scale 0.625 s. */
    static JsonObject guiTransform18(JsonObject gui) {
        return transform18(gui, GUI_BASE, 1.25, null, null, 0.625);
    }

    /**
     * A 1.8 transform (translate, rotate y, x, z, scale; translation in model pixels) as the 1.9+ one (rotate x, y, z): rotation {@code pre} R,
     * translation {@code pre} ({@code before} + {@code tf} t) - {@code after} (pixels; null = 0), scale {@code sf} s.
     */
    static JsonObject transform18(JsonObject src, double[][] pre, double tf, double[] before, double[] after, double sf) {
        return transform18(src, pre, tf, before, after, sf, rot('x', 0));
    }

    /** As above with a turn after the transform: rotation {@code pre} R {@code post}. */
    static JsonObject transform18(JsonObject src, double[][] pre, double tf, double[] before, double[] after, double sf, double[][] post) {
        double[] r = vec3(src, "rotation", 0, 1e9), t = vec3(src, "translation", 0, 24), s = vec3(src, "scale", 1, 4);
        double[][] m = mul(mul(pre, mul(mul(rot('y', r[1]), rot('x', r[0])), rot('z', r[2]))), post);
        double[] v = new double[3];
        for (int i = 0; i < 3; i++) v[i] = (before == null ? 0 : before[i]) + tf * t[i];
        double[] nt = apply(pre, v);
        if (after != null) for (int i = 0; i < 3; i++) nt[i] -= after[i];
        // m = Rx(a) Ry(b) Rz(c)
        double b = Math.asin(Math.max(-1, Math.min(1, m[0][2]))), a, c;
        if (Math.abs(m[0][2]) < 0.999999) {
            a = Math.atan2(-m[1][2], m[2][2]);
            c = Math.atan2(-m[0][1], m[0][0]);
        } else {
            a = Math.atan2(m[2][1], m[1][1]);
            c = 0;
        }
        JsonObject out = new JsonObject();
        out.add("rotation", array(Math.toDegrees(a), Math.toDegrees(b), Math.toDegrees(c)));
        out.add("translation", array(clamp(nt[0], 80), clamp(nt[1], 80), clamp(nt[2], 80)));
        out.add("scale", array(clamp(sf * s[0], 4), clamp(sf * s[1], 4), clamp(sf * s[2], 4)));
        return out;
    }

    private static double clamp(double v, double limit) {
        return Math.max(-limit, Math.min(limit, v));
    }

    private static com.google.gson.JsonArray array(double x, double y, double z) {
        var arr = new com.google.gson.JsonArray();
        arr.add(Math.round(x * 1000.0) / 1000.0 + 0.0);
        arr.add(Math.round(y * 1000.0) / 1000.0 + 0.0);
        arr.add(Math.round(z * 1000.0) / 1000.0 + 0.0);
        return arr;
    }

    private static void foreignParentTextures(Map<String, Supplier<byte[]>> out) {
        java.util.Set<String> own = new java.util.HashSet<>(), foreign = new java.util.HashSet<>();
        for (org.kylebeep.legacyconnector.core.LegacyModRecord r : org.kylebeep.legacyconnector.core.LegacyMods.all()) {
            if (r.legacyId == null) continue;
            boolean of1122 = "1.12.2".equals(org.kylebeep.legacyconnector.core.LegacyMods.family(r.version));
            String ns = Ids.namespace(r.legacyId.toLowerCase(java.util.Locale.ROOT));
            (of1122 ? own : foreign).add(of1122 ? UnitIds1122.own(ns) : ns);
        }
        foreign.removeAll(own);
        if (foreign.isEmpty()) return;
        for (String ns : own) {
            for (String file : org.kylebeep.legacyconnector.core.pack.ModAssetIndex.paths(ns)) {
                if (!file.endsWith(".json") || !file.startsWith("assets/" + ns + "/models/")) continue;
                JsonObject json = readJson(file);
                if (json == null || !json.has("textures") || !json.get("textures").isJsonObject()) continue;
                for (var t : json.getAsJsonObject("textures").entrySet()) {
                    if (!t.getValue().isJsonPrimitive()) continue;
                    String ref = t.getValue().getAsString();
                    int colon = ref.indexOf(':');
                    if (colon > 0 && foreign.contains(ref.substring(0, colon))) renamedTexture(ref, out);
                }
            }
        }
    }

    /**
     * {@code ns:path} -> the part of the older release's image the newer texture is ({@code x0,y0,x1,y1} as fractions of its width and height): a
     * texture the newer release cut out of an older model sheet (1.12.2 Botania's 32x32 tiny potato is the box area of 1.7.10's 128x64 one).
     */
    private static final Map<String, String> TEXTURE_CROPS = new java.util.concurrent.ConcurrentHashMap<>();

    /** The image cut to {@code x0,y0,x1,y1} (fractions), as PNG; the image unchanged when it cannot be read or the crop is malformed. */
    static byte[] cropped(byte[] png, String crop) {
        try {
            String[] f = crop.split(",");
            java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(png));
            if (img == null || f.length != 4) return png;
            int x0 = (int) Math.round(Double.parseDouble(f[0].trim()) * img.getWidth()), y0 = (int) Math.round(Double.parseDouble(f[1].trim()) * img.getHeight());
            int x1 = (int) Math.round(Double.parseDouble(f[2].trim()) * img.getWidth()), y1 = (int) Math.round(Double.parseDouble(f[3].trim()) * img.getHeight());
            if (x0 < 0 || y0 < 0 || x1 > img.getWidth() || y1 > img.getHeight() || x1 <= x0 || y1 <= y0) return png;
            var bytes = new java.io.ByteArrayOutputStream();
            javax.imageio.ImageIO.write(img.getSubimage(x0, y0, x1 - x0, y1 - y0), "png", bytes);
            return bytes.toByteArray();
        } catch (IOException | RuntimeException e) {
            return png;
        }
    }

    /** {@code ns:path} (1.12.2 texture name, under textures/) -> the older release's path, for renames no rule derives (cross-textures.tsv). */
    private static volatile Map<String, String> textureAliases;

    private static String textureAlias(String ref) {
        Map<String, String> map = textureAliases;
        if (map == null) {
            map = new java.util.HashMap<>();
            try (var in = Assets1122.class.getResourceAsStream("/legacyconnector/cross-textures.tsv")) {
                if (in != null) {
                    for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
                        String[] f = line.trim().split("\t");
                        if (f.length >= 3 && !f[0].startsWith("#")) map.put(f[0] + ":" + f[1], f[2]);
                        if (f.length >= 4 && !f[0].startsWith("#") && f[3].startsWith("crop=")) TEXTURE_CROPS.put(f[0] + ":" + f[1], f[3].substring(5));
                    }
                }
            } catch (IOException e) {
                LOG.warn("Could not read cross-textures.tsv: {}", e.toString());
            }
            textureAliases = map;
        }
        return map.get(ref);
    }

    /**
     * A texture a 1.12.2 add-on names in its parent mod's namespace under the name that mod's 1.12.2 release gave it
     * ({@code botania:blocks/red_string_sender}), where the hosted older release has it under its old camel-case name
     * ({@code botania:textures/blocks/redStringSender.png}), or under a name listed in cross-textures.tsv ({@code botania:items/lens} is the
     * glass 1.7.10 Botania called {@code lensInside}): the old file under the new name.
     */
    private static void renamedTexture(String ref, Map<String, Supplier<byte[]>> out) {
        int colon = ref.indexOf(':');
        if (colon < 0 || textureExists(ref)) return;
        String ns = ref.substring(0, colon), path = ref.substring(colon + 1);
        int slash = path.lastIndexOf('/');
        String name = path.substring(slash + 1);
        String dir = slash < 0 ? "" : path.substring(0, slash + 1);
        String alias = textureAlias(ref);
        String oldName;
        String oldDir = dir;
        if (alias != null) {
            int s = alias.lastIndexOf('/');
            oldName = alias.substring(s + 1);
            oldDir = s < 0 ? "" : alias.substring(0, s + 1);
        } else {
            if (name.indexOf('_') < 0) return;
            StringBuilder camel = new StringBuilder();
            boolean up = false;
            for (char ch : name.toCharArray()) {
                if (ch == '_') {
                    up = true;
                    continue;
                }
                camel.append(up ? Character.toUpperCase(ch) : ch);
                up = false;
            }
            oldName = camel.toString();
        }
        // the translated older jar holds its textures lower-cased and under textures/block/ (LegacyResourceConverter); the model may name
        // either folder
        String[] dirs = {oldDir, oldDir.replace("blocks/", "block/").replace("items/", "item/"), oldDir.replace("block/", "blocks/").replace("item/", "items/")};
        String source = null;
        for (String d : dirs) {
            for (String n : new String[] {oldName, oldName.toLowerCase(java.util.Locale.ROOT)}) {
                if (source == null && resourceExists("assets/" + ns + "/textures/" + d + n + ".png")) source = "assets/" + ns + "/textures/" + d + n;
            }
        }
        if (source == null) {
            if (alias != null) LOG.info("cross-textures.tsv: {} names {}{} of {}, which the hosted release does not have", ref, oldDir, oldName, ns);
            return;
        }
        String crop = TEXTURE_CROPS.get(ref);
        for (String d : new String[] {dir, dirs[1]}) {
            for (String suffix : new String[] {".png", ".png.mcmeta"}) {
                String from = source + suffix;
                if (suffix.endsWith(".mcmeta") && (crop != null || !resourceExists(from))) continue;
                out.putIfAbsent("assets/" + ns + "/textures/" + d + name + suffix, () -> {
                    try (var in = org.kylebeep.legacyconnector.core.pack.ModAssetIndex.open(from, Thread.currentThread().getContextClassLoader())) {
                        byte[] bytes = in == null ? new byte[0] : in.readAllBytes();
                        return crop == null || bytes.length == 0 ? bytes : cropped(bytes, crop);
                    } catch (IOException e) {
                        return new byte[0];
                    }
                });
            }
        }
    }

    /**
     * Writes a model file for every old name of a vanilla model (a table shared with the loader, vanilla-model-names.tsv), so that a name made in code
     * ({@code ModelLoader}, a state mapper, a mod's own model class) finds one too. The loader writes the ones a jar's files name.
     */
    private static void vanillaModelAliases(Map<String, Supplier<byte[]>> out) {
        for (var e : VANILLA_MODEL_NAMES.entrySet()) out.putIfAbsent("assets/minecraft/models/" + e.getKey() + ".json", () -> vanillaModelJson(e.getValue()));
    }

    /** Old name to {@code PARENT[<TAB>SLOT=TEXTURE,...]}; a name of 1.13 and later that meant something else before is left to the table below. */
    static final Map<String, String> VANILLA_MODEL_NAMES = vanillaModelNames();

    /** The names of {@link #VANILLA_MODEL_NAMES} that 1.13 gave another meaning: 1.12.2's own. */
    private static final class OldMeanings {
        static final Map<String, String> ALL = new java.util.HashMap<>();
    }

    /** The file of a vanilla model 1.21.1 has under another name, for a mod's own code that asks by 1.12.2's ({@code models/block/half_slab.json}); null for any other path. */
    public static byte[] oldVanillaModel(String path) {
        if (!path.startsWith("models/") || !path.endsWith(".json")) return null;
        String name = path.substring("models/".length(), path.length() - ".json".length());
        String row = VANILLA_MODEL_NAMES.get(name);
        if (row == null) row = OldMeanings.ALL.get(name);
        return row == null ? null : vanillaModelJson(row);
    }

    private static Map<String, String> vanillaModelNames() {
        Map<String, String> out = new java.util.HashMap<>();
        Map<String, String> before113 = new java.util.HashMap<>();
        try (var in = Assets1122.class.getResourceAsStream("/legacyconnector/resource/vanilla-model-names.tsv")) {
            if (in != null) {
                for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                    int tab = line.indexOf('\t');
                    if (tab <= 0 || line.charAt(0) == '#') continue;
                    String name = line.substring(0, tab), row = line.substring(tab + 1);
                    if (row.startsWith("shape:")) continue; // 1.8's one model per set of connections, which only the loader builds, for files that name it
                    if (name.startsWith("1.12:")) before113.put(name.substring(5), row);
                    else out.put(name, row);
                }
            }
        } catch (IOException e) {
            LOG.warn("The names of old vanilla models could not be read: {}", e.toString());
        }
        // a file for block/grass would be the older mods' grass block for the newer mods' plant: the older ones' references are renamed instead
        out.keySet().removeAll(before113.keySet());
        OldMeanings.ALL.putAll(before113);
        return out;
    }

    private static byte[] vanillaModelJson(String row) {
        String[] parts = row.split("\t");
        JsonObject model = new JsonObject();
        model.addProperty("parent", "minecraft:" + parts[0]);
        if (parts.length > 1) {
            JsonObject textures = new JsonObject();
            for (String slot : parts[1].split(",")) {
                int eq = slot.indexOf('=');
                String texture = slot.substring(eq + 1);
                textures.addProperty(slot.substring(0, eq), texture.startsWith("#") ? texture : "minecraft:" + texture);
            }
            model.add("textures", textures);
        }
        return GSON.toJson(model).getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Development only ({@code -Dlegacyconnector.assetsClientProxies=mekanism.client.ClientProxy,...}, set it in the server self test with
     * {@code -PclientProxies=...}): a dedicated server never runs a mod's client proxy, so the state mappers and model registrations it makes
     * (ModelLoader.setCustomStateMapper, registerItemRenders) are missing from the self test; this runs {@code registerBlockRenders},
     * {@code registerItemRenders} and {@code registerModels} of the named client proxy classes.
     */
    private static void clientProxies() {
        String names = Flags.ASSETS_CLIENT_PROXIES.get();
        if (names == null || names.isEmpty()) return;
        // the client posts ModelRegistryEvent (mods' @EventBusSubscriber handlers register state mappers and item models there)
        try {
            Platform1122.post(new legacyconnector.v1_12_2.net.minecraftforge.client.event.ModelRegistryEvent());
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("ModelRegistryEvent failed: {}", e.toString());
        }
        for (String name : names.split(",")) {
            try {
                Class<?> c = Class.forName(name.trim(), true, Thread.currentThread().getContextClassLoader());
                Object proxy = Declared.constructor(c).newInstance();
                for (String method : new String[] {"registerBlockRenders", "registerItemRenders", "registerModels"}) {
                    try {
                        var m = Declared.publicMethod(c, method);
                        m.invoke(proxy);
                    } catch (NoSuchMethodException ignored) {
                        // this proxy has no such registration
                    }
                }
                // a proxy that subscribes itself to ModelRegistryEvent (SpeedsterHeroes' savitar blade model): the client's bus delivers it there
                for (var m : Declared.publicMethods(c)) {
                    if (m.getParameterCount() == 1 && m.getParameterTypes()[0] == legacyconnector.v1_12_2.net.minecraftforge.client.event.ModelRegistryEvent.class) {
                        m.invoke(proxy, new legacyconnector.v1_12_2.net.minecraftforge.client.event.ModelRegistryEvent());
                    }
                }
                LOG.info("Ran the client registrations of {}", name);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                Throwable cause = e instanceof java.lang.reflect.InvocationTargetException && e.getCause() != null ? e.getCause() : e;
                LOG.warn("Could not run the client proxy {}: {}", name, cause.toString());
            }
        }
    }

    private static final String SHADOW = "__mod";
    /** The files of a translation run that are a mod's own model under another name or with another parent (their display section is still the mod's). */
    private static final Set<String> MOD_MODEL_COPIES = new java.util.HashSet<>();

    /** Item IDs whose original model is also used as another model's parent. */
    private static final Map<ResourceLocation, ResourceLocation> COLLIDING_ITEM_MODELS = new java.util.concurrent.ConcurrentHashMap<>();

    public static Map<ResourceLocation, ResourceLocation> collidingItemModels() {
        return Map.copyOf(COLLIDING_ITEM_MODELS);
    }

    private static void findCollidingItemModels() {
        COLLIDING_ITEM_MODELS.clear();
        BOUND_BY_CONTENT.clear();
        for (var item : org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.modItems()) {
            if (item.getRegistryName() == null) continue;
            for (int meta : org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.variants(item).keySet()) {
                var modern = org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.modern(item, meta);
                var mrl = legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.mcc$model(item, meta);
                if (modern == null || mrl == null || ObjAssets1122.isObj(mrl.getPath())) continue;
                ResourceLocation id = BuiltInRegistries.ITEM.getKey(modern);
                if (meshIds.contains(id.toString())) continue;
                String own = id.getNamespace() + ":item/" + id.getPath();
                String target = itemModelTarget(mrl.getNamespace(), mrl.getPath());
                if (!target.equals(own) && modelExists(id.getNamespace(), "item/" + id.getPath())
                        && modelExists(UnitIds1122.namespace(mrl.getNamespace()), "item/" + Ids.normalizePath(mrl.getPath()))) {
                    COLLIDING_ITEM_MODELS.put(id, ResourceLocation.parse(target));
                }
            }
        }
    }

    /**
     * An item registered under the name of a model file the mod ships for another subtype (Galacticraft's {@code item_basic_asteroids}: the item's name,
     * and the model file of its subtype 5) gets a generated model of that name for its first subtype, which hides the mod's file. The mod's file is
     * copied to {@code <name>__mod} and the subtypes that name it point there. Returns the "namespace:item/name" targets that were moved.
     */
    private static Set<String> shadowCollidingModels(Map<String, Supplier<byte[]>> out) {
        Set<String> moved = new java.util.HashSet<>();
        for (legacyconnector.v1_12_2.net.minecraft.item.Item item : org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.modItems()) {
            if (item.getRegistryName() == null) continue;
            for (int meta : org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.variants(item).keySet()) {
                var modern = org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.modern(item, meta);
                if (modern == null) continue;
                var mrl = legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.mcc$model(item, meta);
                if (mrl == null) continue;
                ResourceLocation id = BuiltInRegistries.ITEM.getKey(modern);
                if (COLLIDING_ITEM_MODELS.containsKey(id)) continue;
                String own = id.getNamespace() + ":item/" + id.getPath();
                String target = itemModelTarget(mrl.getNamespace(), mrl.getPath());
                if (target.equals(own) || !modelExists(id.getNamespace(), "item/" + id.getPath()) || ObjAssets1122.isObj(mrl.getPath())) continue;
                if (!moved.add(own)) continue;
                String file = "assets/" + id.getNamespace() + "/models/item/" + id.getPath() + SHADOW + ".json";
                try (var in = org.kylebeep.legacyconnector.core.pack.ModAssetIndex.open("assets/" + id.getNamespace() + "/models/item/" + id.getPath() + ".json", Thread.currentThread().getContextClassLoader())) {
                    if (in == null) continue;
                    byte[] bytes = in.readAllBytes();
                    out.put(file, () -> bytes);
                    MOD_MODEL_COPIES.add(file);
                    if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
                        org.kylebeep.legacyconnector.v1_7_10.client.SharedItemModels.note(ResourceLocation.fromNamespaceAndPath(id.getNamespace(), id.getPath() + SHADOW),
                                new String(bytes, StandardCharsets.UTF_8));
                    }
                } catch (java.io.IOException e) {
                    moved.remove(own);
                }
            }
        }
        if (!moved.isEmpty()) repointShadowedParents(moved, out);
        return moved;
    }

    /**
     * Models of the mod that have a moved file as their {@code parent} (MrCrayfish's {@code cabinet_kitchen} is the shared parent of the sixteen coloured
     * cabinets and also an item's name) get the copy as parent; left alone the generated wrapper of that name made a parent loop and they drew magenta.
     * The files are found by walking up from every model the items name.
     */
    private static void repointShadowedParents(Set<String> moved, Map<String, Supplier<byte[]>> out) {
        Set<String> seen = new java.util.HashSet<>();
        for (legacyconnector.v1_12_2.net.minecraft.item.Item item : org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.modItems()) {
            for (int meta : org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.variants(item).keySet()) {
                var mrl = legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.mcc$model(item, meta);
                if (mrl == null || ObjAssets1122.isObj(mrl.getPath())) continue;
                String model = itemModelTarget(mrl.getNamespace(), mrl.getPath());
                while (model != null && !model.startsWith("minecraft:") && seen.add(model)) model = repointParent(model, moved, out);
            }
        }
    }

    /** One step up the chain of {@link #repointShadowedParents}: rewrites {@code model} when its parent was moved, and returns the parent. */
    private static String repointParent(String model, Set<String> moved, Map<String, Supplier<byte[]>> out) {
        int colon = model.indexOf(':');
        if (colon < 0) return null;
        String ns = model.substring(0, colon), path = model.substring(colon + 1);
        String file = "assets/" + ns + "/models/" + path + ".json";
        try (var in = org.kylebeep.legacyconnector.core.pack.ModAssetIndex.open(file, Thread.currentThread().getContextClassLoader())) {
            if (in == null) return null;
            JsonObject json = com.google.gson.JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
            if (!json.has("parent")) return null;
            String parent = json.get("parent").getAsString().toLowerCase(java.util.Locale.ROOT);
            if (parent.indexOf(':') < 0) parent = "minecraft:" + parent;
            if (!moved.contains(parent)) return parent;
            json.addProperty("parent", parent + SHADOW);
            byte[] bytes = GSON.toJson(json).getBytes(StandardCharsets.UTF_8);
            out.put(file, () -> bytes);
            MOD_MODEL_COPIES.add(file);
            return parent;
        } catch (java.io.IOException | RuntimeException e) {
            return null;
        }
    }

    /** Items whose model translation threw (itemModels): their models fall back, the other items keep theirs. */
    static int itemModelFailures;

    /** Item models registered in code (ModelLoader): each subtype's modern item points at the model file the mod named. */
    private static void itemModels(Map<String, Supplier<byte[]>> out) {
        meshIds = meshItemIds();
        VARIANT_MODELS.clear();
        findCollidingItemModels();
        Set<String> shadowed = shadowCollidingModels(out);
        for (legacyconnector.v1_12_2.net.minecraft.item.Item item : org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.modItems()) { try {
            if (item.getRegistryName() == null) continue;
            // an ItemBlock draws its block's model of the same metadata unless the mod registered models for it (blockItemModels): torches, lamps and
            // repeaters of Colored Redstone have the colour as the stack's damage, which is not the block's metadata (a facing)
            boolean blockItem = item instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemBlock;
            // every subtype the item registered (metadata goes beyond 15: AbyssalCraft's crystal shards run to 26 and more)
            for (int meta : org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.variants(item).keySet()) {
                var modern = org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.modern(item, meta);
                if (modern == null) continue;
                var mrl = legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.mcc$model(item, meta);
                // an item with a mesh definition chooses its model per stack, whatever its subtype (IC2's ic2:te item names one block state per
                // machine through its mesh and registers no model per metadata): every subtype gets the mesh model
                ResourceLocation meshId = BuiltInRegistries.ITEM.getKey(modern);
                if (mrl == null && meshIds.contains(meshId.toString()) && !COLLIDING_ITEM_MODELS.containsKey(meshId)
                        && meshModel(item, legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.mcc$model(item, 0), meshId, out)) continue;
                // a subtype the mod gave no model of its own shows the base subtype's (instead of the missing-model cube)
                if (mrl == null && blockItem) continue;
                if (mrl == null && meta != 0) mrl = legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.mcc$model(item, 0);
                ResourceLocation id = BuiltInRegistries.ITEM.getKey(modern);
                boolean inspectedInventory = blockItem && mrl != null && !meshIds.contains(id.toString())
                        && "inventory".equals(mrl.getVariant()) && ITEM_SOURCE_PACKS.get() != null;
                if (inspectedInventory) {
                    JsonObject source = winningItemBlockstate(ResourceLocation.fromNamespaceAndPath(
                            UnitIds1122.namespace(mrl.getNamespace()), Ids.normalizePath(mrl.getPath())));
                    if (source != null && source.has("variants") && source.get("variants").isJsonObject()
                            && source.getAsJsonObject("variants").has("inventory")) {
                        JsonObject variantModel = blockstateItemModel(mrl, out, source, true);
                        if (variantModel != null) {
                            String path = "item/legacy_inventory/" + id.getNamespace() + "/" + id.getPath();
                            ResourceLocation generated = ResourceLocation.fromNamespaceAndPath("legacyconnector", path);
                            bindItemModel(id, generated, GSON.toJson(variantModel), out);
                            continue;
                        }
                    }
                }
                if (COLLIDING_ITEM_MODELS.containsKey(id)) {
                    // the file it names, unless the blockstate file names the variant
                    if (mrl != null && !inspectedInventory) writeNamedVariant(mrl, id, shadowed, out);
                    continue;
                }
                if (meshModel(item, mrl, id, out)) continue;
                if (mrl == null) continue;
                String target = itemModelTarget(mrl.getNamespace(), mrl.getPath());
                if (shadowed.contains(target)) target = target + SHADOW; // the mod's own model of a name another subtype's id takes over
                if (ObjAssets1122.isObj(mrl.getPath())) {
                    // an OBJ item model (models/item/<name>.obj): NeoForge's OBJ loader
                    target = ObjAssets1122.model(UnitIds1122.namespace(mrl.getNamespace()),
                            "item/" + Ids.normalizePath(mrl.getPath()), null, null, null, out);
                }
                if (!inspectedInventory && writeNamedVariant(mrl, id, shadowed, out)) continue;
                // the mod's own models/item file already has the id's name (an item whose model is an .obj file of that name has none to write over)
                if (target.equals(id.getNamespace() + ":item/" + id.getPath()) && modelExists(id.getNamespace(), "item/" + id.getPath())) continue;
                // Once the selected stack has been inspected, do not resurrect a
                // hidden or absent inventory variant from the classloader fallback.
                JsonObject model = inspectedInventory ? null : blockstateItemModel(mrl, target, out);
                if (model != null) {
                    // no models/item file: Forge took the item's model from the variant of the blockstate file of the same name
                    String json = GSON.toJson(model);
                    byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
                    out.put("assets/" + id.getNamespace() + "/models/item/" + id.getPath() + ".json", () -> bytes);
                    if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.v1_7_10.client.SharedItemModels.note(id, json);
                    continue;
                }
                // a model location with no file (a mesh definition naming a model a baked-model replacement stands behind: Botania's 3D lexicon):
                // the item's model is another one it registered, if one has a file
                if (!ObjAssets1122.isObj(mrl.getPath()) && !modelExists(UnitIds1122.namespace(mrl.getNamespace()), "item/" + Ids.normalizePath(mrl.getPath()))
                        && !inAddedPack(target, out)) {
                    for (var variant : legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.mcc$itemVariants(item)) {
                        String vNs = UnitIds1122.namespace(variant.getNamespace());
                        String vPath = Ids.normalizePath(variant.getPath());
                        if (modelExists(vNs, "item/" + vPath)) {
                            target = vNs + ":item/" + vPath;
                            break;
                        }
                    }
                }
                // still no file, and the name is the item's own: a model that is its own parent (Botania's water bowl) loops; leave the item to the default one
                if (target.equals(id.getNamespace() + ":item/" + id.getPath())) continue;
                // the model the mod named has no file anywhere (a model a baked-model replacement stands behind): ModelBakery would log
                // "Unable to load model" for the parent; the post pass (itemFallbackModels) gives the item a texture-based model instead
                if (!modelPresent(target, out)) continue;
                model = new JsonObject();
                model.addProperty("parent", target);
                String json = GSON.toJson(model);
                byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
                out.put("assets/" + id.getNamespace() + "/models/item/" + id.getPath() + ".json", () -> bytes);
                if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.v1_7_10.client.SharedItemModels.note(id, json);
            }
            // the other blockstate variants the item registered (ModelBakery.registerItemVariants), which no mesh definition of it names: a mod's
            // baked model asks for them by name
            var others = new ArrayList<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation>(
                    legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.mcc$itemVariants(item));
            others.addAll(legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.mcc$modelsBeside(item));
            for (var registered : others) {
                if (registered instanceof legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation variant
                        && variantModel(variant.toString()) == null) registeredVariantModel(variant, out);
            }
        } catch (RuntimeException | LinkageError e) {
            // one item's broken model registration costs only that item's models, not the whole 1.12.2 asset pack
            itemModelFailures++;
            LOG.warn("1.12.2 item models of {} were not translated: {}", item.getRegistryName(), e.toString());
        } }
    }

    /**
     * The item model Forge built from a blockstate file ({@code ModelResourceLocation("mod:name", "variant")} with no {@code models/item/name.json}):
     * the variant's {@code forge:item-layer} (or a plain model) with its textures. Null when the item has a model file or the variant is not drawable this way.
     */
    private static JsonObject blockstateItemModel(legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation mrl, String target,
            Map<String, Supplier<byte[]>> out) {
        return blockstateItemModel(mrl, out, null, false);
    }

    /**
     * The blockstate file names the variant and there is a model file of that name too: Forge took the variant (ModelLoader.loadItemModels). It is written
     * under a name of its own, as the variant's model is often that very file, and the item draws it; false when the item keeps its file.
     */
    static boolean writeNamedVariant(legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation mrl, ResourceLocation id,
            Set<String> shadowed, Map<String, Supplier<byte[]>> out) {
        String ns = UnitIds1122.namespace(mrl.getNamespace()), name = Ids.normalizePath(mrl.getPath());
        if (ObjAssets1122.isObj(mrl.getPath()) || !modelExists(ns, "item/" + name)) return false;
        JsonObject named = namedVariantModel(mrl, out, readOriginal(ResourceLocation.fromNamespaceAndPath(ns, name)));
        // a dynamic bucket is put in place after the baking; a binding to the stand-in would take its place again
        if (named == null || DYNAMIC_BUCKETS.contains(mrl.toString())) return false;
        if (named.has("parent") && shadowed.contains(named.get("parent").getAsString())) {
            named.addProperty("parent", named.get("parent").getAsString() + SHADOW);
        }
        String path = "item/legacy_variant/" + id.getNamespace() + "/" + id.getPath();
        bindItemModel(id, ResourceLocation.fromNamespaceAndPath("legacyconnector", path), GSON.toJson(named), out);
        return true;
    }

    /** The files of {@link #bindItemModel} by what is in them. */
    private static final Map<String, ResourceLocation> BOUND_BY_CONTENT = new java.util.HashMap<>();

    /**
     * Has an item draw a model of the layer's own pack, written as {@code file} unless the same model is there for another item: 1.12 baked one model per
     * location, however many items named it, and the game bakes one per file.
     */
    private static void bindItemModel(ResourceLocation item, ResourceLocation file, String json, Map<String, Supplier<byte[]>> out) {
        ResourceLocation known = BOUND_BY_CONTENT.putIfAbsent(json, file);
        if (known == null || !out.containsKey("assets/" + known.getNamespace() + "/models/" + known.getPath() + ".json")) {
            BOUND_BY_CONTENT.put(json, known = file);
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            out.put("assets/" + file.getNamespace() + "/models/" + file.getPath() + ".json", () -> bytes);
        }
        COLLIDING_ITEM_MODELS.put(item, known);
    }

    /** The model of the variant an item location names when the blockstate file really has it, whatever model files there are; else null. */
    static JsonObject namedVariantModel(legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation mrl, Map<String, Supplier<byte[]>> out, JsonObject source) {
        String variant = mrl.getVariant() == null || mrl.getVariant().isEmpty() ? "normal" : mrl.getVariant();
        return source != null && namesVariant(source, variant) ? blockstateItemModel(mrl, out, source, true) : null;
    }

    /** The item model of {@code variant} of the blockstate file {@code file} (for tests). */
    static JsonObject itemModelOfVariant(JsonObject file, String location, String variant) {
        return blockstateItemModel(new legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation(location, variant),
                new java.util.HashMap<>(), file, true);
    }

    /** The legacy fluid name a {@code forge:fluid} item location draws (the variant's {@code "custom": {"fluid": name}}), or null. */
    public static String fluidOfItemLocation(legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation mrl) {
        if (mrl == null || "inventory".equals(mrl.getVariant())) return null;
        JsonObject alt = variantAlt(mrl);
        return alt == null ? null : fluidName(alt);
    }

    /** The fluid of a merged {@code forge:fluid} variant, or null (for tests: the variant of {@code file}). */
    static String fluidOfVariant(JsonObject file, String variant) {
        TreeMap<String, String> props = new TreeMap<>();
        for (String part : variant.split(",")) {
            int eq = part.indexOf('=');
            if (eq > 0) props.put(part.substring(0, eq), part.substring(eq + 1));
        }
        Acc acc = merge(file, props, List.of(variant, keyOf(props)));
        return acc.alts.isEmpty() ? null : fluidName(acc.alts.get(0));
    }

    /** What a named variant of {@code file} comes to over the file's defaults (for tests). */
    static JsonObject merged(JsonObject file, String variant) {
        Acc acc = merge(file, new TreeMap<>(), List.of(variant));
        return acc.alts.isEmpty() ? null : acc.alts.get(0);
    }

    private static String fluidName(JsonObject alt) {
        if (!alt.has("model") || !alt.get("model").isJsonPrimitive() || !"forge:fluid".equalsIgnoreCase(alt.get("model").getAsString())) return null;
        JsonObject custom = alt.has("custom") && alt.get("custom").isJsonObject() ? alt.getAsJsonObject("custom") : null;
        return custom != null && custom.has("fluid") && custom.get("fluid").isJsonPrimitive() ? custom.get("fluid").getAsString().replace("\"", "") : null;
    }

    /** The merged blockstate variant an item location names (its transform), or null. */
    public static JsonObject variantAlt(legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation mrl) {
        try {
            String ns = UnitIds1122.namespace(mrl.getNamespace());
            JsonObject file = readOriginal(ResourceLocation.fromNamespaceAndPath(ns, Ids.normalizePath(mrl.getPath())));
            if (file == null) return null;
            String variant = mrl.getVariant() == null || mrl.getVariant().isEmpty() ? "normal" : mrl.getVariant();
            TreeMap<String, String> props = new TreeMap<>();
            for (String part : variant.split(",")) {
                int eq = part.indexOf('=');
                if (eq > 0) props.put(part.substring(0, eq), part.substring(eq + 1));
            }
            List<String> keys = new ArrayList<>();
            keys.add(variant);
            keys.add(keyOf(props));
            Acc acc = merge(file, props, keys);
            boolean inventoryKey = isInventory(variant);
            if (inventoryKey && file.has("variants") && file.get("variants").isJsonObject() && file.getAsJsonObject("variants").has(variant)) {
                apply(acc, file.getAsJsonObject("variants").get(variant));
            }
            return acc.alts.isEmpty() ? null : acc.alts.get(0);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * An item drawn from a variant with submodels, or with a turn about x or y (AE2's wireless access point: the block's default state): Forge baked
     * the item from the whole variant ({@code ModelLoader.WeightedRandomModel}: {@code Variant.process} adds the submodels, {@code getState} turns), so
     * the item is every part of it, turned, in the poses of the variant's own model. Null for a variant that is its model alone.
     */
    private static JsonObject turnedItemModel(Acc acc, JsonObject alt, ResourceLocation id, String variant, Map<String, Supplier<byte[]>> out) {
        boolean parts = !acc.subs.isEmpty() || alt.has(ALT_SUBS) && !alt.getAsJsonArray(ALT_SUBS).isEmpty();
        if (!parts && rotationOf(alt) == null) return null;
        Acc one = new Acc(); // an item shows the first of several alternatives
        one.alts.add(alt);
        one.subs = acc.subs;
        Res res = finish(one, id, "item_" + variant, null, out);
        if (res.fallback != null || res.model == null) return null;
        List<JsonElement> pieces = new ArrayList<>();
        pieces.add(res.model.isJsonArray() ? res.model.getAsJsonArray().get(0) : res.model);
        pieces.addAll(res.parts);
        JsonObject children = new JsonObject();
        for (JsonElement piece : pieces) children.add("part" + children.size(), rotated(piece.getAsJsonObject()));
        JsonObject model = new JsonObject();
        model.add("parent", pieces.get(0).getAsJsonObject().get("model")); // the particle texture and the poses
        model.addProperty("transform", "identity");
        model.addProperty("loader", "neoforge:composite");
        model.add("children", children);
        applyItemTransform(model, alt, out);
        return model;
    }

    /** Whether a legacy block model location is one of a vanilla {@code multipart} file, whose model has no quads without a block state. */
    public static boolean isMultipart(legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation location) {
        JsonObject file = readOriginal(ResourceLocation.fromNamespaceAndPath(UnitIds1122.namespace(location.getNamespace()), Ids.normalizePath(location.getPath())));
        return file != null && file.has("multipart");
    }

    private static JsonObject blockstateItemModel(legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation mrl,
            Map<String, Supplier<byte[]>> out, JsonObject source, boolean ignoreItemFile) {
        String ns = UnitIds1122.namespace(mrl.getNamespace());
        String path = Ids.normalizePath(mrl.getPath());
        if (!ignoreItemFile && modelExists(ns, "item/" + path)) return null;
        JsonObject file = source != null ? source : readOriginal(ResourceLocation.fromNamespaceAndPath(ns, path));
        if (file == null) return null;
        // the item's own file says whether its variants' textures count, not the last file translated before it (a block's, of the load before)
        boolean before = FORGE_MARKER.get();
        FORGE_MARKER.set(file.has("forge_marker"));
        try {
            return blockstateItemModel(mrl, out, file, ns, path);
        } finally {
            FORGE_MARKER.set(before);
        }
    }

    private static JsonObject blockstateItemModel(legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation mrl,
            Map<String, Supplier<byte[]>> out, JsonObject file, String ns, String path) {
        String variant = mrl.getVariant() == null || mrl.getVariant().isEmpty() ? "normal" : mrl.getVariant();
        TreeMap<String, String> props = new TreeMap<>();
        for (String part : variant.split(",")) {
            int eq = part.indexOf('=');
            if (eq > 0) props.put(part.substring(0, eq), part.substring(eq + 1));
        }
        List<String> keys = new ArrayList<>();
        keys.add(variant);
        keys.add(keyOf(props));
        Acc acc = merge(file, props, keys);
        // the file's "inventory" variant is the item's own: its textures and model on top of the defaults (a block's variants skip it, see merge)
        // (the controller of a smeltery names its front texture only there)
        // a fully named inventory variant ("inventory,type=blast_furnace") is the item's own as well: Forge drew the item from it (its model, textures
        // and transform: Immersive Engineering's machine items scale a block of three cubes down to one); the property variants under it stay
        boolean inventoryKey = isInventory(variant);
        if (inventoryKey && file.has("variants") && file.get("variants").isJsonObject() && file.getAsJsonObject("variants").has(variant)) {
            apply(acc, file.getAsJsonObject("variants").get(variant));
        }
        if (acc.alts.isEmpty()) return null;
        JsonObject alt = acc.alts.get(0);
        String m = alt.has("model") && alt.get("model").isJsonPrimitive() ? alt.get("model").getAsString().toLowerCase(java.util.Locale.ROOT) : "forge:item-layer";
        if (ObjAssets1122.isObj(m)) return objItemModel(ns, m, alt, path, out);
        if (m.equals("forge:multi-layer")) {
            // an item drawn by the layers of a multi-layer variant (Betweenlands' edge moss: its "inventory" variant takes the model from the
            // file's defaults, whose layers name variants of random alternatives): the solid layer's model is the item's
            JsonObject layer = customLoader(alt, ResourceLocation.fromNamespaceAndPath(ns, path), 0);
            JsonObject resolved = layer == null ? null : blockModels(layer, ResourceLocation.fromNamespaceAndPath(ns, path), "item_" + path, out);
            if (resolved == null || !resolved.has("model")) return null;
            JsonObject item = new JsonObject();
            item.addProperty("parent", resolved.get("model").getAsString());
            applyItemTransform(item, alt, out);
            return item;
        }
        if (m.equals("forge:forgebucket") || m.equals("forge:bucket")) {
            if (m.equals("forge:forgebucket")) DYNAMIC_BUCKETS.add(mrl.toString());
            // Forge's dynamic bucket (a mod's own bucket: its "base", the stack's fluid and its "cover" on top): drawn as the empty bucket, the
            // base with the cover over it; Forge's default base is the vanilla bucket
            JsonObject t = alt.has("textures") && alt.get("textures").isJsonObject() ? alt.getAsJsonObject("textures") : new JsonObject();
            JsonObject model = new JsonObject();
            model.addProperty("parent", "minecraft:item/generated");
            JsonObject textures = new JsonObject();
            textures.addProperty("layer0", t.has("base") && t.get("base").isJsonPrimitive() ? lowerRef(t.get("base").getAsString()) : "minecraft:item/bucket");
            if (t.has("cover") && t.get("cover").isJsonPrimitive()) textures.addProperty("layer1", lowerRef(t.get("cover").getAsString()));
            model.add("textures", textures);
            applyItemTransform(model, alt, out);
            return model;
        }
        if (m.equals("forge:fluid")) {
            // Forge's ModelFluid baked its item form as one flat quad of the fluid's still texture, coloured with the fluid's colour
            // (Fluids1122.onItemColors tints it): IC2's fluid blocks as items
            JsonObject custom = alt.has("custom") && alt.get("custom").isJsonObject() ? alt.getAsJsonObject("custom") : new JsonObject();
            JsonObject model = new JsonObject();
            model.addProperty("parent", "minecraft:item/generated");
            JsonObject textures = new JsonObject();
            textures.addProperty("layer0", fluidParticle(custom));
            model.add("textures", textures);
            applyItemTransform(model, alt, out);
            return model;
        }
        // "builtin/entity": Forge looked for a block model of that name, found none and drew the item's own file, or nothing
        if (m.equals("builtin/entity") || m.equals("minecraft:builtin/entity")) return null;
        boolean ownTextures = alt.has("textures") && alt.get("textures").isJsonObject() && alt.getAsJsonObject("textures").size() > 0;
        boolean layered = m.equals("forge:item-layer") || m.equals("builtin/generated") || m.equals("item/generated") || m.equals("minecraft:item/generated")
                || m.equals("item/handheld") || m.equals("minecraft:item/handheld");
        // a layered item has its sprites only in the variant; a variant naming a model of its own draws that model with the model's textures
        // (IC2's ic2:te variants are {"model": "ic2:explosive/itnt"}, the textures in the model file), as Forge drew it
        if (!ownTextures && (layered || m.startsWith("forge:"))) return null;
        String parent;
        if (m.equals("forge:item-layer") || m.equals("builtin/generated") || m.equals("item/generated") || m.equals("minecraft:item/generated")) {
            parent = "minecraft:item/generated";
        } else if (m.equals("item/handheld") || m.equals("minecraft:item/handheld")) {
            parent = "minecraft:item/handheld";
        } else if (m.startsWith("forge:")) {
            return null;
        } else {
            int colon = m.indexOf(':');
            String mNs = colon < 0 ? ns : UnitIds1122.namespace(m.substring(0, colon));
            String mPath = Ids.normalizePath(colon < 0 ? m : m.substring(colon + 1));
            String folderPath = mPath.startsWith("item/") || mPath.startsWith("block/") ? mPath : variantModelFolder(mNs, mPath) + mPath;
            // a name without a namespace is the mod's own model when the mod has such a file and vanilla's otherwise (the controller of a
            // smeltery says "model": "orientable"), as the block variants of blockStateModels resolve it
            if (colon < 0 && !modelExists(mNs, folderPath)) {
                mNs = "minecraft";
                folderPath = VANILLA_MODEL_RENAMES.getOrDefault(folderPath, folderPath);
            }
            parent = mNs + ":" + folderPath;
            // a model with no file comes from the mod's own model loader (The Betweenlands' "internal/" models): without textures of its own the variant
            // has nothing to draw here, and naming the file anyway drew the missing model over the loader's (#316)
            if (!ownTextures && !mNs.equals("minecraft") && !modelPresent(parent, out)) return null;
            JsonObject whole = turnedItemModel(acc, alt, ResourceLocation.fromNamespaceAndPath(ns, path), variant, out);
            if (whole != null) return whole;
            if (!mNs.equals("minecraft") && !modelPresent(parent, out) && loaderAccepts(mNs, folderPath)) return standInItemModel(alt);
            // a variant whose model nothing has failed to load, and Forge drew the item's own file (ModelLoader.loadItemModels)
            if (!mNs.equals("minecraft") && !modelPresent(parent, out) && modelExists(ns, "item/" + path)) return null;
        }
        JsonObject model = new JsonObject();
        model.addProperty("parent", parent);
        if (ownTextures) {
            JsonObject textures = new JsonObject();
            for (var t : alt.getAsJsonObject("textures").entrySet()) {
                if (t.getValue().isJsonPrimitive()) textures.addProperty(t.getKey().startsWith("#") ? t.getKey().substring(1) : t.getKey(), lowerRef(t.getValue().getAsString()));
            }
            model.add("textures", textures);
        }
        applyItemTransform(model, alt, out);
        return model;
    }

    /**
     * The folder of a model that a blockstate file names: Forge always read it from the block models (ForgeBlockStateV1.getBlockLocation). A name only the
     * item models have is taken from there. A mod may have both, the item's file building on the block's.
     */
    private static String variantModelFolder(String namespace, String path) {
        return !modelExists(namespace, "block/" + path) && modelExists(namespace, "item/" + path) ? "item/" : "block/";
    }

    /**
     * The file of an item variant whose model a mod's own loader makes, with textures the variant gives it: a flat sprite of the first texture. The loader's
     * model is put in its place after the baking (CustomModels1122.bakeInto); naming the model, which has no file, had the game report it missing.
     */
    static JsonObject standInItemModel(JsonObject variant) {
        JsonObject model = new JsonObject();
        model.addProperty("parent", "minecraft:item/generated");
        for (var t : variant.getAsJsonObject("textures").entrySet()) {
            if (!t.getValue().isJsonPrimitive()) continue;
            JsonObject textures = new JsonObject();
            textures.addProperty("layer0", lowerRef(t.getValue().getAsString()));
            model.add("textures", textures);
            break;
        }
        return model;
    }

    private static volatile Map<String, ResourceLocation> orphanModels = Map.of();

    /**
     * The standalone model generated for a blockstate variant whose file no block or item owns and whose model is an OBJ file, or null. Mods
     * load such variants as parts of the models they draw themselves: Techguns' grenade launcher asks for {@code techguns:grenadelauncher_1#inventory},
     * the drum with the grenades, which its gun renderer turns while firing. 1.12 baked every blockstate file; the variant's model is written
     * (NeoForge's OBJ loader, the variant's textures and flip-v) and baked as a standalone model. JSON variants of such files are baked from the
     * file when asked for (OrphanVariants1122).
     */
    public static ResourceLocation orphanModel(String legacyLocation) {
        return legacyLocation == null ? null : orphanModels.get(legacyLocation);
    }

    /** All models of {@link #orphanModel}, to be baked as standalone models. */
    public static java.util.Collection<ResourceLocation> orphanModelIds() {
        return orphanModels.values();
    }

    private static void orphanObjVariants(Map<String, Supplier<byte[]>> out) {
        Map<String, ResourceLocation> found = new java.util.LinkedHashMap<>();
        for (var mrl : legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoaderRegistry.mcc$requestedVariants()) {
            try {
                String ns = UnitIds1122.namespace(mrl.getNamespace());
                String path = Ids.normalizePath(mrl.getPath());
                ResourceLocation id = ResourceLocation.fromNamespaceAndPath(ns, path);
                // a registered block's or item's variants are translated with it
                if (BuiltInRegistries.BLOCK.containsKey(id) || BuiltInRegistries.ITEM.containsKey(id)) continue;
                JsonObject model = blockstateItemModel(mrl, null, out);
                if (model == null || !model.has("parent") || !model.get("parent").getAsString().contains(":lc1122/obj/")) continue;
                String variant = mrl.getVariant() == null || mrl.getVariant().isEmpty() ? "normal" : mrl.getVariant();
                String file = "item/lc1122/orphan/" + path + "_" + Ids.normalizePath(variant.replace('=', '_').replace(',', '_'));
                byte[] bytes = GSON.toJson(model).getBytes(StandardCharsets.UTF_8);
                out.put("assets/" + ns + "/models/" + file + ".json", () -> bytes);
                found.put(mrl.toString(), ResourceLocation.fromNamespaceAndPath(ns, file));
            } catch (RuntimeException e) {
                LOG.debug("Could not write the model of the blockstate variant {}: {}", mrl, e.toString());
            }
        }
        orphanModels = Map.copyOf(found);
        if (!found.isEmpty()) LOG.info("1.12.2 blockstate variants of files no block or item owns: {} OBJ model(s) written", found.size());
    }

    /**
     * The file below {@code models/} of the OBJ model a blockstate variant names. Forge 1.12.2 put {@code block/} in front of a variant's model, so
     * that file wins over one of the same name elsewhere (Advanced Rocketry has an older motor under models/item/models); the other places are
     * kept for mods whose file is only there. Null when there is none.
     */
    static String objFile(String namespace, String path, java.util.function.Predicate<String> exists) {
        for (String prefix : new String[] {"block/", "", "item/"}) {
            if (exists.test("assets/" + namespace + "/models/" + prefix + path)) return prefix + path;
        }
        return null;
    }

    /**
     * An item whose blockstate variant names an OBJ model (AbyssalCraft's staff, dread katana, cudgel: {@code "model": "mod:staff.obj"} with the file in
     * models/item). The Forge hand/gui transforms of the variant become display.
     */
    private static JsonObject objItemModel(String ns, String m, JsonObject alt, String itemPath, Map<String, Supplier<byte[]>> out) {
        int colon = m.indexOf(':');
        String mNs = colon < 0 ? ns : UnitIds1122.namespace(m.substring(0, colon));
        String mPath = Ids.normalizePath(colon < 0 ? m : m.substring(colon + 1));
        String found = objFile(mNs, mPath, Assets1122::resourceExists);
        if (found == null) return null;
        JsonObject textures = alt.has("textures") && alt.get("textures").isJsonObject() ? alt.getAsJsonObject("textures") : null;
        String objModel = ObjAssets1122.model(mNs, found, textures, ObjAssets1122.custom(alt), "item_" + itemPath, out);
        JsonObject model = new JsonObject();
        model.addProperty("parent", objModel);
        applyItemTransform(model, alt, out);
        return model;
    }

    /**
     * The display views the Forge {@code "transform"} of a legacy blockstate variant gives its model, for a variant baked outside the generated pack
     * ({@code OrphanVariants1122}); {@code model} names its {@code parent} already. Only the views it names: such a model is baked with what the transform
     * does to the whole model, which a model in the pack has in its views.
     */
    public static void addVariantViews(JsonObject model, JsonElement transform) {
        JsonElement views = transform;
        if (transform.isJsonObject()) {
            JsonObject named = new JsonObject();
            for (var e : transform.getAsJsonObject().entrySet()) if (isView(e.getKey())) named.add(e.getKey(), e.getValue());
            views = named;
        }
        JsonObject variant = new JsonObject();
        variant.add("transform", views);
        applyItemTransform(model, variant, Map.of());
    }

    /** Applies a Forge blockstate item transform to the generated modern model. */
    private static void applyItemTransform(JsonObject model, JsonObject alt, Map<String, Supplier<byte[]>> out) {
        // a variant's transform replaces the defaults' one (kept in the copied defaults as "transform"; a variant's is stored under ITEM_TRANSFORM)
        if (alt.has(ITEM_TRANSFORM)) {
            alt = alt.deepCopy();
            alt.add("transform", alt.get(ITEM_TRANSFORM));
        }
        if (alt.has("transform") && alt.get("transform").isJsonObject()) {
            // Forge baked the transform's base into the model and kept the model's own views for the views the transform leaves out (Immersive
            // Engineering's coke oven item: base scale 0.33 on a cube model whose gui view turns it 30/225; with the base alone it showed face on)
            Map<String, org.joml.Matrix4f> own = model.has("parent") && model.get("parent").isJsonPrimitive()
                    ? displayViews(model.get("parent").getAsString(), out) : Map.of();
            JsonObject display = forgeTransformDisplay(alt.getAsJsonObject("transform"), own);
            if (display.size() > 0) model.add("display", display);
        } else if (alt.has("transform") && alt.get("transform").isJsonPrimitive()) {
            // a Forge transform preset by name (Techguns' charging station: "forge:default-block"), the display of the vanilla model it copies
            JsonObject preset = forgeTransformPreset(alt.get("transform").getAsString());
            if (preset != null) model.add("display", preset);
        }
    }

    private static final String[] PERSPECTIVES = {"thirdperson_righthand", "thirdperson_lefthand", "firstperson_righthand", "firstperson_lefthand",
            "head", "gui", "ground", "fixed"};

    /**
     * The display sections of a Forge 1.12 blockstate {@code "transform"} object (ForgeBlockStateV1). Its keys are perspectives
     * ({@code thirdperson_righthand} ..., and the older {@code thirdperson}/{@code firstperson}, whose left hand is the mirror image) and, at the
     * top level, a base transform ({@code translation}, {@code rotation}, {@code scale}, {@code post-rotation}). Forge applied the base to the
     * model itself and each perspective on top of it, and a perspective the file leaves out got the base alone (a large
     * machine model: base scale 0.125, gui scale 1.5). A scale is a number or an array. Each section is the composed matrix, decomposed again.
     */
    static JsonObject forgeTransformDisplay(JsonObject transform) {
        return forgeTransformDisplay(transform, Map.of());
    }

    /** As {@link #forgeTransformDisplay(JsonObject)}, a view the transform leaves out taking the model's own view ({@code own}) on top of the base. */
    static JsonObject forgeTransformDisplay(JsonObject transform, Map<String, org.joml.Matrix4f> own) {
        java.util.Map<String, org.joml.Matrix4f> views = new java.util.LinkedHashMap<>();
        JsonObject base = new JsonObject();
        for (var e : transform.entrySet()) {
            String k = e.getKey();
            switch (k) {
                case "translation", "rotation", "scale", "post-rotation" -> base.add(k, e.getValue());
                default -> {
                    if (!e.getValue().isJsonObject()) continue;
                    org.joml.Matrix4f m = trsr(e.getValue().getAsJsonObject());
                    if (k.equals("thirdperson") || k.equals("firstperson")) {
                        views.putIfAbsent(k + "_righthand", m);
                        views.putIfAbsent(k + "_lefthand", new org.joml.Matrix4f().scaling(-1, 1, 1).mul(m).mul(new org.joml.Matrix4f().scaling(-1, 1, 1)));
                    } else {
                        views.put(k, m);
                    }
                }
            }
        }
        boolean hasBase = base.size() > 0;
        org.joml.Matrix4f b = hasBase ? trsr(base) : new org.joml.Matrix4f();
        JsonObject display = new JsonObject();
        for (String v : PERSPECTIVES) {
            org.joml.Matrix4f m = views.get(v);
            if (m == null && hasBase) m = own.get(v);
            if (m == null && !hasBase) continue;
            org.joml.Matrix4f all = new org.joml.Matrix4f(m == null ? new org.joml.Matrix4f() : m).mul(b);
            display.add(v, displaySection(all));
        }
        for (var e : views.entrySet()) {
            if (!display.has(e.getKey()) && !e.getKey().startsWith("thirdperson") && !e.getKey().startsWith("firstperson")) {
                display.add(e.getKey(), displaySection(new org.joml.Matrix4f(e.getValue()).mul(b)));
            }
        }
        return display;
    }

    /**
     * The display views of a model and its parents (the nearest file that names a view wins), as matrices; empty when none is found. A section
     * is vanilla's ItemTransform: translation in 1/16 block, rotation in XYZ degrees, scale.
     */
    private static Map<String, org.joml.Matrix4f> displayViews(String modelId, Map<String, Supplier<byte[]>> out) {
        Map<String, org.joml.Matrix4f> views = new java.util.HashMap<>();
        String id = modelId;
        for (int depth = 0; id != null && depth < 16; depth++) {
            JsonObject json = modelJson(id, out);
            if (json == null) break;
            if (json.has("display") && json.get("display").isJsonObject()) {
                for (var e : json.getAsJsonObject("display").entrySet()) {
                    if (!views.containsKey(e.getKey()) && e.getValue().isJsonObject()) views.put(e.getKey(), displayMatrix(e.getValue().getAsJsonObject()));
                }
            }
            id = json.has("parent") && json.get("parent").isJsonPrimitive() ? json.get("parent").getAsString() : null;
            if (id != null && id.indexOf(':') < 0) id = "minecraft:" + id;
        }
        return views;
    }

    static org.joml.Matrix4f displayMatrix(JsonObject section) {
        float[] t = vec(section, "translation", 0), r = vec(section, "rotation", 0), sc = vec(section, "scale", 1);
        return new org.joml.Matrix4f().translate(t[0] / 16, t[1] / 16, t[2] / 16)
                .rotate(new org.joml.Quaternionf().rotationXYZ((float) Math.toRadians(r[0]), (float) Math.toRadians(r[1]), (float) Math.toRadians(r[2])))
                .scale(sc[0], sc[1], sc[2]);
    }

    private static float[] vec(JsonObject o, String key, float fallback) {
        float[] v = {fallback, fallback, fallback};
        if (o.has(key) && o.get(key).isJsonArray() && o.getAsJsonArray(key).size() == 3) {
            for (int i = 0; i < 3; i++) v[i] = o.getAsJsonArray(key).get(i).getAsFloat();
        }
        return v;
    }

    /**
     * A Forge TRSR object as a matrix: translation, then rotation, scale and post-rotation (all about the block centre). Also the base of the model
     * state a loader model of a blockstate variant is baked with (CustomModels1122).
     */
    public static org.joml.Matrix4f trsr(JsonObject t) {
        org.joml.Matrix4f m = new org.joml.Matrix4f();
        if (t.has("matrix") && t.get("matrix").isJsonArray() && t.getAsJsonArray("matrix").size() == 3) {
            // three rows of four, and no other key beside it
            for (int row = 0; row < 3; row++) {
                JsonArray cells = t.getAsJsonArray("matrix").get(row).getAsJsonArray();
                for (int column = 0; column < 4; column++) m.set(column, row, cells.get(column).getAsFloat());
            }
            return m.determineProperties(); // set(column, row) leaves the matrix marked as the identity, and a product would skip it
        }
        if (t.has("translation") && t.get("translation").isJsonArray() && t.getAsJsonArray("translation").size() == 3) {
            var a = t.getAsJsonArray("translation");
            m.translate(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat());
        }
        m.rotate(rotation(t.get("rotation")));
        if (t.has("scale")) {
            JsonElement sc = t.get("scale");
            if (sc.isJsonPrimitive()) {
                float f = sc.getAsFloat();
                m.scale(f);
            } else if (sc.isJsonArray() && sc.getAsJsonArray().size() == 3) {
                var a = sc.getAsJsonArray();
                m.scale(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat());
            }
        }
        m.rotate(rotation(t.get("post-rotation")));
        return m;
    }

    /** A Forge rotation: a list of single-axis rotations in degrees, one such object, or a quaternion [x, y, z, w]. */
    private static org.joml.Quaternionf rotation(JsonElement r) {
        org.joml.Quaternionf q = new org.joml.Quaternionf();
        if (r == null || r.isJsonNull()) return q;
        if (r.isJsonArray() && r.getAsJsonArray().size() == 4 && r.getAsJsonArray().get(0).isJsonPrimitive()) {
            var a = r.getAsJsonArray();
            return q.set(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat(), a.get(3).getAsFloat()).normalize();
        }
        List<JsonElement> parts = new ArrayList<>();
        if (r.isJsonArray()) r.getAsJsonArray().forEach(parts::add);
        else parts.add(r);
        for (JsonElement p : parts) {
            if (!p.isJsonObject()) continue;
            for (var axis : p.getAsJsonObject().entrySet()) {
                if (!axis.getValue().isJsonPrimitive()) continue;
                float rad = (float) Math.toRadians(axis.getValue().getAsDouble());
                switch (axis.getKey()) {
                    case "x" -> q.rotateX(rad);
                    case "y" -> q.rotateY(rad);
                    case "z" -> q.rotateZ(rad);
                    default -> { }
                }
            }
        }
        return q;
    }

    /** One display section (rotation in XYZ degrees, translation in 1/16 block, scale) of a composed transform. */
    private static JsonObject displaySection(org.joml.Matrix4f m) {
        org.joml.Vector3f translation = m.getTranslation(new org.joml.Vector3f());
        org.joml.Vector3f scale = m.getScale(new org.joml.Vector3f());
        if (m.determinant() < 0) scale.x = -scale.x; // a mirrored view (the left hand of an older "thirdperson")
        org.joml.Matrix3f rot = new org.joml.Matrix3f(m.get3x3(new org.joml.Matrix3f())).scale(1 / scale.x, 1 / scale.y, 1 / scale.z);
        org.joml.Vector3f euler = eulerXYZ(rot);
        JsonObject d = new JsonObject();
        com.google.gson.JsonArray ra = new com.google.gson.JsonArray(), ta = new com.google.gson.JsonArray(), sa = new com.google.gson.JsonArray();
        for (float v : new float[] {euler.x, euler.y, euler.z}) ra.add(round(Math.toDegrees(v)));
        for (float v : new float[] {translation.x, translation.y, translation.z}) ta.add(round(Math.max(-80, Math.min(80, v * 16))));
        for (float v : new float[] {scale.x, scale.y, scale.z}) sa.add(round(Math.max(-4, Math.min(4, v))));
        d.add("rotation", ra);
        d.add("translation", ta);
        d.add("scale", sa);
        return d;
    }

    private static double round(double v) {
        return Math.round(v * 10000) / 10000.0;
    }

    /**
     * The angles (radians) of a display section's rotation, which vanilla applies as {@code rotationXYZ(x, y, z)} = Rx * Ry * Rz, read from the
     * rotation matrix. At y = +-90 degrees x and z turn about the same axis (gimbal lock): x is set to 0 and z carries the whole turn. JOML's
     * quaternion getEulerAnglesXYZ reads x and z independently from values that are both near zero there and returned a wrong pair: Thermal
     * Innovation's Fluxbore ({y: -90}, {z: 25} in first person) came out as y -90, z 180, turned towards the camera and filling half the screen.
     */
    static org.joml.Vector3f eulerXYZ(org.joml.Matrix3f rot) {
        // rot.get(column, row); with a = x, b = y, c = z the matrix is
        // [ cb*cc            -cb*sc             sb    ]
        // [ ca*sc+sa*sb*cc   ca*cc-sa*sb*sc    -sa*cb ]
        // [ sa*sc-ca*sb*cc   sa*cc+ca*sb*sc     ca*cb ]
        float sb = Math.max(-1, Math.min(1, rot.get(2, 0)));
        float y = (float) Math.asin(sb);
        if (Math.abs(sb) < 0.9999999F) {
            float x = (float) Math.atan2(-rot.get(2, 1), rot.get(2, 2));
            float z = (float) Math.atan2(-rot.get(1, 0), rot.get(0, 0));
            return new org.joml.Vector3f(x, y, z);
        }
        // gimbal lock (cb = 0): with a = 0 the middle row is [sc, cc, 0]
        float z = (float) Math.atan2(rot.get(0, 1), rot.get(1, 1));
        return new org.joml.Vector3f(0, y, z);
    }

    /** Forge 1.12's named item transforms (ForgeBlockStateV1): the display sections of vanilla's block, generated-item and handheld models. */
    private static JsonObject forgeTransformPreset(String name) {
        String json = switch (name) {
            case "forge:default-block" -> "{\"gui\":{\"rotation\":[30,225,0],\"scale\":[0.625,0.625,0.625]},"
                    + "\"ground\":{\"translation\":[0,3,0],\"scale\":[0.25,0.25,0.25]},\"fixed\":{\"scale\":[0.5,0.5,0.5]},"
                    + "\"thirdperson_righthand\":{\"rotation\":[75,45,0],\"translation\":[0,2.5,0],\"scale\":[0.375,0.375,0.375]},"
                    + "\"thirdperson_lefthand\":{\"rotation\":[75,-45,0],\"translation\":[0,2.5,0],\"scale\":[0.375,0.375,0.375]},"
                    + "\"firstperson_righthand\":{\"rotation\":[0,45,0],\"scale\":[0.4,0.4,0.4]},"
                    + "\"firstperson_lefthand\":{\"rotation\":[0,225,0],\"scale\":[0.4,0.4,0.4]}}";
            case "forge:default-item" -> "{\"ground\":{\"translation\":[0,2,0],\"scale\":[0.5,0.5,0.5]},"
                    + "\"head\":{\"rotation\":[0,180,0],\"translation\":[0,13,7]},"
                    + "\"thirdperson_righthand\":{\"translation\":[0,3,1],\"scale\":[0.55,0.55,0.55]},"
                    + "\"firstperson_righthand\":{\"rotation\":[0,-90,25],\"translation\":[1.13,3.2,1.13],\"scale\":[0.68,0.68,0.68]},"
                    + "\"firstperson_lefthand\":{\"rotation\":[0,90,-25],\"translation\":[-1.13,3.2,1.13],\"scale\":[0.68,0.68,0.68]},"
                    + "\"fixed\":{\"rotation\":[0,180,0]}}";
            case "forge:default-tool" -> "{\"ground\":{\"translation\":[0,2,0],\"scale\":[0.5,0.5,0.5]},\"head\":{\"rotation\":[0,180,0],\"translation\":[0,13,7]},"
                    + "\"fixed\":{\"rotation\":[0,180,0]},"
                    + "\"thirdperson_righthand\":{\"rotation\":[0,-90,55],\"translation\":[0,4,0.5],\"scale\":[0.85,0.85,0.85]},"
                    + "\"thirdperson_lefthand\":{\"rotation\":[0,90,-55],\"translation\":[0,4,0.5],\"scale\":[0.85,0.85,0.85]},"
                    + "\"firstperson_righthand\":{\"rotation\":[0,-90,25],\"translation\":[1.13,3.2,1.13],\"scale\":[0.68,0.68,0.68]},"
                    + "\"firstperson_lefthand\":{\"rotation\":[0,90,-25],\"translation\":[1.13,3.2,1.13],\"scale\":[0.68,0.68,0.68]}}";
            default -> null;
        };
        return json == null ? null : com.google.gson.JsonParser.parseString(json).getAsJsonObject();
    }

    // ------------------------------------------------------------------------------------------------------------------------------
    // one block

    /**
     * Whether the blockstate file being translated is a Forge blockstate (forge_marker): only those read the "textures" of a variant or
     * multipart entry; a vanilla 1.12 blockstate ignored them (Scape and Run's fences name a texture file the mod does not have there, the
     * model's own texture is the real one).
     */
    private static final ThreadLocal<Boolean> FORGE_MARKER = ThreadLocal.withInitial(() -> Boolean.TRUE);

    /** The name the mod's own files carry for a block: its 1.12 registry name when the modern block lives under the layer's alias for a replaced vanilla block. */
    private static ResourceLocation legacyFileId(Block block, ResourceLocation id) {
        if (!"legacyconnector".equals(id.getNamespace()) || !id.getPath().startsWith("minecraft_") || block.getRegistryName() == null) return id;
        var name = block.getRegistryName();
        ResourceLocation own = ResourceLocation.fromNamespaceAndPath(UnitIds1122.namespace(name.getNamespace()), Ids.normalizePath(name.getPath()));
        return "minecraft".equals(own.getNamespace()) ? own : id;
    }

    /**
     * The blockstate file of 1.12.2's own redstone wire: a mod that registers its wire under vanilla's name has no file of its own and was drawn
     * with this one, by the connections its getActualState tells.
     */
    private static final String WIRE_FILE = "{'multipart':["
            + "{'when':{'OR':[{'north':'none','east':'none','south':'none','west':'none'},{'north':'side|up','east':'side|up'},{'east':'side|up','south':'side|up'},"
            + "{'south':'side|up','west':'side|up'},{'west':'side|up','north':'side|up'}]},'apply':{'model':'redstone_dot'}},"
            + "{'when':{'OR':[{'north':'side|up'},{'north':'none','east':'none','south':'side|up','west':'none'}]},'apply':{'model':'redstone_side0'}},"
            + "{'when':{'OR':[{'south':'side|up'},{'north':'side|up','east':'none','south':'none','west':'none'}]},'apply':{'model':'redstone_side_alt0'}},"
            + "{'when':{'OR':[{'east':'side|up'},{'north':'none','east':'none','south':'none','west':'side|up'}]},'apply':{'model':'redstone_side_alt1','y':270}},"
            + "{'when':{'OR':[{'west':'side|up'},{'north':'none','east':'side|up','south':'none','west':'none'}]},'apply':{'model':'redstone_side1','y':270}},"
            + "{'when':{'north':'up'},'apply':{'model':'redstone_up'}},{'when':{'east':'up'},'apply':{'model':'redstone_up','y':90}},"
            + "{'when':{'south':'up'},'apply':{'model':'redstone_up','y':180}},{'when':{'west':'up'},'apply':{'model':'redstone_up','y':270}}]}";

    /** Whether the block's state mapper sends a state to a blockstate file that is there: that one draws the block then. */
    private static boolean mapsToAFile(Block block, Map<IBlockState, legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation> mapped) {
        if (mapped == null) return false;
        try {
            java.util.Set<String> asked = new java.util.HashSet<>();
            for (var location : mapped.values()) {
                if (location == null || !asked.add(location.getNamespace() + ":" + location.getPath())) continue;
                if (readOriginal(ResourceLocation.fromNamespaceAndPath(UnitIds1122.namespace(location.getNamespace()), Ids.normalizePath(location.getPath()))) != null) return true;
            }
        } catch (RuntimeException e) {
            LOG.debug("The state mapper of {} failed: {}", block.getRegistryName(), e.toString());
        }
        return false;
    }

    /** The game's own file for a block that has none, or null. */
    static JsonObject gameFile(Block block) {
        return block instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockRedstoneWire
                ? com.google.gson.JsonParser.parseString(WIRE_FILE.replace('\'', '"')).getAsJsonObject() : null;
    }

    private static boolean translate(Block block, ResourceLocation id, Map<String, Supplier<byte[]>> out, Stats stats) {
        boolean debug = Flags.DEBUG_ASSETS.get() != null && id.getPath().equals(Flags.DEBUG_ASSETS.get());
        // a block that replaces a vanilla block is registered under an id of the layer's own (BlockBridge1122) but its mod's blockstate file is
        // named for the 1.12 registry name ("minecraft:redstone_wire")
        JsonObject file = readOriginal(legacyFileId(block, id));
        Map<IBlockState, legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation> mapped = null;
        var mapper = legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.mcc$stateMapper(block);
        if (mapper != null) {
            try {
                mapped = legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.mcc$ownStateModels(mapper, block);
            } catch (RuntimeException | LinkageError e) {
                LOG.debug("The state mapper of {} failed: {}", id, e.toString());
            }
        }
        JsonObject original = file != null || mapsToAFile(block, mapped) ? file : gameFile(block);
        FORGE_MARKER.set(original != null && original.has("forge_marker"));
        boolean multipart = original != null && original.has("multipart") && original.get("multipart").isJsonArray() && !original.has("variants");
        IBlockState def = null;
        try {
            def = block.getDefaultState();
        } catch (RuntimeException ignored) {
            // no default state: any state stands for its meta
        }
        Map<Integer, List<IBlockState>> byMeta = new TreeMap<>();
        for (IBlockState state : new ArrayList<>(block.getBlockState().getValidStates())) {
            int meta;
            try {
                meta = block.getMetaFromState(state) & 15;
            } catch (RuntimeException e) {
                meta = 0;
            }
            byMeta.computeIfAbsent(meta, m -> new ArrayList<>()).add(state);
        }
        if (byMeta.isEmpty()) byMeta.put(0, new ArrayList<>());
        int[] alias = metaAliases(block, byMeta.keySet());
        if (alias != null) META_ALIASES.put(id, alias);
        else META_ALIASES.remove(id);
        Map<Integer, Res> results = new TreeMap<>();
        boolean translucentMeta = false;
        boolean cutoutMeta = false;
        List<String> reasons = new ArrayList<>();
        // an animated block's renderer draws the part that moves: when the part that stands still is an empty model, the chunk draws nothing
        boolean animated = StatesBridge1122.animated(block);
        for (var entry : byMeta.entrySet()) {
            int meta = entry.getKey();
            List<IBlockState> candidates = new ArrayList<>(entry.getValue());
            if (def != null && candidates.size() > 1) {
                IBlockState d = def;
                candidates.sort((x, y) -> Integer.compare(agreement(y, d), agreement(x, d)));
            }
            Res best = null;
            IBlockState bestState = null;
            for (IBlockState state : candidates) {
                Res r;
                try {
                    r = multipart ? resolveMultipart(original, id, state, "meta_" + meta, out)
                            : resolveState(original, id, state, mapped == null ? null : mapped.get(state), "meta_" + meta, out);
                } catch (RuntimeException e) {
                    r = new Res();
                    r.fallback = e.toString();
                    r.model = fallbackModel(id, null, "meta_" + meta, out);
                }
                if (best == null) {
                    best = r;
                    bestState = state;
                }
                // likewise a state the file gives submodels only, and this one none of them (the bare state of a wall whose post and arms are
                // submodels): 1.12 drew the missing model for it, which the world never showed since getActualState always gives a post or arms; a
                // state of the same metadata that draws something stands for it instead
                if (!r.empty && !(r.modelless && (mapped != null || namesModel(original))) || animated) {
                    best = r;
                    bestState = state;
                    break;
                }
            }
            if (best == null) {
                best = new Res();
                best.fallback = "no states";
                best.model = fallbackModel(id, null, "meta_" + meta, out);
            }
            String renderType = renderTypeOf(block, bestState != null ? bestState : def, best, out);
            // (no render type: a variant with a Forge transform still gets a wrapper that carries it as the model's display)
            best.model = withRenderType(best.model, renderType, id, out);
            for (int i = 0; i < best.parts.size(); i++) best.parts.set(i, withRenderType(best.parts.get(i), renderType, id, out));
            if (renderType != null) {
                if (renderType.endsWith("translucent")) translucentMeta = true;
                else cutoutMeta = true;
            }
            if (best.nothing == null) {
                for (IBlockState state : candidates) {
                    if (state == bestState || !StatesBridge1122.metaHolds(state)) continue;
                    best.ofStored = nothing(original, multipart, id, state, mapped == null ? null : mapped.get(state), out);
                    break;
                }
            }
            results.put(meta, best);
            if (best.fallback != null) FALLBACK_STATES.add(id + "#meta=" + meta);
            collectModelTextures(best, out);
            if (best.fallback != null) reasons.add("meta " + meta + ": " + best.fallback);
            if (debug) LOG.info("meta {} of {}: {} parts={} fallback={}", meta, id, best.model, best.parts, best.fallback);
        }
        try {
            stateModels(block, id, original, multipart, mapped, results, out);
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("No models for the states the metadata of {} does not hold: {}", id, e.toString());
        }
        // a block nobody sees the model of has none in its jar (a portal its tile entity draws), or a file that names none ({"forge_marker": 1}
        // of a machine): nothing is missing; nor for one whose state mapper answers that no state has a model
        if (!namesModel(original) && (mapper == null ? drawnWithoutModel(block, def) : mapped != null && mapped.isEmpty() && drawnByTileEntity(block, def))) reasons.clear();
        boolean anyParts = false;
        for (Res r : results.values()) anyParts |= !r.parts.isEmpty() || r.nothing != null || r.ofStored != null;
        JsonObject result = new JsonObject();
        Map<Integer, String> itemModels = new TreeMap<>();
        if (multipart || anyParts) {
            JsonArray mp = new JsonArray();
            Res first = results.values().iterator().next();
            for (int meta = 0; meta < 16; meta++) {
                Res r = results.get(alias == null ? meta : alias[meta]);
                if (r == null) r = first;
                List<JsonElement> all = new ArrayList<>();
                if (r.model != null) all.add(r.model);
                all.addAll(r.parts);
                // an item of the block shows the look that stands for the metadata
                for (JsonElement apply : r.drawn()) {
                    JsonObject when = new JsonObject();
                    when.addProperty("meta", String.valueOf(meta));
                    JsonObject part = new JsonObject();
                    part.add("when", when);
                    part.add("apply", apply);
                    mp.add(part);
                }
                String m = modelOf(all.isEmpty() ? null : all.get(0));
                if (m != null) itemModels.put(meta, m);
            }
            result.add("multipart", mp);
        } else {
            JsonObject variants = new JsonObject();
            Res first = results.containsKey(0) ? results.get(0) : results.values().iterator().next();
            for (int meta = 0; meta < 16; meta++) {
                Res r = results.get(alias == null ? meta : alias[meta]);
                if (r == null) r = first;
                variants.add("meta=" + meta, r.model);
                String m = modelOf(r.model);
                if (m != null) itemModels.put(meta, m);
            }
            result.add("variants", variants);
        }
        if (translucentMeta) stats.translucent++;
        else if (cutoutMeta) stats.cutout++;
        else stats.solid++;
        byte[] bytes = GSON.toJson(result).getBytes(StandardCharsets.UTF_8);
        out.put("assets/" + id.getNamespace() + "/blockstates/" + id.getPath() + ".json", () -> bytes);
        blockItemModels(block, id, itemModels, out);
        if (debug) LOG.info("blockstate {}: {}", id, GSON.toJson(result));
        if (reasons.isEmpty()) {
            stats.translated++;
        } else {
            stats.fellBack++;
            stats.fallbacks.add(id.toString() + " [" + reasons.get(0) + (reasons.size() > 1 ? " +" + (reasons.size() - 1) : "") + "]");
            org.kylebeep.legacyconnector.core.degraded.Degraded.note(org.kylebeep.legacyconnector.core.degraded.Degraded.Category.ASSET_FALLBACK, id.getNamespace(), id.getPath() + " blockstate",
                    () -> reasons.size() + " metadata value(s) fell back to a default model, first: " + reasons.get(0));
        }
        // Custom mappers can redirect states to another file; do not suppress this source in that case.
        return original != null && original.has("forge_marker") && reasons.isEmpty() && mapped == null;
    }

    /**
     * Per block: the metadata values no state is saved as, mapped to the value of the state {@code getStateFromMeta} reads them as (a
     * horizontal block reads 0 and 1 as north, saved as 2). 1.12 drew a stored value through that state, so it gets that value's model;
     * the modern block keeps all 16 values (its default state is 0), and anything that places the default (a structure, a command, another
     * mod) would otherwise draw a model the block never had. Null for a block whose values all have states of their own.
     */
    private static final Map<ResourceLocation, int[]> META_ALIASES = new java.util.concurrent.ConcurrentHashMap<>();

    /** The value each metadata value is drawn as (see {@link #META_ALIASES}), or null when every value is drawn as itself. */
    public static int[] metaAliases(ResourceLocation id) {
        return META_ALIASES.get(id);
    }

    public static int[] metaAliases(Block block, Set<Integer> held) {
        int[] alias = new int[16];
        boolean any = false;
        for (int m = 0; m < 16; m++) {
            alias[m] = m;
            if (held.contains(m)) continue;
            try {
                IBlockState state = block.getStateFromMeta(m);
                int to = state == null ? m : block.getMetaFromState(state) & 15;
                if (to != m && held.contains(to)) {
                    alias[m] = to;
                    any = true;
                }
            } catch (RuntimeException | LinkageError e) {
                // a value the block cannot read keeps the block's first model
            }
        }
        return any ? alias : null;
    }

    /** A block that could not be translated at all: every meta draws a cube. */
    private static void fallbackBlockstate(ResourceLocation id, JsonObject hint, Map<String, Supplier<byte[]>> out) {
        JsonObject variants = new JsonObject();
        JsonElement model = fallbackModel(id, hint, "all", out);
        for (int meta = 0; meta < 16; meta++) {
            variants.add("meta=" + meta, model);
            FALLBACK_STATES.add(id + "#meta=" + meta);
        }
        JsonObject result = new JsonObject();
        result.add("variants", variants);
        byte[] bytes = GSON.toJson(result).getBytes(StandardCharsets.UTF_8);
        out.put("assets/" + id.getNamespace() + "/blockstates/" + id.getPath() + ".json", () -> bytes);
    }

    // ------------------------------------------------------------------------------------------------------------------------------
    // states the metadata does not hold

    /**
     * Most models of states beyond its metadata one block may have baked while the resources load. A block with more (a pump whose six sides connect in
     * three ways each: 4374 states; a machine with a level, a type and a side setting) has its looks built when they are asked for
     * ({@link StateLooks}): the same looks, from the same parts, but only those that are drawn.
     */
    private static final int MAX_STATE_MODELS = 2048;
    /** Most such models of all blocks together, so that a pack of many such blocks does not bake without bound; the blocks past it as above. */
    private static final int STATE_MODEL_BUDGET = 32768;
    /** Most states beyond the metadata of one block whose variants are resolved while the resources load. */
    private static final int MAX_STATE_MODEL_STATES = 32768;
    /** Most states of all blocks together whose variants are resolved then (a mod wire with colour x power x four connections has 20736). */
    private static final int STATE_WORK_BUDGET = 300000;
    private static final java.util.concurrent.atomic.AtomicInteger STATE_WORK_USED = new java.util.concurrent.atomic.AtomicInteger();
    private static final Map<String, ResourceLocation> STATE_MODELS_BUILDING = new java.util.concurrent.ConcurrentHashMap<>();
    private static volatile Map<String, ResourceLocation> stateModels = Map.of();
    private static final java.util.Set<String> LIKE_META_BUILDING = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static volatile java.util.Set<String> likeMeta = java.util.Set.of();

    /**
     * Whether a legacy model location only states beyond their block's metadata use has the very variant of their metadata's state, so that it got
     * no model of its own here. In 1.12 it was a model of its own all the same: what a mod put in the metadata state's place did not change it.
     */
    public static boolean looksLikeItsMeta(String legacyLocation) {
        return likeMeta.contains(legacyLocation);
    }

    /**
     * The model generated for a legacy model location that only states beyond their block's metadata use (EnderIO's
     * {@code enderio:block_alloy_smelter#render=front}), or null. Such a state is not a modern state, so its variant cannot live in the
     * modern blockstate file: it becomes a standalone model (ModelEvent.RegisterAdditional) the legacy model lookups resolve to.
     */
    public static ResourceLocation stateModel(String legacyLocation) {
        return legacyLocation == null ? null : stateModels.get(legacyLocation);
    }

    /** All models of {@link #stateModel}, to be baked as standalone models. */
    public static java.util.Collection<ResourceLocation> stateModelIds() {
        return stateModels.values();
    }

    /**
     * In 1.12 every state of a block had its own blockstate variant, also states whose properties the metadata does not store (render
     * parts a mod's smart model collects, as EnderIO's machines do with {@code render=front_on_east}). Here a block state is one modern
     * {@code meta} state; these states get their variant built the same way, as a model file of its own (rotations as root transforms,
     * submodels as children of a composite model). States that look like their metadata's state keep that model.
     */
    private static void stateModels(Block block, ResourceLocation id, JsonObject original, boolean multipart,
            Map<IBlockState, legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation> mapped,
            Map<Integer, Res> results, Map<String, Supplier<byte[]>> out) {
        List<IBlockState> extra = new ArrayList<>();
        int held = 0;
        for (IBlockState state : block.getBlockState().getValidStates()) {
            if (StatesBridge1122.metaHolds(state)) held++;
            else extra.add(state);
        }
        // no state held at all: getStateFromMeta does not answer with the block's own states, so nothing tells the states apart
        // many states may share a few models (a block with a 16-value color property and a render property: EnderIO's fused quartz has 352 states
        // beyond its metadata but about 20 distinct variants), so the cap is on the distinct models below, and this one only bounds the work
        if (held == 0 || extra.isEmpty()) return;
        Supplier<StateLooks> later = () -> StateLooks.of(block, id, original, multipart, mapped, extra, out);
        // a block whose models only the load can bake (a mod's model loader, an OBJ file) has all of them then, however many, as in 1.12
        boolean all12 = false;
        if (extra.size() > MAX_STATE_MODEL_STATES || extra.size() > 1024 && STATE_WORK_USED.addAndGet(extra.size()) > STATE_WORK_BUDGET) {
            if (buildLater(block, id, later.get(), extra.size() + " states beyond its metadata")) return;
            all12 = true;
        }
        var locations = mapped != null ? mapped
                : new legacyconnector.v1_12_2.net.minecraft.client.renderer.block.statemap.DefaultStateMapper().putStateModelLocations(block);
        if (locations == null || locations.isEmpty()) return;
        // a location a state of the metadata also uses is that state's model
        java.util.Set<String> metaLocations = new java.util.HashSet<>();
        for (var e : locations.entrySet()) if (e.getValue() != null && StatesBridge1122.metaHolds(e.getKey())) metaLocations.add(e.getValue().toString());
        java.util.Set<String> done = new java.util.HashSet<>();
        Map<String, ResourceLocation> byName = new java.util.LinkedHashMap<>();
        Map<String, ResourceLocation> byContent = new java.util.HashMap<>();
        java.util.Set<String> alike = new java.util.HashSet<>();
        int n = 0;
        for (IBlockState state : extra) {
            var location = locations.get(state);
            if (location == null) continue;
            String name = location.toString();
            if (metaLocations.contains(name) || !done.add(name)) continue;
            String key = "state_" + n++;
            Res r;
            LOADER_STATE.set(state);
            try {
                r = multipart ? resolveMultipart(original, id, state, key, out) : resolveState(original, id, state, mapped == null ? null : mapped.get(state), key, out);
            } catch (RuntimeException e) {
                continue;
            } finally {
                LOADER_STATE.remove();
            }
            if (r.fallback != null) continue; // nothing better than the model of its metadata
            // the state's own textures may live outside blocks/ and items/ (Betweenlands' puddles: fluids/); the metadata's states listed only theirs
            collectModelTextures(r, out);
            List<JsonElement> all = drawnModels(block, id, state, r, out);
            int meta;
            try {
                meta = block.getMetaFromState(state) & 15;
            } catch (RuntimeException e) {
                meta = 0;
            }
            Res metaRes = results.get(meta);
            if (metaRes != null) {
                if (GSON.toJson(metaRes.drawn()).equals(GSON.toJson(all))) {
                    alike.add(name);
                    continue;
                }
            }
            // states with the same variant share one model file
            String content = GSON.toJson(all);
            ResourceLocation model = byContent.get(content);
            if (model == null) {
                if (!all12 && byContent.size() >= MAX_STATE_MODELS) {
                    if (buildLater(block, id, later.get(), "more than " + MAX_STATE_MODELS + " distinct variants beyond its metadata")) {
                        dropStateFiles(id, byContent.values(), out);
                        return;
                    }
                    all12 = true;
                }
                model = stateModelFile(id, key, all, out);
                if (model != null) byContent.put(content, model);
            }
            if (model != null) byName.put(name, model);
        }
        if (byName.isEmpty()) {
            LIKE_META_BUILDING.addAll(alike);
            return;
        }
        STATE_MODELS_WANTED.add(new WantedModels(id, byContent.size(), byName, alike, used -> {
            if (!buildLater(block, id, later.get(), byContent.size() + " additional models with " + used + " of " + STATE_MODEL_BUDGET + " already used")) return false;
            dropStateFiles(id, byContent.values(), out);
            return true;
        }));
    }

    /** Has a block's looks built when they are asked for; false for one that can only be baked with the resources ({@code looks} is null). */
    private static boolean buildLater(Block block, ResourceLocation id, StateLooks looks, String why) {
        if (looks == null) return false;
        LOG.info("1.12.2 state models: {} has {}; each is built when it is first drawn", id, why);
        STATE_LOOKS_BUILDING.put(block, looks);
        return true;
    }

    /** Takes back the files only the given state models are in (see {@link #stateModelFile}), so that the game does not read them for nothing. */
    private static void dropStateFiles(ResourceLocation id, java.util.Collection<ResourceLocation> models, Map<String, Supplier<byte[]>> out) {
        String own = "block/lc1122/state/" + id.getPath() + "_state_";
        for (ResourceLocation model : models) if (model.getPath().startsWith(own)) out.remove("assets/" + model.getNamespace() + "/models/" + model.getPath() + ".json");
    }

    /**
     * The models one block needs for the states beyond its metadata. {@code alike}: the names whose variant is their metadata's. {@code later}: told how
     * much of the budget is used, has the looks built when they are drawn instead; false when that cannot be.
     */
    record WantedModels(ResourceLocation block, int models, Map<String, ResourceLocation> byName, Set<String> alike, java.util.function.IntPredicate later) {
        WantedModels(ResourceLocation block, int models, Map<String, ResourceLocation> byName) {
            this(block, models, byName, Set.of(), used -> false);
        }
    }

    private static final java.util.Queue<WantedModels> STATE_MODELS_WANTED = new java.util.concurrent.ConcurrentLinkedQueue<>();

    /**
     * The blocks that get their models within the budget: those that need the fewest first, whatever order the blocks came in. A pack's few blocks with a
     * thousand states each used to take it all, and the stairs and fences of the mods after them lost their corners and arms.
     */
    static List<WantedModels> withinBudget(java.util.Collection<WantedModels> wanted, int budget, java.util.function.BiConsumer<WantedModels, Integer> refused) {
        List<WantedModels> sorted = new ArrayList<>(wanted);
        sorted.sort(java.util.Comparator.comparingInt(WantedModels::models).thenComparing(WantedModels::block));
        List<WantedModels> granted = new ArrayList<>();
        int used = 0;
        for (WantedModels w : sorted) {
            if ((long) used + w.models() > budget) {
                refused.accept(w, used);
                continue;
            }
            used += w.models();
            granted.add(w);
        }
        return granted;
    }

    private static void grantStateModels() {
        List<WantedModels> granted = new ArrayList<>();
        granted.addAll(withinBudget(STATE_MODELS_WANTED, STATE_MODEL_BUDGET, (block, used) -> {
            if (!block.later().test(used)) granted.add(block);
        }));
        for (WantedModels w : granted) {
            STATE_MODELS_BUILDING.putAll(w.byName());
            LIKE_META_BUILDING.addAll(w.alike());
        }
        STATE_MODELS_WANTED.clear();
    }

    private static final Map<Block, StateLooks> STATE_LOOKS_BUILDING = java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());
    private static volatile Map<Block, StateLooks> stateLooks = Map.of();

    /** The blocks whose looks beyond their metadata are built when they are asked for, as the last translation left them. */
    public static Map<Block, StateLooks> stateLooks() {
        return stateLooks;
    }

    /** Set while a look is resolved apart from the pack: its files go into a map of its own under names made of their content. */
    private static final class LookRun {
        /** The parsed files, kept from the translation: a look never sees files of a later one. */
        final Map<String, java.util.Optional<JsonObject>> json;
        /** A model only the load of the resources can bake was named. */
        boolean loadOnly;

        LookRun(Map<String, java.util.Optional<JsonObject>> json) {
            this.json = json;
        }
    }

    private static final ThreadLocal<LookRun> LOOK_RUN = new ThreadLocal<>();

    /** The end of a generated file's name: the model's key, or for a look built later its content, so that a name always means one model. */
    private static String fileKey(String key, String json) {
        return LOOK_RUN.get() == null ? Ids.normalizePath(key) : java.util.UUID.nameUUIDFromBytes(json.getBytes(StandardCharsets.UTF_8)).toString().replace("-", "");
    }

    /** The files a look is resolved with: those of the pack it needs, and on top its own. */
    private static final class LookFiles extends java.util.HashMap<String, Supplier<byte[]>> {
        private final transient Map<String, Supplier<byte[]>> under;
        /** While the block's file is read through: gets every file of the pack that was asked for. */
        private final transient Map<String, Supplier<byte[]>> asked;

        LookFiles(Map<String, Supplier<byte[]>> under, Map<String, Supplier<byte[]>> asked) {
            this.under = under;
            this.asked = asked;
        }

        @Override
        public Supplier<byte[]> get(Object key) {
            Supplier<byte[]> own = super.get(key);
            if (own != null) return own;
            Supplier<byte[]> below = under.get(key);
            if (below != null && asked != null) asked.put((String) key, below);
            return below;
        }

        @Override
        public boolean containsKey(Object key) {
            return get(key) != null;
        }
    }

    /**
     * The looks of one block's states beyond its metadata, built when they are asked for. {@link #stateModels} writes a model for every such state,
     * which for a block with many properties is a product of a few parts (thousands of files of a dozen models); here the state's variant is resolved
     * by the very same code when the state is first drawn, so it is the same look. What the pack's atlas needs is known beforehand: the file is
     * read through once for every model and texture it names. Immutable but for the parsed files; any thread may ask.
     */
    public static final class StateLooks {
        /** The model of a look and the model files made for it, by path. */
        public record Look(ResourceLocation model, Map<String, Supplier<byte[]>> files) {}

        private final Block block;
        private final ResourceLocation id;
        private final JsonObject original;
        private final boolean multipart;
        private final Map<IBlockState, legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation> mapped;
        /** Per location name of a state mapper of the mod's own: the state whose variant it is. Null: every state has a name of its own. */
        private final Map<String, IBlockState> first;
        private final ClassLoader loader = Thread.currentThread().getContextClassLoader();
        private final Map<String, java.util.Optional<JsonObject>> json = new java.util.concurrent.ConcurrentHashMap<>();
        private final Map<String, Supplier<byte[]>> files;
        private final Set<String> models = new java.util.TreeSet<>();
        private final Set<String> textures = new java.util.TreeSet<>();
        private boolean gameModels;

        private StateLooks(Block block, ResourceLocation id, JsonObject original, boolean multipart,
                Map<IBlockState, legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation> mapped, Map<String, IBlockState> first,
                Map<String, Supplier<byte[]>> files) {
            this.block = block;
            this.id = id;
            this.original = original;
            this.multipart = multipart;
            this.mapped = mapped;
            this.first = first;
            this.files = files;
        }

        /** Null for a block with a model that only the load of the resources can bake: one of a mod's model loader, or an OBJ file. */
        private static StateLooks of(Block block, ResourceLocation id, JsonObject original, boolean multipart,
                Map<IBlockState, legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation> mapped, List<IBlockState> extra,
                Map<String, Supplier<byte[]>> out) {
            Map<String, IBlockState> first = null;
            if (mapped != null) {
                // a location a state of the metadata also uses is that state's model
                Set<String> held = new java.util.HashSet<>();
                for (var e : mapped.entrySet()) if (e.getValue() != null && StatesBridge1122.metaHolds(e.getKey())) held.add(e.getValue().toString());
                first = new java.util.HashMap<>();
                for (IBlockState state : extra) {
                    var location = mapped.get(state);
                    if (location != null && !held.contains(location.toString())) first.putIfAbsent(location.toString(), state);
                }
            }
            Map<String, Supplier<byte[]>> asked = new java.util.HashMap<>();
            StateLooks looks = new StateLooks(block, id, original, multipart, mapped, first, asked);
            LookRun run = new LookRun(looks.json);
            LookFiles files = new LookFiles(out, asked);
            boolean marker = FORGE_MARKER.get();
            LOOK_RUN.set(run);
            FORGE_MARKER.set(Boolean.TRUE);
            try {
                Set<ResourceLocation> read = new java.util.HashSet<>();
                if (original != null) looks.scan(original, files, read);
                if (mapped != null) {
                    for (var location : new java.util.HashSet<>(mapped.values())) {
                        if (location != null) looks.scanFile(ResourceLocation.fromNamespaceAndPath(UnitIds1122.namespace(location.getNamespace()),
                                Ids.normalizePath(location.getPath())), files, read);
                    }
                }
            } finally {
                LOOK_RUN.remove();
                FORGE_MARKER.set(marker);
            }
            return run.loadOnly ? null : looks;
        }

        private void scanFile(ResourceLocation file, LookFiles files, Set<ResourceLocation> read) {
            if (!read.add(file)) return;
            JsonObject json = readOriginal(file);
            if (json != null) scan(json, files, read);
            else gameModels |= file.getNamespace().equals("minecraft"); // drawn as one of the game's own blocks (vanillaVariant)
        }

        /** Finds every model and texture the file names, wherever it names it: at least all that any state can draw. */
        private void scan(JsonElement e, LookFiles files, Set<ResourceLocation> read) {
            if (e.isJsonArray()) {
                for (JsonElement x : e.getAsJsonArray()) scan(x, files, read);
                return;
            }
            if (!e.isJsonObject()) return;
            for (var entry : e.getAsJsonObject().entrySet()) {
                JsonElement value = entry.getValue();
                switch (entry.getKey()) {
                    case "model", "submodel" -> {
                        if (value.isJsonPrimitive()) model(e.getAsJsonObject(), value.getAsString(), files);
                        else scan(value, files, read);
                    }
                    case "textures" -> {
                        if (value.isJsonObject()) for (var t : value.getAsJsonObject().entrySet()) if (t.getValue().isJsonPrimitive()) texture(lowerRef(t.getValue().getAsString()));
                    }
                    case "custom" -> {
                        if (!value.isJsonObject()) continue;
                        JsonObject custom = value.getAsJsonObject();
                        if (custom.has("fluid")) texture(fluidParticle(custom));
                        // the layers of forge:multi-layer: variants of other files
                        for (String layer : new String[] {"base", "Solid", "Cutout", "Cutout_Mipped", "Translucent"}) {
                            if (!custom.has(layer) || !custom.get(layer).isJsonPrimitive()) continue;
                            String ref = custom.get(layer).getAsString();
                            String file = ref.indexOf('#') < 0 ? ref : ref.substring(0, ref.indexOf('#'));
                            int colon = file.indexOf(':');
                            scanFile(ResourceLocation.fromNamespaceAndPath(colon < 0 ? id.getNamespace() : UnitIds1122.namespace(file.substring(0, colon)),
                                    Ids.normalizePath(colon < 0 ? file : file.substring(colon + 1))), files, read);
                        }
                    }
                    default -> scan(value, files, read);
                }
            }
        }

        private void texture(String name) {
            if (name != null && !name.startsWith("#")) textures.add(name);
        }

        private void model(JsonObject source, String name, LookFiles files) {
            if (name.toLowerCase(java.util.Locale.ROOT).startsWith("forge:")) return;
            JsonObject variant = new JsonObject();
            variant.addProperty("model", name);
            String written = org.kylebeep.legacyconnector.v1_12_2.client.LegacyVariants1122.LEGACY_MODEL;
            if (source.has(written)) variant.add(written, source.get(written));
            JsonObject resolved = plainModels(variant, id, "state_0", files);
            if (resolved == null) {
                variant.addProperty("type", ""); // the variant may have one from another table of the file
                resolved = plainModels(variant, id, "state_0", files);
            }
            if (resolved == null || !resolved.has("model")) return; // a model that is nowhere: no look has it
            String model = resolved.get("model").getAsString();
            if (!models.add(model)) return;
            Chain chain = new Chain();
            chainOf(model, files, chain, 0);
            chain.textures.forEach(this::texture);
            ownsGeometry(model, files); // asks for the parents of the game too, which the pack may have a file of
            gameModels |= model.startsWith("minecraft:");
        }

        public ResourceLocation id() {
            return id;
        }

        /** The models the block's file names, in the pack or the game. */
        public Set<String> models() {
            return models;
        }

        /** Every texture a look may show, by name; those of the game's own models are not among them ({@link #gameModels}). */
        public Set<String> textures() {
            return textures;
        }

        public boolean gameModels() {
            return gameModels;
        }

        /**
         * The model of a state as 1.12 had it, or null when the state is drawn by the model of its metadata: one the metadata holds, one that shares its
         * location, and one whose variant does not resolve.
         */
        public Look look(IBlockState asked) {
            IBlockState state = StatesBridge1122.canonical(asked);
            if (state == null || StatesBridge1122.metaHolds(state)) return null;
            if (first != null) {
                var location = mapped.get(state);
                state = location == null ? null : first.get(location.toString());
                if (state == null) return null;
            }
            Thread thread = Thread.currentThread();
            ClassLoader before = thread.getContextClassLoader();
            LookRun outer = LOOK_RUN.get();
            boolean marker = FORGE_MARKER.get();
            thread.setContextClassLoader(loader);
            LOOK_RUN.set(new LookRun(json));
            FORGE_MARKER.set(original != null && original.has("forge_marker"));
            try {
                LookFiles out = new LookFiles(files, null);
                Res r = multipart ? resolveMultipart(original, id, state, "state_0", out)
                        : resolveState(original, id, state, mapped == null ? null : mapped.get(state), "state_0", out);
                if (r.fallback != null) return null;
                ResourceLocation model = stateModelFile(id, "state_0", drawnModels(block, id, state, r, out), out);
                return model == null ? null : new Look(model, out);
            } finally {
                FORGE_MARKER.set(marker);
                if (outer == null) LOOK_RUN.remove();
                else LOOK_RUN.set(outer);
                thread.setContextClassLoader(before);
            }
        }
    }

    /** All that a state's variant draws, each with the state's render type. */
    private static List<JsonElement> drawnModels(Block block, ResourceLocation id, IBlockState state, Res r, Map<String, Supplier<byte[]>> out) {
        String renderType = renderTypeOf(block, state, r, out);
        List<JsonElement> all = new ArrayList<>();
        if (r.model != null) all.add(withRenderType(r.model, renderType, id, out));
        for (JsonElement part : r.parts) all.add(withRenderType(part, renderType, id, out));
        if (all.isEmpty() && r.nothing != null) all.add(r.nothing);
        return all;
    }

    /** One model of a state's variant: its model as it is, a wrapper with the rotation, or a composite of the variant and its submodels. */
    static ResourceLocation stateModelFile(ResourceLocation blockId, String key, List<JsonElement> variants, Map<String, Supplier<byte[]>> out) {
        List<JsonObject> pieces = new ArrayList<>();
        for (JsonElement v : variants) {
            JsonObject weighted = weightedStateModel(blockId, v, out);
            if (weighted != null) {
                pieces.add(weighted);
                continue;
            }
            // else one alternative, or alternatives that cannot be told apart: the first
            while (v != null && v.isJsonArray()) v = v.getAsJsonArray().isEmpty() ? null : v.getAsJsonArray().get(0);
            if (v != null && v.isJsonObject() && v.getAsJsonObject().has("model") && v.getAsJsonObject().get("model").isJsonPrimitive()) pieces.add(v.getAsJsonObject());
        }
        if (pieces.isEmpty()) return null;
        String first = pieces.get(0).get("model").getAsString();
        if (pieces.size() == 1 && rotationOf(pieces.get(0)) == null) return ResourceLocation.tryParse(first);
        JsonObject file;
        if (pieces.size() == 1) {
            file = rotated(pieces.get(0));
        } else {
            file = new JsonObject();
            file.addProperty("parent", first); // the particle texture and the item transforms
            file.addProperty("transform", "identity"); // the first piece's own root transform is not the other pieces'
            file.addProperty("loader", "neoforge:composite");
            JsonObject children = new JsonObject();
            for (int i = 0; i < pieces.size(); i++) {
                JsonObject child = rotated(pieces.get(i));
                if (pieces.get(i).has(PIECE_RENDER_TYPE)) child.add("render_type", pieces.get(i).get(PIECE_RENDER_TYPE));
                children.add("part" + i, child);
            }
            file.add("children", children);
        }
        String json = GSON.toJson(file);
        String path = "block/lc1122/state/" + blockId.getPath() + "_" + fileKey(key, json);
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        out.put("assets/" + blockId.getNamespace() + "/models/" + path + ".json", () -> bytes);
        return ResourceLocation.fromNamespaceAndPath(blockId.getNamespace(), path);
    }

    /**
     * The weighted alternatives of a state's variant as one model that picks by position (WeightedVariants1122), as a variant that names it; null
     * when the variant has no choice. The files are named after their content, so the many states of a block share the alternatives they have in common.
     */
    private static JsonObject weightedStateModel(ResourceLocation blockId, JsonElement variant, Map<String, Supplier<byte[]>> out) {
        if (variant == null || !variant.isJsonArray() || variant.getAsJsonArray().size() < 2) return null;
        JsonArray models = new JsonArray();
        java.util.Set<String> distinct = new java.util.HashSet<>();
        for (JsonElement e : variant.getAsJsonArray()) {
            if (!e.isJsonObject() || !e.getAsJsonObject().has("model") || !e.getAsJsonObject().get("model").isJsonPrimitive()) continue;
            JsonObject alternative = e.getAsJsonObject();
            // a piece of one layer takes its render type from the composite it is a child of, which only one model can
            if (alternative.has(PIECE_RENDER_TYPE)) return null;
            String model = rotationOf(alternative) == null ? alternative.get("model").getAsString() : contentModel(blockId, rotated(alternative), out);
            if (ResourceLocation.tryParse(model) == null) continue;
            distinct.add(model);
            JsonObject entry = new JsonObject();
            entry.addProperty("model", model);
            if (alternative.has("weight")) entry.add("weight", alternative.get("weight"));
            models.add(entry);
        }
        if (distinct.size() < 2) return null;
        JsonObject file = new JsonObject();
        file.add("parent", models.get(0).getAsJsonObject().get("model")); // the item transforms
        file.addProperty("loader", "legacyconnector:weighted1122");
        file.add("models", models);
        JsonObject named = new JsonObject();
        named.addProperty("model", contentModel(blockId, file, out));
        return named;
    }

    /** Writes a model file named after its content and answers its name. */
    private static String contentModel(ResourceLocation blockId, JsonObject file, Map<String, Supplier<byte[]>> out) {
        byte[] bytes = GSON.toJson(file).getBytes(StandardCharsets.UTF_8);
        String path = "block/lc1122/state/" + blockId.getPath() + "_" + java.util.UUID.nameUUIDFromBytes(bytes).toString().replace("-", "");
        out.put("assets/" + blockId.getNamespace() + "/models/" + path + ".json", () -> bytes);
        return blockId.getNamespace() + ":" + path;
    }

    /**
     * A model drawing the variant's model turned as a blockstate variant turns it: x/y as BlockModelRotation and, unlike a root transform,
     * uvlock (stairs corners, logs; see VariantModel1122). Only the client bakes models, so the server never reads the loader name.
     */
    private static JsonObject rotated(JsonObject variant) {
        int x = variant.has("x") && variant.get("x").isJsonPrimitive() ? variant.get("x").getAsInt() : 0;
        int y = variant.has("y") && variant.get("y").isJsonPrimitive() ? variant.get("y").getAsInt() : 0;
        if (x % 90 == 0 && y % 90 == 0) {
            JsonObject model = new JsonObject();
            model.addProperty("loader", "legacyconnector:variant1122");
            model.addProperty("model", variant.get("model").getAsString());
            if (x != 0) model.addProperty("x", x);
            if (y != 0) model.addProperty("y", y);
            if (variant.has("uvlock")) model.add("uvlock", variant.get("uvlock"));
            return model;
        }
        return transformed(variant);
    }

    /** A model with the variant's model as parent and its x/y rotation as root transform (a blockstate turns the model as BlockModelRotation does). */
    private static JsonObject transformed(JsonObject variant) {
        JsonObject model = new JsonObject();
        model.addProperty("parent", variant.get("model").getAsString());
        JsonArray rotation = rotationOf(variant);
        if (rotation != null) {
            JsonObject transform = new JsonObject();
            transform.addProperty("origin", "center");
            transform.add("rotation", rotation);
            model.add("transform", transform);
        }
        return model;
    }

    /** The rotation of a variant as NeoForge's transform rotation (BlockModelRotation: y then x, both negated), or null for none. */
    private static JsonArray rotationOf(JsonObject variant) {
        int x = variant.has("x") && variant.get("x").isJsonPrimitive() ? variant.get("x").getAsInt() : 0;
        int y = variant.has("y") && variant.get("y").isJsonPrimitive() ? variant.get("y").getAsInt() : 0;
        if (x == 0 && y == 0) return null;
        JsonArray rotation = new JsonArray();
        if (y != 0) {
            JsonObject r = new JsonObject();
            r.addProperty("y", -y);
            rotation.add(r);
        }
        if (x != 0) {
            JsonObject r = new JsonObject();
            r.addProperty("x", -x);
            rotation.add(r);
        }
        return rotation;
    }

    private static String modelOf(JsonElement variant) {
        while (variant != null && variant.isJsonArray() && variant.getAsJsonArray().size() > 0) variant = variant.getAsJsonArray().get(0);
        return variant != null && variant.isJsonObject() && variant.getAsJsonObject().has("model") ? variant.getAsJsonObject().get("model").getAsString() : null;
    }

    private static int agreement(IBlockState a, IBlockState def) {
        int n = 0;
        for (Map.Entry<IProperty<?>, Comparable<?>> e : a.getProperties().entrySet()) {
            if (e.getValue().equals(def.getProperties().get(e.getKey()))) n++;
        }
        return n;
    }

    private static TreeMap<String, String> propsOf(IBlockState state) {
        TreeMap<String, String> props = new TreeMap<>();
        for (Map.Entry<IProperty<?>, Comparable<?>> e : state.getProperties().entrySet()) {
            props.put(e.getKey().getName(), nameOf(e.getKey(), e.getValue()));
        }
        return props;
    }

    private static String keyOf(Map<String, String> props) {
        StringBuilder key = new StringBuilder();
        for (var e : props.entrySet()) {
            if (key.length() > 0) key.append(',');
            key.append(e.getKey()).append('=').append(e.getValue());
        }
        return key.length() == 0 ? "normal" : key.toString();
    }

    private static Res resolveState(JsonObject original, ResourceLocation id, IBlockState state,
            legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation mapped, String key, Map<String, Supplier<byte[]>> out) {
        TreeMap<String, String> props = propsOf(state);
        String exact = keyOf(props);
        Acc acc = original == null ? null : merge(original, props, List.of(exact));
        String reason = original == null ? "no blockstate file" : null;
        Boolean markerOverride = null;
        ResourceLocation mappedTo = mapped == null ? null
                : ResourceLocation.fromNamespaceAndPath(UnitIds1122.namespace(mapped.getNamespace()), Ids.normalizePath(mapped.getPath()));
        // a mapper naming another blockstate file than the block's own decides the model (Forge looked up only the mapper's location)
        boolean otherFile = mappedTo != null && !mappedTo.equals(id) && readOriginal(mappedTo) != null;
        // the mapper names a variant of the block's own file that the state's property keys do not reach (Chisel: files keyed by the variation's name,
        // the defaults alone would draw a bare cube_all)
        boolean mappedVariant = mapped != null && !otherFile && original != null && original.has("variants") && original.get("variants").isJsonObject()
                && original.getAsJsonObject("variants").has(mapped.getVariant()) && !original.getAsJsonObject("variants").has(exact);
        if ((!usable(acc) || otherFile || mappedVariant) && mapped != null) {
            // a block whose states are mapped in code (ModelLoader.setCustomStateMapper): the mapper names the blockstate file and variant
            ResourceLocation file = mappedTo;
            JsonObject mappedFile = readOriginal(file);
            Acc vanilla = mappedFile != null ? null : vanillaVariant(file, mapped.getVariant());
            if (vanilla != null) {
                acc = vanilla;
            } else if (mappedFile != null) {
                // Forge looked the variant up by the mapper's variant string ("type=plastic" for a block whose state has no such property)
                TreeMap<String, String> viaProps = viaMapper(props, mapped);
                if (onlyParts(mappedFile)) {
                    // the mapper's file is multipart (Immersive Engineering's fences: wooden_decoration_fence.json): Forge evaluated its parts with the
                    // mapper's properties. Looked up as variants, nothing matched, so the connection states got no models of their own and drew
                    // the bare post while the collision boxes reached the neighbours.
                    boolean before = FORGE_MARKER.get();
                    FORGE_MARKER.set(mappedFile.has("forge_marker"));
                    try {
                        Res parts = resolveMultipart(mappedFile, id, viaProps, key, out);
                        if (!parts.empty || parts.nothing != null) return parts;
                    } finally {
                        FORGE_MARKER.set(before);
                    }
                }
                Acc viaMapper = merge(mappedFile, viaProps, List.of(mapped.getVariant(), exact));
                // one of the game's own blocks: the file found is the running game's, which may not know the 1.12.2 variant (the lever's "facing=up_z")
                Acc own = usable(viaMapper) ? null : vanillaVariant(file, mapped.getVariant());
                if (own != null) {
                    acc = own;
                } else if (usable(viaMapper) || acc == null) {
                    acc = viaMapper;
                    // the textures of the variant come from the mapper's file: whether they apply depends on that file's marker, not the block's own
                    markerOverride = mappedFile.has("forge_marker");
                }
            } else {
                reason = "state mapper file " + file + " not found";
            }
        }
        if (markerOverride == null) return finish(acc, id, key, reason, out);
        boolean before = FORGE_MARKER.get();
        FORGE_MARKER.set(markerOverride);
        try {
            return finish(acc, id, key, reason, out);
        } finally {
            FORGE_MARKER.set(before);
        }
    }

    /**
     * The models of one of the game's own blocks that a state mapper names by 1.12.2's location ("minecraft:leaves#...,variant=oak"; a mod
     * drawing its block as the vanilla one): the variant as that block's state, then the running game's blockstate file of it.
     */
    private static Acc vanillaVariant(ResourceLocation file, String variant) {
        if (!file.getNamespace().equals("minecraft")) return null;
        try {
            net.minecraft.world.level.block.state.BlockState modern = flattened(file, variant);
            var legacy = modern != null ? null : org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.BLOCKS
                    .find(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("minecraft", file.getPath()));
            if (legacy != null) {
                IBlockState state = legacy.getDefaultState();
                for (String part : variant.split(",")) {
                    int eq = part.indexOf('=');
                    if (eq > 0) state = withNamed(state, part.substring(0, eq), part.substring(eq + 1));
                }
                modern = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toModern(state);
            }
            if (modern == null || modern.isAir()) {
                modern = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(file).map(net.minecraft.world.level.block.Block::defaultBlockState).orElse(null);
            }
            if (modern == null || modern.isAir()) return null;
            var id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(modern.getBlock());
            JsonObject json;
            try (var in = net.minecraft.world.level.block.Block.class.getResourceAsStream("/assets/" + id.getNamespace() + "/blockstates/" + id.getPath() + ".json")) {
                if (in == null) return null; // a dedicated server has no client assets
                json = GSON.fromJson(new String(in.readAllBytes(), StandardCharsets.UTF_8), JsonObject.class);
            }
            TreeMap<String, String> props = new TreeMap<>();
            for (var p : modern.getProperties()) props.put(p.getName(), valueName(modern, p));
            Acc acc = new Acc();
            acc.alts.add(new JsonObject());
            if (json.has("variants")) {
                for (var e : json.getAsJsonObject("variants").entrySet()) {
                    if (e.getKey().isEmpty() || subsetMatches(e.getKey(), props)) {
                        apply(acc, e.getValue());
                        break;
                    }
                }
            } else if (json.has("multipart")) {
                for (JsonElement part : json.getAsJsonArray("multipart")) {
                    JsonObject o = part.getAsJsonObject();
                    if (o.has("when") && !whenMatches(o.getAsJsonObject("when"), props)) continue;
                    JsonElement use = o.get("apply");
                    if (use.isJsonArray()) use = use.getAsJsonArray().get(0);
                    acc.subs.add(use.getAsJsonObject().deepCopy());
                }
            }
            return usable(acc) ? acc : null;
        } catch (java.io.IOException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    /**
     * The running game's state of a 1.12.2 state of a vanilla block ("facing=up_z,powered=true" of the lever), from the game's own table for old
     * saves; null when the table has no state with exactly these properties.
     */
    static net.minecraft.world.level.block.state.BlockState flattened(ResourceLocation block, String variant) {
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putString("Name", block.toString());
        var properties = new net.minecraft.nbt.CompoundTag();
        for (String part : variant.split(",")) {
            int eq = part.indexOf('=');
            if (eq > 0) properties.putString(part.substring(0, eq), part.substring(eq + 1));
        }
        if (properties.isEmpty()) return null;
        tag.put("Properties", properties);
        var old = new com.mojang.serialization.Dynamic<net.minecraft.nbt.Tag>(net.minecraft.nbt.NbtOps.INSTANCE, tag);
        var now = net.minecraft.util.datafix.fixes.BlockStateData.upgradeBlockStateTag(old);
        // the table hands back what it does not know
        if (now == old || !(now.getValue() instanceof net.minecraft.nbt.CompoundTag found) || found.equals(tag)) return null;
        var state = net.minecraft.nbt.NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), found);
        return state.isAir() ? null : state;
    }

    /** Whether a blockstate file (null: there is none) names any model at all: in its variants, its parts or Forge's defaults. */
    static boolean namesModel(JsonElement file) {
        if (file == null) return false;
        if (file.isJsonArray()) {
            for (JsonElement e : file.getAsJsonArray()) if (namesModel(e)) return true;
            return false;
        }
        if (!file.isJsonObject()) return false;
        for (var e : file.getAsJsonObject().entrySet()) {
            if (e.getKey().equals("model") && e.getValue().isJsonPrimitive() || namesModel(e.getValue())) return true;
        }
        return false;
    }

    /** Whether the game never draws the block's model (render type INVISIBLE: a tile entity renderer shows the block, or nothing does). */
    static boolean drawnWithoutModel(Block block, IBlockState state) {
        try {
            return state != null && block.getRenderType(state) == legacyconnector.v1_12_2.net.minecraft.util.EnumBlockRenderType.INVISIBLE;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** Whether the game leaves the block to a tile entity renderer or to nobody (every render type but MODEL and LIQUID). */
    static boolean drawnByTileEntity(Block block, IBlockState state) {
        try {
            return state != null && (drawnWithoutModel(block, state)
                    || block.getRenderType(state) == legacyconnector.v1_12_2.net.minecraft.util.EnumBlockRenderType.ENTITYBLOCK_ANIMATED);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    private static <T extends Comparable<T>> String valueName(net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.block.state.properties.Property<T> p) {
        return p.getName(state.getValue(p));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static IBlockState withNamed(IBlockState state, String name, String value) {
        for (Object o : state.getPropertyKeys()) {
            IProperty p = (IProperty) o;
            if (!p.getName().equals(name)) continue;
            com.google.common.base.Optional parsed = p.parseValue(value);
            return parsed.isPresent() ? state.withProperty(p, (Comparable) parsed.get()) : state;
        }
        return state;
    }

    private static boolean usable(Acc acc) {
        return acc != null && (!acc.subs.isEmpty() || (!acc.alts.isEmpty() && acc.alts.get(0).has("model")));
    }

    private static int gcd(int a, int b) {
        return b == 0 ? a : gcd(b, a % b);
    }

    /** The number of models an alternative with submodels stands for: the entries of its (first) list submodel, else one. */
    private static int altSubChoices(JsonObject alt) {
        if (!alt.has(ALT_SUBS)) return 1;
        for (JsonElement e : alt.getAsJsonArray(ALT_SUBS)) if (e.isJsonArray() && e.getAsJsonArray().size() > 1) return Math.min(16, e.getAsJsonArray().size());
        return 1;
    }

    /**
     * One composite model of an alternative and its submodels (choice {@code choice} of the list one), written as a model file: the variant's model
     * and each submodel are children, turned as a blockstate variant turns them. Null when no child resolves.
     */
    private static JsonObject altComposite(JsonObject alt, JsonObject base, ResourceLocation id, String key, int choice, Map<String, Supplier<byte[]>> out) {
        List<JsonElement> pieces = new ArrayList<>();
        pieces.add(base);
        int n = 0;
        for (JsonElement e : alt.getAsJsonArray(ALT_SUBS)) {
            JsonElement pick = e;
            if (e.isJsonArray()) pick = e.getAsJsonArray().isEmpty() ? null : e.getAsJsonArray().get(Math.min(choice, e.getAsJsonArray().size() - 1));
            if (pick == null || !pick.isJsonObject()) continue;
            JsonObject sub = pick.getAsJsonObject().deepCopy();
            if (!sub.has(ITEM_TRANSFORM)) setState(sub, pick.getAsJsonObject()); // an entry of a list still has it as the file does
            sub = ofVariant(alt, sub);
            JsonObject m = sub.has("model") ? blockModels(sub, id, key + "_sub" + n++, out) : null;
            if (m != null) pieces.add(m);
        }
        ResourceLocation file = stateModelFile(id, key, pieces, out);
        if (file == null) return null;
        JsonObject variant = new JsonObject();
        variant.addProperty("model", file.toString());
        if (base.has("uvlock")) variant.add("uvlock", base.get("uvlock"));
        return variant;
    }

    /** Builds the model JSON of a merged variant, or a plain cube when no part of it can be drawn. */
    private static Res finish(Acc acc, ResourceLocation id, String key, String reason, Map<String, Supplier<byte[]>> out) {
        Res r = new Res();
        if (acc == null || acc.alts.isEmpty()) {
            r.fallback = reason != null ? reason : "no variant";
            r.model = fallbackModel(id, null, key, out);
            return r;
        }
        if (acc.alts.size() > 1 && !acc.subs.isEmpty() && acc.alts.stream().allMatch(a -> a.has("model"))
                && acc.alts.stream().map(Assets1122::stateMatrix).distinct().count() > 1) {
            // alternatives turned differently (a random turn): the parts turn with the one that is drawn
            List<JsonObject> parts = acc.subs;
            acc.subs = new ArrayList<>();
            for (JsonObject a : acc.alts) {
                JsonArray own = a.has(ALT_SUBS) ? a.getAsJsonArray(ALT_SUBS) : new JsonArray();
                for (JsonObject part : parts) own.add(part.deepCopy());
                a.add(ALT_SUBS, own);
            }
        }
        JsonArray alts = new JsonArray();
        String why = null;
        int i = 0;
        int resolved = 0;
        // an alternative with submodels of its own becomes one or more composite models (a list submodel: one per entry), so the weights are scaled
        // to the least common multiple of the entry counts
        int common = 1;
        for (JsonObject a : acc.alts) {
            int count = altSubChoices(a);
            if (count > 1) common = Math.min(64, common / gcd(common, count) * count);
        }
        for (JsonObject a : acc.alts) {
            JsonObject forge = a;
            if (a.has("model") && a.get("model").isJsonPrimitive() && a.get("model").getAsString().toLowerCase(java.util.Locale.ROOT).startsWith("forge:")) {
                forge = customLoader(a, id, 0);
                if (forge == null) why = "custom loader " + a.get("model").getAsString();
            }
            JsonObject m = forge == null || !forge.has("model") ? null : blockModels(forge, id, key + (acc.alts.size() > 1 ? "_" + i : ""), out);
            if (m != null && !a.has(ALT_SUBS)) m = withOtherLayers(a, m, id, key + (acc.alts.size() > 1 ? "_" + i : ""), out);
            if (m != null) {
                int count = altSubChoices(a);
                if (a.has(ALT_SUBS) && !a.getAsJsonArray(ALT_SUBS).isEmpty()) {
                    int weight = m.has("weight") && m.get("weight").isJsonPrimitive() ? Math.max(1, m.get("weight").getAsInt()) : 1;
                    int scaled = weight * (common / Math.max(1, Math.min(count, common)));
                    for (int c = 0; c < Math.min(count, common); c++) {
                        JsonObject composite = altComposite(a, m, id, key + (acc.alts.size() > 1 ? "_" + i : "") + "_c" + c, c, out);
                        if (composite == null) continue;
                        composite.addProperty("weight", scaled);
                        alts.add(composite);
                    }
                } else {
                    if (common > 1) m.addProperty("weight", (m.has("weight") && m.get("weight").isJsonPrimitive() ? Math.max(1, m.get("weight").getAsInt()) : 1) * common);
                    // the Forge "transform" travels with the variant (ignored by the game's blockstate reader) to become the display of the
                    // render-type wrapper model, see withRenderType
                    JsonElement transform = a.get(a.has(ITEM_TRANSFORM) ? ITEM_TRANSFORM : "transform");
                    if (transform != null) {
                        transform = transform.deepCopy();
                        // a base that is in the model itself by now (blockModels) is not part of its views as well
                        if (transform.isJsonObject() && wholeTransform(forge) != null) transform.getAsJsonObject().keySet().removeIf(k -> !isView(k));
                        m.add(ITEM_TRANSFORM, transform);
                    }
                    alts.add(m);
                }
                resolved++;
            } else if (why == null) {
                why = forge != null && forge.has("model") ? "model " + forge.get("model").getAsString() + " not found" : "variant without a model";
            }
            i++;
        }
        for (JsonObject sub : acc.subs) {
            sub = ofVariant(acc.alts.get(0), sub);
            JsonObject m = sub.has("model") ? blockModels(sub, id, key + "_sub" + r.parts.size(), out) : null;
            if (m != null) r.parts.add(m);
        }
        if (resolved == acc.alts.size() && alts.size() > 0) {
            r.model = alts.size() == 1 ? alts.get(0) : alts;
        } else if (!r.parts.isEmpty() && !acc.alts.get(0).has("model")) {
            r.model = null; // only submodels
        } else {
            r.fallback = why != null ? why : reason != null ? reason : "no usable model";
            r.modelless = r.parts.isEmpty() && acc.subs.isEmpty() && acc.alts.stream().noneMatch(a -> a.has("model") || a.has(ALT_SUBS));
            r.model = fallbackModel(id, acc.alts.get(0), key, out);
        }
        String m = modelOf(r.model);
        r.empty = m != null && java.util.regex.Pattern.compile("(^|[/_:])(empty|nothing|air)$").matcher(m).find();
        return r;
    }

    // ------------------------------------------------------------------------------------------------------------------------------
    // Forge blockstate v1: merging

    /**
     * The variant Forge drew a block's item from: "inventory", alone or with properties beside it. A name that only holds the word
     * ("inventory_oak", named by a mod's setCustomModelResourceLocation) is a variant like any other.
     */
    static boolean isInventory(String variant) {
        return variant.equals("inventory") || variant.startsWith("inventory,") || variant.contains(",inventory");
    }

    /**
     * The variant of a state as Forge puts it together (ForgeBlockStateV1's Deserializer and Variant.sync): the first one that says something wins, asked in
     * the order the full key, the properties' tables by the properties' names, the defaults. Here the last one applied wins, so they are applied the other
     * way round. (Two leniencies of the layer: "normal" where nothing names the state, and a key of some of the properties, above the tables.)
     */
    private static Acc merge(JsonObject file, Map<String, String> props, List<String> exactKeys) {
        Acc acc = new Acc();
        JsonObject defaults = file.has("defaults") && file.get("defaults").isJsonObject() ? file.getAsJsonObject("defaults") : null;
        JsonObject base = new JsonObject();
        if (defaults != null) mergeInto(base, defaults, acc, true);
        acc.alts.add(base);
        JsonObject variants = file.has("variants") && file.get("variants").isJsonObject() ? file.getAsJsonObject("variants") : null;
        if (variants == null) return acc;
        boolean applied = false;
        String used = null;
        for (String key : exactKeys) {
            if (variants.has(key) && !isInventory(key)) {
                used = key;
                break;
            }
        }
        for (var value : new TreeMap<>(props).descendingMap().entrySet()) {
            String k = value.getKey();
            if (k.equals("normal") || k.equals(used) || isInventory(k) || k.contains("=")) continue;
            if (!variants.has(k) || !variants.get(k).isJsonObject()) continue;
            JsonElement sub = org.kylebeep.legacyconnector.v1_12_2.client.LegacyVariants1122.ofProperty(k, variants.getAsJsonObject(k), props);
            if (sub != null) {
                apply(acc, sub);
                applied = true;
            }
        }
        for (var e : variants.entrySet()) {
            String k = e.getKey();
            if (k.equals(used) || isInventory(k) || !k.contains("=") || !subsetMatches(k, props)) continue;
            apply(acc, e.getValue());
            applied = true;
        }
        if (used != null) {
            apply(acc, variants.get(used));
            applied = true;
        }
        if (!applied && variants.has("normal")) {
            apply(acc, variants.get("normal"));
            applied = true;
        }
        if (!applied) {
            // Forge also took the bare value of a block's only varying property as the variant name ("variants": {"array": ...} for variation=array)
            for (String value : props.values()) {
                if (variants.has(value) && !props.containsKey(value) && !value.equals("normal")) {
                    apply(acc, variants.get(value));
                    break;
                }
            }
        }
        if (!applied && variants.size() == 1) {
            // a file with a single variant of another name (a fluid block's "yellorium"): that is the block's model
            var only = variants.entrySet().iterator().next();
            if (!props.containsKey(only.getKey()) || !only.getValue().isJsonObject() || only.getValue().getAsJsonObject().has("model")) apply(acc, only.getValue());
        }
        return acc;
    }

    /** The merged variant of a state's properties (its first alternative), before its model is looked up. */
    static JsonObject mergedVariant(JsonObject file, Map<String, String> props) {
        return mergedVariant(file, props, List.of());
    }

    static JsonObject mergedVariant(JsonObject file, Map<String, String> props, List<String> exactKeys) {
        return merge(file, props, exactKeys).alts.get(0);
    }

    private static boolean subsetMatches(String key, Map<String, String> props) {
        for (String part : key.split(",")) {
            int eq = part.indexOf('=');
            if (eq < 0) continue;
            if (!part.substring(eq + 1).equals(props.get(part.substring(0, eq)))) return false;
        }
        return true;
    }

    private static void apply(Acc acc, JsonElement over) {
        if (over.isJsonArray()) {
            JsonArray arr = over.getAsJsonArray();
            if (arr.size() == 0) return;
            if (arr.size() == 1) {
                applyObject(acc, arr.get(0));
            } else if (acc.alts.size() == 1) {
                JsonObject base = acc.alts.get(0);
                acc.alts = new ArrayList<>();
                for (JsonElement e : arr) {
                    JsonObject copy = base.deepCopy();
                    if (e.isJsonObject()) mergeInto(copy, e.getAsJsonObject(), acc, false);
                    acc.alts.add(copy);
                }
            } else {
                for (int i = 0; i < acc.alts.size(); i++) {
                    JsonElement e = arr.get(i % arr.size());
                    if (e.isJsonObject()) mergeInto(acc.alts.get(i), e.getAsJsonObject(), acc, false);
                }
            }
        } else {
            applyObject(acc, over);
        }
    }

    private static void applyObject(Acc acc, JsonElement over) {
        if (!over.isJsonObject()) return;
        // the parts are drawn beside whichever alternative is picked: kept once
        for (int i = 0; i < acc.alts.size(); i++) mergeInto(acc.alts.get(i), over.getAsJsonObject(), i == 0 ? acc : new Acc(), true);
    }

    /** Textures and custom data merge, submodels go by the name of their part, every other key replaces; x, y and "transform" are one key (Forge's state). */
    private static void mergeInto(JsonObject into, JsonObject over, Acc acc, boolean collectSubs) {
        JsonElement sm = over.get("submodel");
        if (sm != null && sm.isJsonPrimitive()) {
            // a simple submodel: all the variant says is the submodel's (its turn, its textures), the variant itself says nothing else
            JsonObject entry = new JsonObject();
            for (var e : over.entrySet()) if (!e.getKey().equals("submodel") && !isStateKey(e.getKey())) entry.add(e.getKey(), e.getValue().deepCopy());
            entry.addProperty("model", sm.getAsString());
            entry.addProperty(SIMPLE_SUB, true);
            setState(entry, over);
            if (collectSubs) {
                acc.subs.add(entry);
            } else {
                JsonArray own = into.has(ALT_SUBS) ? into.getAsJsonArray(ALT_SUBS) : new JsonArray();
                own.add(entry);
                into.add(ALT_SUBS, own);
            }
            return;
        }
        if (sm != null && sm.isJsonObject()) {
            // a weighted alternative's own submodels (a list is a random pick among its entries) are drawn with that alternative only
            JsonArray own = into.has(ALT_SUBS) ? into.getAsJsonArray(ALT_SUBS) : new JsonArray();
            for (var e : sm.getAsJsonObject().entrySet()) {
                JsonElement part = e.getValue();
                for (int i = own.size() - 1; i >= 0; i--) if (isPart(own.get(i), e.getKey())) own.remove(i);
                if (collectSubs) acc.subs.removeIf(sub -> isPart(sub, e.getKey()));
                if (collectSubs && !part.isJsonArray()) {
                    if (!part.isJsonObject()) continue; // null: the part the defaults have is left out
                    JsonObject entry = part.getAsJsonObject().deepCopy();
                    setState(entry, part.getAsJsonObject());
                    entry.addProperty(PART, e.getKey());
                    acc.subs.add(entry);
                } else if (part.isJsonObject()) {
                    JsonObject entry = part.getAsJsonObject().deepCopy();
                    setState(entry, part.getAsJsonObject());
                    entry.addProperty(PART, e.getKey());
                    own.add(entry);
                } else if (part.isJsonArray()) {
                    // a list: one of its entries at random, which only a composite model of the whole variant can say
                    JsonArray entries = part.deepCopy().getAsJsonArray();
                    for (JsonElement entry : entries) if (entry.isJsonObject()) entry.getAsJsonObject().addProperty(PART, e.getKey());
                    own.add(entries);
                }
            }
            if (own.size() > 0) into.add(ALT_SUBS, own);
            else into.remove(ALT_SUBS);
        }
        setState(into, over);
        for (var e : over.entrySet()) {
            String k = e.getKey();
            JsonElement v = e.getValue();
            if (k.equals("submodel") || isStateKey(k)) continue;
            switch (k) {
                case "textures", "custom" -> {
                    if (!v.isJsonObject()) break;
                    JsonObject target = into.has(k) && into.get(k).isJsonObject() ? into.getAsJsonObject(k) : new JsonObject();
                    for (var t : v.getAsJsonObject().entrySet()) target.add(t.getKey(), t.getValue());
                    into.add(k, target);
                }
                default -> into.add(k, v.deepCopy());
            }
        }
    }

    private static boolean isPart(JsonElement sub, String name) {
        if (sub.isJsonArray()) return !sub.getAsJsonArray().isEmpty() && isPart(sub.getAsJsonArray().get(0), name);
        return sub.isJsonObject() && sub.getAsJsonObject().has(PART) && sub.getAsJsonObject().get(PART).getAsString().equals(name);
    }

    private static boolean isStateKey(String key) {
        return key.equals("x") || key.equals("y") || key.equals("transform");
    }

    /**
     * The state (Forge's word for how a model is turned and moved) {@code from} names, in place of the one {@code into} has: turns never add up. A
     * "transform" beside x and y replaces them. It is kept whole under {@link #ITEM_TRANSFORM}, and as x/y where vanilla's variant can say it.
     */
    private static void setState(JsonObject into, JsonObject from) {
        if (!from.has("x") && !from.has("y") && !from.has("transform")) return;
        for (String key : new String[] {"x", "y", "transform", ITEM_TRANSFORM}) into.remove(key);
        if (from.has("transform") && !from.get("transform").isJsonNull()) {
            JsonObject only = new JsonObject();
            only.add("transform", from.get("transform").deepCopy());
            copyRotation(into, only);
            into.add(ITEM_TRANSFORM, only.get("transform"));
        } else {
            copyRotation(into, from);
        }
    }

    /**
     * A submodel with what Forge gives it of the variant {@code base} it belongs to: the textures it does not name itself (RS' cable extensions use the
     * file's "cable" and "border"), the variant's turn, and for a simple submodel also the custom data (an OBJ model's flip-v) and uvlock.
     */
    private static JsonObject ofVariant(JsonObject base, JsonObject sub) {
        JsonObject out = sub.deepCopy();
        boolean simple = out.remove(SIMPLE_SUB) != null;
        out.remove(PART);
        for (String key : simple ? new String[] {"textures", "custom"} : new String[] {"textures"}) {
            if (!base.has(key) || !base.get(key).isJsonObject()) continue;
            JsonObject all = base.getAsJsonObject(key).deepCopy();
            if (out.has(key) && out.get(key).isJsonObject()) for (var t : out.getAsJsonObject(key).entrySet()) all.add(t.getKey(), t.getValue());
            out.add(key, all);
        }
        if (simple && base.has("uvlock") && !out.has("uvlock")) out.add("uvlock", base.get("uvlock"));
        turnWith(base, out);
        return out;
    }

    /** Turns a part with its variant: first its own turn, then the variant's (Forge bakes it with ModelStateComposition(variant, part)). */
    private static void turnWith(JsonObject variant, JsonObject part) {
        org.joml.Matrix4f identity = new org.joml.Matrix4f(), first = stateMatrix(part), then = stateMatrix(variant);
        if (then.equals(identity, 1.0E-5F)) return;
        for (String key : new String[] {"x", "y", "transform", ITEM_TRANSFORM}) part.remove(key);
        if (first.equals(identity, 1.0E-5F)) {
            JsonObject whole = wholeTransform(variant);
            if (whole != null) part.add(ITEM_TRANSFORM, whole.deepCopy());
            for (String axis : new String[] {"x", "y"}) if (variant.has(axis)) part.add(axis, variant.get(axis));
            return;
        }
        org.joml.Matrix4f both = then.mul(first, new org.joml.Matrix4f());
        for (int x = 0; x < 360; x += 90) for (int y = 0; y < 360; y += 90) {
            // as x/y where a vanilla variant can say it: uvlock and hidden faces follow such a turn
            if (!both.equals(turn(x, y), 1.0E-4F)) continue;
            if (x != 0) part.addProperty("x", x);
            if (y != 0) part.addProperty("y", y);
            return;
        }
        JsonArray rows = new JsonArray();
        for (int row = 0; row < 3; row++) {
            JsonArray cells = new JsonArray();
            for (int column = 0; column < 4; column++) cells.add(both.get(column, row));
            rows.add(cells);
        }
        JsonObject whole = new JsonObject();
        whole.add("matrix", rows);
        part.add(ITEM_TRANSFORM, whole);
    }

    /** How a variant or part is turned and moved, about the block centre. */
    private static org.joml.Matrix4f stateMatrix(JsonObject of) {
        JsonObject whole = wholeTransform(of);
        if (whole != null) return trsr(whole);
        return turn(of.has("x") && of.get("x").isJsonPrimitive() ? of.get("x").getAsInt() : 0, of.has("y") && of.get("y").isJsonPrimitive() ? of.get("y").getAsInt() : 0);
    }

    /** The turn of a vanilla variant's x and y (BlockModelRotation: y, then x, both negated). */
    private static org.joml.Matrix4f turn(int x, int y) {
        return new org.joml.Matrix4f().rotateY((float) Math.toRadians(-y)).rotateX((float) Math.toRadians(-x));
    }

    /** The submodels of a state's variant, each as {@link #ofVariant} (for tests). */
    static List<JsonObject> mergedSubmodels(JsonObject file, Map<String, String> props, List<String> exactKeys) {
        Acc acc = merge(file, props, exactKeys);
        List<JsonObject> out = new ArrayList<>();
        for (JsonObject sub : acc.subs) out.add(ofVariant(acc.alts.get(0), sub));
        if (acc.alts.get(0).has(ALT_SUBS)) for (JsonElement e : acc.alts.get(0).getAsJsonArray(ALT_SUBS)) {
            for (JsonElement one : e.isJsonArray() ? e.getAsJsonArray() : List.of(e)) out.add(ofVariant(acc.alts.get(0), one.getAsJsonObject()));
        }
        return out;
    }

    /** Marks a simple submodel ({@code "submodel": "model"}). */
    private static final String SIMPLE_SUB = "mcc$simple";

    /** The name of the part a submodel is. */
    private static final String PART = "mcc$part";

    /** The submodels of one weighted alternative, while the variant is merged (objects, or arrays of the objects one is picked from). */
    private static final String ALT_SUBS = "mcc$subs";

    /** The Forge transform of a merged variant, for its item model only (no block variant key). */
    public static final String ITEM_TRANSFORM = "mcc$transform";

    /**
     * A merged variant as Forge's variant loader handed it to a mod's own model loader: with the transform the variant itself names in place of
     * the defaults' one, whole (Immersive Engineering's connectors turn about z, which vanilla's x/y rotation cannot say), and without the x/y
     * rotation that was made of it for json models, which would turn the model a second time.
     */
    static JsonObject loaderSource(JsonObject merged) {
        JsonObject source = merged.deepCopy();
        if (!source.has(ITEM_TRANSFORM)) return source;
        JsonObject own = new JsonObject();
        own.add("transform", source.remove(ITEM_TRANSFORM));
        source.add("transform", own.get("transform"));
        JsonObject turned = new JsonObject();
        copyRotation(turned, own);
        for (var axis : turned.entrySet()) {
            addAngle(source, axis.getKey(), -axis.getValue().getAsInt());
            if (source.get(axis.getKey()).getAsInt() == 0) source.remove(axis.getKey());
        }
        return source;
    }

    private static void addAngle(JsonObject into, String axis, int angle) {
        int sum = (into.has(axis) ? into.get(axis).getAsInt() : 0) + angle;
        into.addProperty(axis, sum);
    }

    /**
     * The x/y rotation of a variant as vanilla names it: its own "x"/"y", or a Forge transform {@code {"rotation": {"y": 90}}} (counter-clockwise
     * about either axis, while ModelRotation turns by the negated angles, so vanilla's x and y are its negatives).
     */
    private static void copyRotation(JsonObject to, JsonObject from) {
        int x = from.has("x") && from.get("x").isJsonPrimitive() ? from.get("x").getAsInt() : 0;
        int y = from.has("y") && from.get("y").isJsonPrimitive() ? from.get("y").getAsInt() : 0;
        if (from.has("transform") && from.get("transform").isJsonObject() && from.getAsJsonObject("transform").has("rotation")
                && from.getAsJsonObject("transform").get("rotation").isJsonObject()) {
            JsonObject rot = from.getAsJsonObject("transform").getAsJsonObject("rotation");
            if (rot.has("x") && rot.get("x").isJsonPrimitive()) x -= (int) Math.round(rot.get("x").getAsDouble());
            if (rot.has("y") && rot.get("y").isJsonPrimitive()) y -= (int) Math.round(rot.get("y").getAsDouble());
        }
        if (x != 0) to.addProperty("x", x);
        if (y != 0) to.addProperty("y", y);
    }

    // ------------------------------------------------------------------------------------------------------------------------------
    // custom loaders and multipart

    /** "forge:multi-layer" names the variant ("mod:file#variant") that its solid layer draws; "forge:fluid" is a water-like cube. */
    /** The still texture of the fluid {@code forge:fluid} names in its custom data ({@code "fluid": "name"}), water's when unknown. */
    private static String fluidParticle(JsonObject custom) {
        try {
            if (custom.has("fluid") && custom.get("fluid").isJsonPrimitive()) {
                var fluid = legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidRegistry.getFluid(custom.get("fluid").getAsString().replace("\"", ""));
                if (fluid != null && fluid.getStill() != null) {
                    return org.kylebeep.legacyconnector.v1_12_2.client.Sprites1122.modernName(fluid.getStill().toString()).toString();
                }
            }
        } catch (RuntimeException | LinkageError e) {
            // falls back to water's texture
        }
        return "minecraft:block/water_still";
    }

    /** The render type (as a model's {@code render_type}) of a Forge multi-layer layer name; null for the solid ones. */
    private static String layerRenderType(String layer) {
        return switch (layer) {
            case "Translucent" -> "minecraft:translucent";
            case "Cutout" -> "minecraft:cutout";
            case "Cutout_Mipped" -> "minecraft:cutout_mipped";
            default -> null;
        };
    }

    /** Marks a composite piece with the render type its layer draws in (see stateModelFile). */
    private static final String PIECE_RENDER_TYPE = "mcc$render";

    /**
     * A {@code forge:multi-layer} variant drew every layer in its own render layer in 1.12 (The Betweenlands' beam lens: a solid frame and a
     * translucent crystal); {@link #customLoader} takes the first layer only. The first layer's model {@code m} and the models (and submodels)
     * of the other distinct layers become one composite model whose children carry the render type of their layer. {@code m} itself when the
     * variant has no other layer.
     */
    private static JsonObject withOtherLayers(JsonObject a, JsonObject m, ResourceLocation id, String key, Map<String, Supplier<byte[]>> out) {
        if (!a.has("model") || !a.get("model").isJsonPrimitive() || !a.get("model").getAsString().equalsIgnoreCase("forge:multi-layer")) return m;
        JsonObject custom = a.has("custom") && a.get("custom").isJsonObject() ? a.getAsJsonObject("custom") : null;
        if (custom == null) return m;
        List<JsonElement> pieces = new ArrayList<>();
        pieces.add(m);
        java.util.Set<String> seen = new java.util.HashSet<>();
        boolean first = true;
        for (String layer : new String[] {"base", "Solid", "Cutout", "Cutout_Mipped", "Translucent"}) {
            if (!custom.has(layer) || !custom.get(layer).isJsonPrimitive()) continue;
            String ref = custom.get(layer).getAsString();
            if (!seen.add(ref)) continue;
            if (first) {
                first = false; // the layer customLoader took (the first one that names a variant)
                continue;
            }
            int hash = ref.indexOf('#');
            String file = hash < 0 ? ref : ref.substring(0, hash);
            String variant = hash < 0 ? "normal" : ref.substring(hash + 1);
            int colon = file.indexOf(':');
            ResourceLocation rl = ResourceLocation.fromNamespaceAndPath(colon < 0 ? id.getNamespace() : UnitIds1122.namespace(file.substring(0, colon)),
                    Ids.normalizePath(colon < 0 ? file : file.substring(colon + 1)));
            JsonObject other = readOriginal(rl);
            if (other == null) continue;
            Acc layerAcc = merge(other, new TreeMap<>(), List.of(variant));
            List<JsonObject> models = new ArrayList<>();
            if (!layerAcc.alts.isEmpty() && layerAcc.alts.get(0).has("model")
                    && !layerAcc.alts.get(0).get("model").getAsString().toLowerCase(java.util.Locale.ROOT).startsWith("forge:")) {
                models.add(layerAcc.alts.get(0).deepCopy());
            }
            JsonObject own = layerAcc.alts.isEmpty() ? new JsonObject() : layerAcc.alts.get(0);
            for (JsonObject sub : layerAcc.subs) models.add(ofVariant(own, sub));
            int n = 0;
            for (JsonObject piece : models) {
                // the state's rotation (facing) turns every layer
                for (String axis : new String[] {"x", "y"}) {
                    if (a.has(axis)) addAngle(piece, axis, a.get(axis).getAsInt());
                }
                JsonObject rot = new JsonObject();
                copyRotation(rot, a);
                for (var r : rot.entrySet()) if (!a.has(r.getKey())) addAngle(piece, r.getKey(), r.getValue().getAsInt());
                if (a.has(ITEM_TRANSFORM) && !piece.has(ITEM_TRANSFORM) && !piece.has("transform")) piece.add(ITEM_TRANSFORM, a.get(ITEM_TRANSFORM).deepCopy());
                JsonObject resolved = piece.has("model") ? blockModels(piece, id, key + "_L" + layer + n++, out) : null;
                if (resolved == null || !resolved.has("model")) continue;
                String type = layerRenderType(layer);
                if (type != null) resolved.addProperty(PIECE_RENDER_TYPE, type);
                pieces.add(resolved);
            }
        }
        if (pieces.size() < 2) return m;
        ResourceLocation file = stateModelFile(id, key + "_layers", pieces, out);
        if (file == null) return m;
        JsonObject combined = new JsonObject();
        combined.addProperty("model", file.toString());
        if (m.has("weight")) combined.add("weight", m.get("weight"));
        return combined;
    }

    private static JsonObject customLoader(JsonObject a, ResourceLocation id, int depth) {
        String model = a.get("model").getAsString().toLowerCase(java.util.Locale.ROOT);
        JsonObject custom = a.has("custom") && a.get("custom").isJsonObject() ? a.getAsJsonObject("custom") : new JsonObject();
        if (model.equals("forge:fluid")) {
            // the fluid renderer draws the fluid (surface, sides, level); the block model only gives the particle, as Forge's ModelFluid baked
            // no faces of the block either. A cube here drew a flat face over every side the fluid renderer left open (steps in a pool).
            JsonObject m = new JsonObject();
            m.addProperty("model", "minecraft:block"); // blockModels puts the block/ folder in front: block/block has no elements
            JsonObject textures = new JsonObject();
            textures.addProperty("particle", fluidParticle(custom));
            m.add("textures", textures);
            return m;
        }
        if (depth > 3 || !model.equals("forge:multi-layer")) return null;
        for (String layer : new String[] {"base", "Solid", "Cutout", "Cutout_Mipped", "Translucent"}) {
            if (!custom.has(layer) || !custom.get(layer).isJsonPrimitive()) continue;
            String ref = custom.get(layer).getAsString();
            int hash = ref.indexOf('#');
            String file = hash < 0 ? ref : ref.substring(0, hash);
            String variant = hash < 0 ? "normal" : ref.substring(hash + 1);
            int colon = file.indexOf(':');
            ResourceLocation rl = ResourceLocation.fromNamespaceAndPath(colon < 0 ? id.getNamespace() : UnitIds1122.namespace(file.substring(0, colon)),
                    Ids.normalizePath(colon < 0 ? file : file.substring(colon + 1)));
            JsonObject other = readOriginal(rl);
            if (other == null) continue;
            Acc acc = merge(other, new TreeMap<>(), List.of(variant));
            if (acc.alts.isEmpty() || !acc.alts.get(0).has("model")) continue;
            JsonObject b = acc.alts.get(0);
            if (b.get("model").getAsString().toLowerCase(java.util.Locale.ROOT).startsWith("forge:")) {
                b = customLoader(b, id, depth + 1);
                if (b == null) continue;
            }
            // the rotation chosen by the state (facing) turns the layer's model
            for (String axis : new String[] {"x", "y"}) {
                if (a.has(axis)) addAngle(b, axis, a.get(axis).getAsInt());
            }
            JsonObject rot = new JsonObject();
            copyRotation(rot, a);
            for (var r : rot.entrySet()) if (!a.has(r.getKey())) addAngle(b, r.getKey(), r.getValue().getAsInt());
            if (a.has(ITEM_TRANSFORM) && !b.has(ITEM_TRANSFORM) && !b.has("transform")) b.add(ITEM_TRANSFORM, a.get(ITEM_TRANSFORM).deepCopy());
            return b;
        }
        return null;
    }

    private static Res resolveMultipart(JsonObject original, ResourceLocation id, IBlockState state, String key, Map<String, Supplier<byte[]>> out) {
        return resolveMultipart(original, id, propsOf(state), key, out);
    }

    private static Res resolveMultipart(JsonObject original, ResourceLocation id, Map<String, String> props, String key, Map<String, Supplier<byte[]>> out) {
        Res r = new Res();
        int n = 0;
        for (JsonElement e : original.getAsJsonArray("multipart")) {
            if (!e.isJsonObject()) continue;
            JsonObject part = e.getAsJsonObject();
            if (part.has("when") && part.get("when").isJsonObject() && !whenMatches(part.getAsJsonObject("when"), props)) continue;
            JsonElement apply = part.get("apply");
            if (apply == null) continue;
            JsonElement resolved;
            if (apply.isJsonArray()) {
                JsonArray arr = new JsonArray();
                for (JsonElement a : apply.getAsJsonArray()) {
                    JsonObject m = a.isJsonObject() ? blockModels(normalizeApply(a.getAsJsonObject()), id, key + "_p" + n, out) : null;
                    if (m != null) arr.add(m);
                }
                resolved = arr.size() == 0 ? null : arr;
            } else {
                resolved = apply.isJsonObject() ? blockModels(normalizeApply(apply.getAsJsonObject()), id, key + "_p" + n, out) : null;
            }
            n++;
            if (resolved == null) {
                r.fallback = "multipart model not found";
                continue;
            }
            r.parts.add(resolved);
        }
        if (r.parts.isEmpty() && r.fallback != null) r.parts.add(fallbackModel(id, null, key, out));
        // no part applies to this state (a wall or fence without connections draws nothing in a connection-keyed file): another state of the
        // metadata, one that draws something, stands for the meta (the wall's post)
        r.empty = r.parts.isEmpty();
        if (r.empty && knowsConditions(original, props)) r.nothing = nothing(original, id, out);
        return r;
    }

    private static boolean onlyParts(JsonObject file) {
        return file != null && file.has("multipart") && file.get("multipart").isJsonArray() && !file.has("variants");
    }

    /** A state's properties with those of the variant its state mapper names. */
    private static TreeMap<String, String> viaMapper(Map<String, String> props,
            legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation mapped) {
        TreeMap<String, String> all = new TreeMap<>(props);
        for (String part : mapped.getVariant().split(",")) {
            int eq = part.indexOf('=');
            if (eq > 0) all.put(part.substring(0, eq), part.substring(eq + 1));
        }
        return all;
    }

    /** What 1.12 drew for a state no part of its multipart file applies to ({@link Res#nothing}); null when one does, or the state has another file. */
    private static JsonElement nothing(JsonObject original, boolean multipart, ResourceLocation id, IBlockState state,
            legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation mapped, Map<String, Supplier<byte[]>> out) {
        JsonObject file = original;
        Map<String, String> props = propsOf(state);
        if (!multipart) {
            if (mapped == null) return null;
            file = readOriginal(ResourceLocation.fromNamespaceAndPath(UnitIds1122.namespace(mapped.getNamespace()), Ids.normalizePath(mapped.getPath())));
            if (!onlyParts(file)) return null;
            props = viaMapper(props, mapped);
        }
        for (JsonElement e : file.getAsJsonArray("multipart")) {
            if (!e.isJsonObject() || !e.getAsJsonObject().has("apply")) continue;
            JsonObject part = e.getAsJsonObject();
            if (!part.has("when") || !part.get("when").isJsonObject() || whenMatches(part.getAsJsonObject("when"), props)) return null;
        }
        return knowsConditions(file, props) ? nothing(file, id, out) : null;
    }

    /** 1.12's multipart model answered an empty list of faces then, and took all else from the model of its first part. */
    private static JsonElement nothing(JsonObject file, ResourceLocation id, Map<String, Supplier<byte[]>> out) {
        JsonObject first = null;
        for (JsonElement e : file.getAsJsonArray("multipart")) {
            JsonElement apply = e.isJsonObject() ? e.getAsJsonObject().get("apply") : null;
            while (apply != null && apply.isJsonArray()) apply = apply.getAsJsonArray().isEmpty() ? null : apply.getAsJsonArray().get(0);
            if (apply == null || !apply.isJsonObject()) continue;
            first = blockModels(normalizeApply(apply.getAsJsonObject()), id, "first_part", out);
            break;
        }
        JsonObject model = new JsonObject();
        if (first != null && first.has("model")) model.add("parent", first.get("model"));
        model.addProperty("loader", "neoforge:composite");
        JsonObject children = new JsonObject();
        children.add("none", new JsonObject()); // the loader wants a child
        model.add("children", children);
        JsonObject variant = new JsonObject();
        variant.addProperty("model", contentModel(id, model, out));
        return variant;
    }

    /** Whether every condition of the file is about a property that is there: 1.12 refused the whole file over one that is not. */
    private static boolean knowsConditions(JsonObject file, Map<String, String> props) {
        for (JsonElement e : file.getAsJsonArray("multipart")) {
            if (e.isJsonObject() && e.getAsJsonObject().get("when") instanceof JsonObject when && !knows(when, props)) return false;
        }
        return true;
    }

    private static boolean knows(JsonObject when, Map<String, String> props) {
        for (var e : when.entrySet()) {
            if (e.getValue() instanceof JsonArray several) {
                for (JsonElement x : several) if (x.isJsonObject() && !knows(x.getAsJsonObject(), props)) return false;
            } else if (!props.containsKey(e.getKey())) {
                return false;
            }
        }
        return true;
    }

    private static JsonObject normalizeApply(JsonObject apply) {
        JsonObject copy = new JsonObject();
        mergeInto(copy, apply, new Acc(), false);
        return copy;
    }

    static boolean whenMatches(JsonObject when, Map<String, String> props) {
        if (when.has("OR") && when.get("OR").isJsonArray()) {
            for (JsonElement e : when.getAsJsonArray("OR")) if (e.isJsonObject() && whenMatches(e.getAsJsonObject(), props)) return true;
            return false;
        }
        if (when.has("AND") && when.get("AND").isJsonArray()) {
            for (JsonElement e : when.getAsJsonArray("AND")) if (e.isJsonObject() && !whenMatches(e.getAsJsonObject(), props)) return false;
            return true;
        }
        for (var e : when.entrySet()) {
            if (!e.getValue().isJsonPrimitive()) return false;
            String have = props.get(e.getKey());
            String wanted = e.getValue().getAsString();
            boolean not = wanted.startsWith("!"); // before all of its values
            if (have == null || Arrays.asList((not ? wanted.substring(1) : wanted).split("\\|")).contains(have) == not) return false;
        }
        return true;
    }

    // ------------------------------------------------------------------------------------------------------------------------------
    // render types: 1.12 alpha-tested every terrain layer (mods picked a layer with canRenderInLayer); a modern model needs a render_type to
    // discard transparent texels, else they draw black on the solid layer

    private static final Map<String, Boolean> TRANSPARENT_TEXTURES = new java.util.concurrent.ConcurrentHashMap<>();

    /** What a model's parent chain tells: its textures, and whether it must be left alone (custom loader, builtin parent, a render type of its own). */
    private static final class Chain {
        final java.util.Set<String> textures = new java.util.LinkedHashSet<>();
        boolean blocked;
        /** Blocked only as a composite of the layer's own whose children have no render type yet: its textures are its children's. */
        boolean composite;
    }

    /** The render type the legacy block asks for in this state ({@code minecraft:cutout}, ...), or null for the solid layer without transparent texels. */
    private static String renderTypeOf(Block block, IBlockState state, Res res, Map<String, Supplier<byte[]>> out) {
        if (state == null) return null;
        if (block instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockRedstoneWire) return "minecraft:cutout";
        boolean solid = false;
        boolean cutout = false;
        boolean mipped = false;
        boolean translucent = false;
        boolean added = false;
        try {
            var layers = legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer.values();
            for (var layer : layers) {
                if (!block.canRenderInLayer(state, layer)) continue;
                // compared, not a switch: a layer a mod adds later is outside the table a switch keeps, which ended the loop and made the block solid
                solid |= layer == legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer.SOLID;
                cutout |= layer == legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer.CUTOUT;
                mipped |= layer == legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer.CUTOUT_MIPPED;
                translucent |= layer == legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer.TRANSLUCENT;
                added |= layer.ordinal() > legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer.TRANSLUCENT.ordinal();
            }
        } catch (RuntimeException | LinkageError e) {
            solid = true; // a layer check that needs a world: the solid default
        }
        if (translucent && !solid && !cutout && !mipped) return "minecraft:translucent";
        if (cutout) return "minecraft:cutout";
        if (mipped) return "minecraft:cutout_mipped";
        if (translucent) return "minecraft:cutout";
        if (added && !solid) return "minecraft:cutout"; // only a mod's own layer: CompiledChunk.mcc$types
        // the solid layer: a texel that is not opaque would draw black, so the model is cut out
        List<JsonElement> all = new ArrayList<>();
        if (res.model != null) all.add(res.model);
        all.addAll(res.parts);
        for (JsonElement e : all) {
            for (String model : modelsOf(e)) {
                Chain chain = new Chain();
                chainOf(model, out, chain, 0);
                if (chain.blocked && !chain.composite) continue;
                for (String texture : chain.textures) if (hasTransparentTexels(texture)) return "minecraft:cutout";
            }
        }
        return null;
    }

    /**
     * Textures named by the models of a blockstate outside the folders the block atlas scans (a 1.12 model may name any texture file,
     * "mod:model/apothecary/side": Forge's ModelLoader stitched whatever the models used). The client adds them to the atlas.
     */
    public static final java.util.Set<String> MODEL_TEXTURES = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static void collectModelTextures(Res res, Map<String, Supplier<byte[]>> out) {
        List<JsonElement> all = new ArrayList<>();
        if (res.model != null) all.add(res.model);
        all.addAll(res.parts);
        for (JsonElement e : all) {
            for (String model : modelsOf(e)) {
                Chain chain = new Chain();
                chainOf(model, out, chain, 0);
                for (String texture : chain.textures) {
                    int colon = texture.indexOf(':');
                    if (gameFolder(texture)) MODEL_TEXTURES.add("minecraft:" + Ids.normalizePath(texture.substring(colon + 1)));
                    if (colon < 0) continue;
                    String path = texture.substring(colon + 1);
                    if (texture.startsWith("minecraft:") || path.startsWith("blocks/") || path.startsWith("items/") || path.startsWith("block/") || path.startsWith("item/")) continue;
                    if (textureExists(texture)) MODEL_TEXTURES.add(texture);
                }
            }
        }
    }

    /** Whether a texture is one of the game's own in a folder the atlas does not scan: the picture of a bed or a shulker ("entity/bed/red"). */
    private static boolean gameFolder(String texture) {
        int colon = texture.indexOf(':');
        if (texture.startsWith("#") || colon >= 0 && !UnitIds1122.namespace(texture.substring(0, colon)).equals("minecraft")) return false;
        String path = Ids.normalizePath(texture.substring(colon + 1));
        return !path.startsWith("block") && !path.startsWith("item") && path.indexOf('/') > 0;
    }

    private static List<String> modelsOf(JsonElement variant) {
        List<String> models = new ArrayList<>();
        if (variant == null) return models;
        if (variant.isJsonArray()) {
            for (JsonElement e : variant.getAsJsonArray()) models.addAll(modelsOf(e));
        } else if (variant.isJsonObject() && variant.getAsJsonObject().has("model") && variant.getAsJsonObject().get("model").isJsonPrimitive()) {
            models.add(variant.getAsJsonObject().get("model").getAsString());
        }
        return models;
    }

    /** A model id as "namespace:path" (path under models/) to its JSON, from this pack or the mods; null when it does not exist. */
    private static JsonObject modelJson(String model, Map<String, Supplier<byte[]>> out) {
        int colon = model.indexOf(':');
        String ns = colon < 0 ? "minecraft" : model.substring(0, colon);
        String file = "assets/" + ns + "/models/" + (colon < 0 ? model : model.substring(colon + 1)) + ".json";
        Supplier<byte[]> generated = out.get(file);
        if (generated != null) {
            try {
                JsonElement root = JsonParser.parseString(new String(generated.get(), StandardCharsets.UTF_8));
                return root.isJsonObject() ? root.getAsJsonObject() : null;
            } catch (RuntimeException e) {
                return null;
            }
        }
        return readJson(file);
    }

    /** The property item models select a per-stack model on: its value is the 1-based position of the model the item's mesh definition returned. */
    public static final ResourceLocation MESH_PROPERTY = ResourceLocation.fromNamespaceAndPath("legacyconnector", "mesh");

    /** The modern model id of a legacy model location: vanilla's 1.12 item models that were renamed map to the new names. */
    public static String itemModelTarget(String namespace, String path) {
        String ns = UnitIds1122.namespace(namespace);
        String p = Ids.normalizePath(path);
        if (ns.equals("minecraft") && p.equals("spawn_egg")) return "minecraft:item/template_spawn_egg";
        return ns + ":item/" + p;
    }

    /**
     * An item whose mod gave it an {@code ItemMeshDefinition} (a model chosen per stack, from its tag or capabilities: TF2 weapons are one
     * item per weapon class showing the model of the weapon named in the stack) gets a model with one {@code overrides} entry per model
     * the mod registered as a variant, selected by {@link #MESH_PROPERTY}, which {@code ItemProperties1122} computes by asking the mesh
     * definition. Returns false for an item without a mesh definition or variants.
     */
    /** Ids ("namespace:path") of the modern items whose model {@link #meshModel} replaces with a wrapper. */
    private static java.util.Set<String> meshIds = java.util.Set.of();

    private static java.util.Set<String> meshItemIds() {
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (legacyconnector.v1_12_2.net.minecraft.item.Item item : org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.modItems()) {
            if (item.getRegistryName() == null || legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.mcc$stackModels(item).isEmpty()) continue;
            for (var modern : org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.variants(item).values()) {
                if (modern == null || legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.mcc$stackMesh(item, modern) == null) continue;
                ids.add(BuiltInRegistries.ITEM.getKey(modern).toString());
            }
        }
        return ids;
    }

    /**
     * The model a wrapper points at: when it is the model file of an item that a wrapper replaces (an item named like the model it shows:
     * the weapon class "minigun" shows models/item/minigun.json), the mod's own file is kept under another name.
     */
    private static String meshTarget(String target, Map<String, Supplier<byte[]>> out) {
        int colon = target.indexOf(':');
        String ns = target.substring(0, colon);
        String path = target.substring(colon + 1);
        if (!path.startsWith("item/") || !meshIds.contains(ns + ":" + path.substring(5)) || !modelExists(ns, path)) return target;
        String moved = "item/lc1122/mesh_" + path.substring(5);
        String file = "assets/" + ns + "/models/" + moved + ".json";
        if (!out.containsKey(file)) {
            JsonObject json = readJson("assets/" + ns + "/models/" + path + ".json");
            if (json == null) return target;
            byte[] bytes = GSON.toJson(json).getBytes(StandardCharsets.UTF_8);
            out.put(file, () -> bytes);
            MOD_MODEL_COPIES.add(file); // still the mod's own file: its 1.8 camera transforms are converted like the others'
        }
        return ns + ":" + moved;
    }

    /**
     * Whether a blockstate file has a variant, as Forge read it: under its full name, or (Forge's format) as one value of every property the file
     * lists; a property is an entry whose first member is an object (ForgeBlockStateV1's deserializer).
     */
    static boolean namesVariant(JsonObject file, String variant) {
        if (!file.has("variants") || !file.get("variants").isJsonObject()) return false;
        JsonObject variants = file.getAsJsonObject("variants");
        if (variants.has(variant)) return true;
        if (!file.has("forge_marker")) return false;
        Map<String, String> asked = new java.util.HashMap<>();
        for (String part : variant.split(",")) {
            int eq = part.indexOf('=');
            if (eq <= 0) return false;
            asked.put(part.substring(0, eq), part.substring(eq + 1));
        }
        Set<String> named = new java.util.HashSet<>();
        for (var e : variants.entrySet()) {
            if (!e.getValue().isJsonObject()) continue;
            JsonObject values = e.getValue().getAsJsonObject();
            if (values.size() == 0 || !values.entrySet().iterator().next().getValue().isJsonObject()) continue;
            if (org.kylebeep.legacyconnector.v1_12_2.client.LegacyVariants1122.ofProperty(e.getKey(), values, asked) == null) return false;
            named.add(e.getKey());
            for (String key : values.keySet()) {
                // the further properties of a key like "true,wood=oak"
                for (String part : key.split(",")) if (part.indexOf('=') > 0) named.add(part.substring(0, part.indexOf('=')));
            }
        }
        return named.containsAll(asked.keySet());
    }

    /** Legacy location ("mod:item#upgrade=solar") to the model {@link #variantItemModel} wrote for that variant. */
    private static final Map<String, ResourceLocation> VARIANT_MODELS = new java.util.concurrent.ConcurrentHashMap<>();

    /** The model written for a blockstate variant an item registered, or null: the location then names a model file. */
    public static ResourceLocation variantModel(String legacyLocation) {
        return legacyLocation == null ? null : VARIANT_MODELS.get(legacyLocation);
    }

    static void noteVariantModel(String legacyLocation, ResourceLocation model) {
        VARIANT_MODELS.put(legacyLocation, model);
    }

    /**
     * The model written for one variant of a blockstate file that an item registered or its mesh definition returns (see
     * {@link #blockstateItemModel}), or null when the location names a model file: Forge (ModelLoader.loadItemModels) asked the blockstate file first and
     * took models/item/&lt;name&gt; only when that has no such variant.
     */
    private static String variantItemModel(legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation mrl,
            Map<String, Supplier<byte[]>> out) {
        String variant = mrl.getVariant();
        if (variant == null || variant.isEmpty() || variant.equals("inventory") || variant.equals("normal")) return null;
        return variantItemModel(mrl, out, readOriginal(ResourceLocation.fromNamespaceAndPath(UnitIds1122.namespace(mrl.getNamespace()), Ids.normalizePath(mrl.getPath()))));
    }

    /** The model of a location an item registered beside its own: also the "inventory" variant of a blockstate file, when no model file has the name. */
    private static void registeredVariantModel(legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation mrl,
            Map<String, Supplier<byte[]>> out) {
        String ns = UnitIds1122.namespace(mrl.getNamespace()), path = Ids.normalizePath(mrl.getPath());
        if (!"inventory".equals(mrl.getVariant())) variantItemModel(mrl, out);
        else if (!modelPresent(ns + ":item/" + path, out)) variantItemModel(mrl, out, readOriginal(ResourceLocation.fromNamespaceAndPath(ns, path)));
    }

    /** {@link #variantItemModel} with the blockstate file given (null: the mod has none of that name). */
    static String variantItemModel(legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation mrl,
            Map<String, Supplier<byte[]>> out, JsonObject source) {
        if (source == null) return null;
        String variant = mrl.getVariant();
        String ns = UnitIds1122.namespace(mrl.getNamespace());
        String path = Ids.normalizePath(mrl.getPath());
        JsonObject model;
        try {
            model = blockstateItemModel(mrl, out, source, namesVariant(source, variant));
        } catch (RuntimeException e) {
            return null;
        }
        if (model == null) return null;
        String file = "item/lc1122/mesh/" + path + "_" + Ids.normalizePath(variant.replace('=', '_').replace(',', '_'));
        byte[] bytes = GSON.toJson(model).getBytes(StandardCharsets.UTF_8);
        out.put("assets/" + ns + "/models/" + file + ".json", () -> bytes);
        noteVariantModel(mrl.toString(), ResourceLocation.fromNamespaceAndPath(ns, file));
        return ns + ":" + file;
    }

    private static boolean meshModel(legacyconnector.v1_12_2.net.minecraft.item.Item item,
            legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation base, ResourceLocation id, Map<String, Supplier<byte[]>> out) {
        if (legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.mcc$stackMesh(item, BuiltInRegistries.ITEM.get(id)) == null) return false;
        var variants = legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.mcc$stackModels(item);
        if (variants.isEmpty()) return false;
        // models chosen by metadata: a base model without a file (a blockstate variant, an OBJ) is built by the ordinary path
        if (base != null && legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.mcc$mesh(item) == null && !base.getNamespace().equals("minecraft")
                && !modelExists(UnitIds1122.namespace(base.getNamespace()), "item/" + Ids.normalizePath(base.getPath()))) return false;
        JsonArray overrides = new JsonArray();
        String fallback = null;
        for (int i = 0; i < variants.size(); i++) {
            var v = variants.get(i);
            // a variant of a blockstate file ("color0=0,mode=0_0,type=standard1" of Thermal Expansion's capacitor: one file, one model per
            // variant, the mesh definition names the variant per stack) is its own model, not the model file of the item's name
            String target = v instanceof legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation mv ? variantItemModel(mv, out) : null;
            if (target == null) target = meshTarget(itemModelTarget(v.getNamespace(), v.getPath()), out);
            int colon = target.indexOf(':');
            String ns = target.substring(0, colon);
            String path = target.substring(colon + 1);
            if (!ns.equals("minecraft") && !modelExists(ns, path) && !inAddedPack(target, out)) continue;
            if (fallback == null) fallback = target;
            JsonObject predicate = new JsonObject();
            predicate.addProperty(MESH_PROPERTY.toString(), i + 1);
            addMeshOverride(overrides, predicate, target, out, 0);
        }
        if (overrides.isEmpty()) return false;
        JsonObject model = new JsonObject();
        model.addProperty("parent", base != null && (base.getNamespace().equals("minecraft") || modelExists(UnitIds1122.namespace(base.getNamespace()), "item/" + Ids.normalizePath(base.getPath())))
                ? meshTarget(itemModelTarget(base.getNamespace(), base.getPath()), out) : fallback);
        model.add("overrides", overrides);
        byte[] bytes = GSON.toJson(model).getBytes(StandardCharsets.UTF_8);
        out.put("assets/" + id.getNamespace() + "/models/item/" + id.getPath() + ".json", () -> bytes);
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.v1_7_10.client.SharedItemModels.note(id, GSON.toJson(model));
        return true;
    }

    /**
     * Adds the override that selects one mesh variant's model, then that model's own {@code overrides} with the variant's predicate added to
     * each. 1.12's mesh definition chose the model itself and the chosen model's overrides still applied (a TF2 knife's backstab pose, a bow's
     * pull stages); the game resolves the overrides of the model it was given only once, so a variant model's own overrides are flattened into
     * the wrapper. Entries match with {@code >=} and the last match wins, so a variant's own entries follow its base entry and come before the
     * next variant's: the order the model's own list had in 1.12. Entries that choose by the mesh property are left out: they are another
     * item's mesh wrapper (a block group's items share one mesh definition whose variants name each other's item models, Mekanism's basic
     * blocks and machines), whose choice belongs to that item; flattening them nested every wrapper in every other, millions of entries per item.
     */
    static void addMeshOverride(JsonArray overrides, JsonObject predicate, String target, Map<String, Supplier<byte[]>> out, int depth) {
        JsonObject override = new JsonObject();
        override.add("predicate", predicate);
        override.addProperty("model", target);
        overrides.add(override);
        if (depth >= 3) return;
        JsonObject json = modelJson(target, out);
        if (json == null || !json.has("overrides") || !json.get("overrides").isJsonArray()) return;
        for (JsonElement element : json.getAsJsonArray("overrides")) {
            if (!element.isJsonObject()) continue;
            JsonObject nested = element.getAsJsonObject();
            if (!nested.has("model") || !nested.get("model").isJsonPrimitive() || !nested.has("predicate") || !nested.get("predicate").isJsonObject()) continue;
            if (nested.getAsJsonObject("predicate").has(MESH_PROPERTY.toString())) continue;
            String model = nested.get("model").getAsString();
            int colon = model.indexOf(':');
            String ns = colon < 0 ? "minecraft" : UnitIds1122.namespace(model.substring(0, colon));
            String nestedTarget = meshTarget(ns + ":" + Ids.normalizePath(colon < 0 ? model : model.substring(colon + 1)), out);
            JsonObject combined = predicate.deepCopy();
            for (var entry : nested.getAsJsonObject("predicate").entrySet()) combined.add(entry.getKey(), entry.getValue());
            addMeshOverride(overrides, combined, nestedTarget, out, depth + 1);
        }
    }

    /**
     * 1.12 stitched every texture a model named, wherever the file lived ({@code "layer0": "mod:living/claymore"} is
     * {@code textures/living/claymore.png}); the modern block atlas only scans the folders it is told to. Walks the models of the pack's
     * blockstates and of every item (parents and item overrides too) and registers the textures outside {@code blocks/}, {@code items/},
     * {@code block/} and {@code item/} so the atlas gets a source for each.
     */
    public static void registerModelTextures(Map<String, Supplier<byte[]>> out) {
        java.util.Set<String> added = addedDomains();
        java.util.ArrayDeque<String> queue = new java.util.ArrayDeque<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (var e : out.entrySet()) {
            String key = e.getKey();
            if (!key.endsWith(".json") || !key.startsWith("assets/")) continue;
            int slash = key.indexOf('/', 7);
            if (slash < 0) continue;
            String ns = key.substring(7, slash);
            String rest = key.substring(slash + 1);
            if (ns.equals("minecraft")) continue;
            if (rest.startsWith("models/item/")) {
                queue.add(ns + ":" + rest.substring(7, rest.length() - 5));
            } else if (rest.startsWith("blockstates/")) {
                try {
                    collectModels(JsonParser.parseString(new String(e.getValue().get(), StandardCharsets.UTF_8)), ns, queue);
                } catch (RuntimeException ignored) {
                    // an unreadable blockstate has no textures to add
                }
            }
        }
        for (var item : org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.modItems()) {
            ResourceLocation name = item.getRegistryName() == null ? null : ResourceLocation.parse(UnitIds1122.namespace(item.getRegistryName().getNamespace()) + ":" + Ids.normalizePath(item.getRegistryName().getPath()));
            if (name != null && !name.getNamespace().equals("minecraft")) queue.add(name.getNamespace() + ":item/" + name.getPath());
        }
        int more = 0;
        // the looks that are built when they are drawn: the pack holds no file of theirs
        for (StateLooks looks : stateLooks.values()) {
            queue.addAll(looks.models());
            for (String texture : looks.textures()) more += registerTexture(texture, added, out);
        }
        while (!queue.isEmpty()) {
            String model = queue.poll();
            int colon = model.indexOf(':');
            String ns = colon < 0 ? "minecraft" : UnitIds1122.namespace(model.substring(0, colon));
            if (ns.equals("minecraft") || !seen.add(model)) continue;
            JsonObject json = modelJson(ns + ":" + Ids.normalizePath(colon < 0 ? model : model.substring(colon + 1)), out);
            if (json == null) continue;
            if (added.contains(ns)) json = addedModel(ns, Ids.normalizePath(model.substring(colon + 1)), json, out);
            if (json.has("textures") && json.get("textures").isJsonObject()) {
                for (var t : json.getAsJsonObject("textures").entrySet()) {
                    if (!t.getValue().isJsonPrimitive()) continue;
                    more += registerTexture(t.getValue().getAsString(), added, out);
                }
            }
            if (json.has("parent") && json.get("parent").isJsonPrimitive()) {
                String parent = json.get("parent").getAsString();
                int pc = parent.indexOf(':');
                String pns = pc < 0 ? ns : UnitIds1122.namespace(parent.substring(0, pc));
                String ppath = Ids.normalizePath(pc < 0 ? parent : parent.substring(pc + 1));
                // a bare parent is looked up in the model's own namespace first (item/generated and the like are vanilla's)
                if (pc < 0 && !modelExists(ns, ppath)) pns = "minecraft";
                queue.add(pns + ":" + ppath);
            }
            if (json.has("children") && json.get("children").isJsonObject()) { // an item of several parts (turnedItemModel)
                for (var child : json.getAsJsonObject("children").entrySet()) {
                    if (child.getValue() instanceof JsonObject c && c.has("model") && c.get("model").isJsonPrimitive()) queue.add(c.get("model").getAsString());
                }
            }
            if (json.has("overrides") && json.get("overrides").isJsonArray()) {
                for (JsonElement o : json.getAsJsonArray("overrides")) {
                    if (o.isJsonObject() && o.getAsJsonObject().has("model") && o.getAsJsonObject().get("model").isJsonPrimitive()) {
                        String m = o.getAsJsonObject().get("model").getAsString();
                        queue.add((m.indexOf(':') < 0 ? ns + ":" : "") + m);
                    }
                }
            }
        }
        if (more > 0) LOG.info("1.12.2 model textures outside blocks/ and items/: {} added to the atlas", more);
    }

    /** {@link #addedDomains()} of the translation that runs. */
    private static java.util.Set<String> addedDomains = java.util.Set.of();

    /**
     * Whether the generated pack has the model ("namespace:path"), after a look into the packs mods added: an item whose model only such a pack has was
     * taken for one drawn by code and showed nothing.
     */
    private static boolean inAddedPack(String model, Map<String, Supplier<byte[]>> out) {
        return inAddedPack(model, addedDomains, out);
    }

    static boolean inAddedPack(String model, java.util.Set<String> domains, Map<String, Supplier<byte[]>> out) {
        int colon = model.indexOf(':');
        String ns = model.substring(0, colon), path = model.substring(colon + 1), file = "assets/" + ns + "/models/" + path + ".json";
        if (out.containsKey(file)) return true;
        if (!domains.contains(ns)) return false;
        JsonObject json = modelJson(model, out);
        if (json == null) return false;
        addedModel(ns, path, json, out);
        return out.containsKey(file);
    }

    /** Gives the atlas a source for a texture it does not find by itself; 1 when it was one of a folder the atlas does not scan, else 0. */
    private static int registerTexture(String ref, Set<String> added, Map<String, Supplier<byte[]>> out) {
        if (ref.startsWith("#")) return 0;
        int c = ref.indexOf(':');
        String tns = c < 0 ? "minecraft" : UnitIds1122.namespace(ref.substring(0, c));
        String path = Ids.normalizePath(ref.substring(c + 1));
        if (gameFolder(ref)) {
            org.kylebeep.legacyconnector.v1_12_2.client.Sprites1122.register("minecraft:" + path);
            return 1;
        }
        if (added.contains(tns) && org.kylebeep.legacyconnector.v1_12_2.client.Sprites1122.servedAtRunTime(ResourceLocation.fromNamespaceAndPath(tns, path))) {
            org.kylebeep.legacyconnector.v1_12_2.client.Sprites1122.register(tns + ":" + path);
            return 0;
        }
        if (tns.equals("minecraft") || path.startsWith("blocks/") || path.startsWith("items/") || path.startsWith("block/") || path.startsWith("item/")) return 0;
        // a mod's file, or one this pack made (an older release's texture under the newer name, renamedTexture)
        String file = "assets/" + tns + "/textures/" + path + ".png";
        if (!resourceExists(file) && !out.containsKey(file)) return 0;
        org.kylebeep.legacyconnector.v1_12_2.client.Sprites1122.register(tns + ":" + path);
        return 1;
    }

    /** The domains of the resource packs mods added while the game runs. */
    private static java.util.Set<String> addedDomains() {
        java.util.Set<String> out = new java.util.HashSet<>();
        try {
            var mc = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft();
            for (boolean forced : new boolean[] {false, true}) for (String domain : mc.mcc$runtimeExtraPackDomains(forced)) out.add(UnitIds1122.own(domain));
        } catch (RuntimeException | LinkageError e) {
            // no client
        }
        return out;
    }

    /**
     * A model that only a pack added while the game runs has: the game takes its models from a list of the packs' files, and an old pack can only be asked
     * for a name, so the generated pack has the model (its names those of the game), and the list with it.
     */
    static JsonObject addedModel(String ns, String path, JsonObject json, Map<String, Supplier<byte[]>> out) {
        String file = "assets/" + ns + "/models/" + path + ".json";
        if (out.containsKey(file) || resourceExists(file)) return json;
        String text = json.toString();
        try {
            text = (String) Class.forName("org.kylebeep.legacyconnector.loader.resource.LegacyResourceConverter", true, Assets1122.class.getClassLoader())
                    .getMethod("addedModel", String.class).invoke(null, text);
        } catch (ReflectiveOperationException | LinkageError e) {
            // no loader: the model as it is
        }
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        out.put(file, () -> bytes);
        return JsonParser.parseString(text).getAsJsonObject();
    }

    /** Every model id a blockstate file names (variants, multipart), as "namespace:path". */
    private static void collectModels(JsonElement e, String ns, java.util.Collection<String> into) {
        if (e == null) return;
        if (e.isJsonArray()) {
            for (JsonElement x : e.getAsJsonArray()) collectModels(x, ns, into);
        } else if (e.isJsonObject()) {
            for (var entry : e.getAsJsonObject().entrySet()) {
                if (entry.getKey().equals("model") && entry.getValue().isJsonPrimitive()) {
                    String m = entry.getValue().getAsString();
                    into.add(m.indexOf(':') < 0 ? ns + ":" + m : m);
                } else {
                    collectModels(entry.getValue(), ns, into);
                }
            }
        }
    }

    private static void chainOf(String model, Map<String, Supplier<byte[]>> out, Chain chain, int depth) {
        if (depth > 12) return;
        int colon = model.indexOf(':');
        String ns = colon < 0 ? "minecraft" : model.substring(0, colon);
        if (ns.equals("minecraft")) return; // vanilla's parents (cube_all, block, ...) draw what their textures say
        JsonObject json = modelJson(model, out);
        if (json == null) return;
        if (json.has("loader") || json.has("render_type")) chain.blocked = true;
        if (depth == 0 && compositeChildren(json) instanceof JsonObject children && !json.has("render_type")) {
            for (var c : children.entrySet()) {
                String ref = childModel(c.getValue());
                if (ref == null || c.getValue().getAsJsonObject().has("render_type")) continue;
                Chain child = new Chain();
                chainOf(ref, out, child, 1);
                if (child.blocked) continue;
                chain.composite = true;
                chain.textures.addAll(child.textures);
            }
            return;
        }
        if (json.has("textures") && json.get("textures").isJsonObject()) {
            for (var t : json.getAsJsonObject("textures").entrySet()) {
                if (t.getValue().isJsonPrimitive() && !t.getValue().getAsString().startsWith("#")) chain.textures.add(t.getValue().getAsString());
            }
        }
        if (json.has("parent") && json.get("parent").isJsonPrimitive()) {
            String parent = json.get("parent").getAsString().toLowerCase(java.util.Locale.ROOT);
            if (parent.startsWith("builtin/") || parent.startsWith("minecraft:builtin/")) {
                chain.blocked = true;
                return;
            }
            int pc = parent.indexOf(':');
            String pns = pc < 0 ? (modelExists(ns, Ids.normalizePath(parent)) ? ns : "minecraft") : UnitIds1122.namespace(parent.substring(0, pc));
            chainOf(pns + ":" + Ids.normalizePath(pc < 0 ? parent : parent.substring(pc + 1)), out, chain, depth + 1);
        }
    }

    /** The children of a composite model file, or null for any other file. */
    private static JsonObject compositeChildren(JsonObject json) {
        return json.has("loader") && json.get("loader").isJsonPrimitive() && json.get("loader").getAsString().equals("neoforge:composite")
                && json.has("children") && json.get("children").isJsonObject() ? json.getAsJsonObject("children") : null;
    }

    /** The model a composite's child draws ("model" of the variant loader, else its "parent"), or null. */
    private static String childModel(JsonElement child) {
        if (!child.isJsonObject()) return null;
        JsonElement ref = child.getAsJsonObject().get(child.getAsJsonObject().has("model") ? "model" : "parent");
        return ref != null && ref.isJsonPrimitive() ? ref.getAsString() : null;
    }

    /**
     * Gives a composite's children the render type: a composite draws each child in the child's own layers and never looks at its own (Rustic's
     * leaves with an apple in them were solid, and hid the apple). A child with a render type, or whose model has one, keeps it.
     */
    private static void layerChildren(JsonObject children, String renderType, ResourceLocation blockId, Map<String, Supplier<byte[]>> out) {
        for (var c : children.entrySet()) {
            String ref = childModel(c.getValue());
            JsonObject child = ref == null ? null : c.getValue().getAsJsonObject();
            if (child == null || child.has("render_type")) continue;
            Chain chain = new Chain();
            chainOf(ref, out, chain, 0);
            if (!chain.blocked) {
                child.addProperty("render_type", renderType);
                continue;
            }
            JsonObject variant = new JsonObject();
            variant.addProperty("model", ref);
            child.add(child.has("model") ? "model" : "parent", withRenderType(variant, renderType, blockId, out).getAsJsonObject().get("model"));
        }
    }

    /** True when the texture has any texel that is not fully opaque (cached per texture). */
    private static boolean hasTransparentTexels(String ref) {
        int colon = ref.indexOf(':');
        String ns = colon < 0 ? "minecraft" : UnitIds1122.namespace(ref.substring(0, colon));
        String path = Ids.normalizePath(colon < 0 ? ref : ref.substring(colon + 1));
        if (ns.equals("minecraft")) return false;
        return TRANSPARENT_TEXTURES.computeIfAbsent(ns + ":" + path, k -> {
            ClassLoader loader = Thread.currentThread().getContextClassLoader();
            String[] candidates = path.startsWith("blocks/") ? new String[] {"assets/" + ns + "/textures/" + path + ".png", "assets/" + ns + "/textures/block/" + path.substring(7) + ".png"}
                    : new String[] {"assets/" + ns + "/textures/" + path + ".png"};
            for (String file : candidates) {
                try (var in = org.kylebeep.legacyconnector.core.pack.ModAssetIndex.open(file, loader)) {
                    if (in == null) continue;
                    java.awt.image.BufferedImage image = javax.imageio.ImageIO.read(in);
                    if (image == null) return false;
                    if (!image.getColorModel().hasAlpha()) return false;
                    int[] row = new int[image.getWidth()];
                    for (int y = 0; y < image.getHeight(); y++) {
                        image.getRGB(0, y, image.getWidth(), 1, row, 0, image.getWidth());
                        for (int argb : row) if ((argb >>> 24) != 255) return true;
                    }
                    return false;
                } catch (IOException | RuntimeException e) {
                    return false;
                }
            }
            return false;
        });
    }

    /** A copy of the variant (object or weighted array) whose models are wrappers with the render type; models that must stay as they are are kept. */
    static JsonElement withRenderType(JsonElement variant, String renderType, ResourceLocation blockId, Map<String, Supplier<byte[]>> out) {
        if (variant == null) return null;
        if (variant.isJsonArray()) {
            JsonArray array = new JsonArray();
            for (JsonElement e : variant.getAsJsonArray()) array.add(withRenderType(e, renderType, blockId, out));
            return array;
        }
        if (!variant.isJsonObject() || !variant.getAsJsonObject().has("model") || !variant.getAsJsonObject().get("model").isJsonPrimitive()) return variant;
        JsonObject copy = variant.getAsJsonObject().deepCopy();
        // no render type to set: only a variant that carries a Forge transform is wrapped, to give the model its display
        if (renderType == null && !copy.has(ITEM_TRANSFORM) && !copy.has("transform")) return variant;
        String model = copy.get("model").getAsString();
        Chain chain = new Chain();
        chainOf(model, out, chain, 0);
        int colon = model.indexOf(':');
        if (renderType == null && (chain.blocked || colon < 0 || model.startsWith("minecraft:") || model.contains("builtin/"))) return variant;
        if (chain.blocked && colon > 0) {
            // a model of a custom loader the layer wrote itself (a Forge OBJ model as NeoForge's OBJ loader reads it): the loader json takes the
            // render type too, so a copy of it gets one (Techguns' formed reaction chamber is an OBJ in the cutout layer; drawn solid, its
            // glass's transparent texels were an opaque white box)
            String file = "assets/" + model.substring(0, colon) + "/models/" + Ids.normalizePath(model.substring(colon + 1)) + ".json";
            Supplier<byte[]> generated = out.get(file);
            if (generated != null) {
                try {
                    JsonObject json = com.google.gson.JsonParser.parseString(new String(generated.get(), StandardCharsets.UTF_8)).getAsJsonObject();
                    if (json.has("loader") && !json.has("render_type")) {
                        String path = Ids.normalizePath(model.substring(colon + 1)) + "_" + renderType.substring(10);
                        String copyFile = "assets/" + model.substring(0, colon) + "/models/" + path + ".json";
                        if (!out.containsKey(copyFile)) {
                            json.addProperty("render_type", renderType);
                            if (compositeChildren(json) instanceof JsonObject children) layerChildren(children, renderType, blockId, out);
                            byte[] bytes = GSON.toJson(json).getBytes(StandardCharsets.UTF_8);
                            out.put(copyFile, () -> bytes);
                        }
                        copy.addProperty("model", model.substring(0, colon) + ":" + path);
                    }
                } catch (RuntimeException e) {
                    // not a json object: left as it is
                }
            }
            return copy;
        }
        // a vanilla model carries no render type of its own (the game gives one to each of ITS blocks in ItemBlockRenderTypes): a mod block that
        // asks for a layer (getBlockLayer/canRenderInLayer CUTOUT, TRANSLUCENT) or whose texture has see-through texels needs it on the model, else
        // it draws on the solid layer (Glasscraft's glass, a mod block of the model "glass", was solid grey)
        if (chain.blocked || colon < 0 || model.contains("builtin/")) return copy;
        // the blockstate's Forge "transform" (forge:default-block...) is the display of the baked model a mod's ModelBakeEvent handler reads from the
        // model registry to wrap it as the item model (Tinkers' casting table: BakedTableModel keeps the wrapped model's transforms); a model with no
        // display draws the item at identity scale in the slot
        JsonObject withDisplay = new JsonObject();
        withDisplay.addProperty("parent", model);
        applyItemTransform(withDisplay, copy, out);
        String displayKey = withDisplay.has("display") ? "_d" + Integer.toHexString(withDisplay.get("display").toString().hashCode()) : "";
        if (renderType == null && !withDisplay.has("display")) return variant;
        String path = "block/lc1122/rt/" + model.substring(0, colon) + "_" + Ids.normalizePath(model.substring(colon + 1)).replace('/', '_') + "_" + (renderType == null ? "plain" : renderType.substring(10)) + displayKey;
        String file = "assets/" + blockId.getNamespace() + "/models/" + path + ".json";
        if (!out.containsKey(file)) {
            JsonObject wrapper = new JsonObject();
            wrapper.addProperty("parent", model);
            if (renderType != null) wrapper.addProperty("render_type", renderType);
            if (withDisplay.has("display")) wrapper.add("display", withDisplay.get("display"));
            byte[] bytes = GSON.toJson(wrapper).getBytes(StandardCharsets.UTF_8);
            out.put(file, () -> bytes);
        }
        copy.addProperty("model", blockId.getNamespace() + ":" + path);
        return copy;
    }

    // ------------------------------------------------------------------------------------------------------------------------------
    // models

    /** Whether a resource of the mods exists, by path: the same few thousand model and texture paths are asked once per block state. */
    private static final Map<String, Boolean> RESOURCE_EXISTS = new java.util.concurrent.ConcurrentHashMap<>();

    private static boolean modelExists(String namespace, String path) {
        return resourceExists("assets/" + namespace + "/models/" + path + ".json");
    }

    private static boolean resourceExists(String path) {
        Boolean known = RESOURCE_EXISTS.get(path);
        if (known != null) return known;
        boolean exists = org.kylebeep.legacyconnector.core.pack.ModAssetIndex.exists(path, Thread.currentThread().getContextClassLoader());
        RESOURCE_EXISTS.put(path, exists);
        return exists;
    }

    /**
     * A stand-in for a model of a library's 1.12.2 release that a 1.12.2 add-on names as its parent while the library is hosted at an older release
     * (1.7.10 mods have no json models): {@code /legacyconnector/cross-models/<ns>/<path>.json}, the same shape written for the layer; null if none.
     */
    private static byte[] crossModel(String ns, String path) {
        try (var in = Assets1122.class.getResourceAsStream("/legacyconnector/cross-models/" + ns + "/" + path + ".json")) {
            return in == null ? null : in.readAllBytes();
        } catch (java.io.IOException e) {
            return null;
        }
    }

    /** True when the model file exists (in the mods or this pack) and so does every non-vanilla parent up its chain. */
    private static boolean modelResolves(String ns, String path, Map<String, Supplier<byte[]>> out, int depth) {
        if (ns.equals("minecraft")) return true;
        String file = "assets/" + ns + "/models/" + path + ".json";
        if (out.containsKey(file)) return true;
        if (depth > 12) return false;
        JsonObject m = readJson(file);
        if (m == null && crossModel(ns, path) instanceof byte[] standIn) {
            // a shared model of a library's 1.12.2 release (an add-on's parent) whose hosted release is older and has no json models
            out.put(file, () -> standIn);
            return true;
        }
        if (m == null) return false;
        if (!m.has("parent") || !m.get("parent").isJsonPrimitive()) return true;
        String parent = m.get("parent").getAsString().toLowerCase(java.util.Locale.ROOT);
        if (parent.startsWith("builtin/") || parent.startsWith("minecraft:")) return true;
        int colon = parent.indexOf(':');
        String pns = colon < 0 ? null : UnitIds1122.namespace(parent.substring(0, colon));
        String ppath = Ids.normalizePath(colon < 0 ? parent : parent.substring(colon + 1));
        if (pns == null) pns = modelExists(ns, ppath) ? ns : "minecraft";
        return modelResolves(pns, ppath, out, depth + 1);
    }

    /**
     * A 1.12 blockstate names its models relative to models/block/ ("model": "livingwood" is models/block/livingwood.json; names without a namespace
     * are vanilla's unless the mod has such a file); 1.13 and later name the full path. A variant that overrides textures gets its own generated
     * model file (modern blockstate variants have no texture overrides). Returns null when the model does not exist.
     */
    private static final Map<String, String> VANILLA_MODEL_RENAMES = Map.ofEntries(
            Map.entry("block/stone_pressure_plate_up", "block/stone_pressure_plate"),
            Map.entry("block/wooden_pressure_plate_up", "block/oak_pressure_plate"),
            Map.entry("block/wooden_pressure_plate_down", "block/oak_pressure_plate_down"),
            Map.entry("block/light_pressure_plate_up", "block/light_weighted_pressure_plate"),
            Map.entry("block/light_pressure_plate_down", "block/light_weighted_pressure_plate_down"),
            Map.entry("block/heavy_pressure_plate_up", "block/heavy_weighted_pressure_plate"),
            Map.entry("block/heavy_pressure_plate_down", "block/heavy_weighted_pressure_plate_down"),
            Map.entry("block/half_slab", "block/slab"), Map.entry("block/upper_slab", "block/slab_top"),
            Map.entry("block/grass_path", "block/dirt_path"), Map.entry("block/slime", "block/slime_block"), Map.entry("block/grass", "block/grass_block"),
            // names both versions have for different things
            Map.entry("block/pumpkin", "block/carved_pumpkin"), Map.entry("block/stone_stairs", "block/cobblestone_stairs"),
            Map.entry("item/grass", "item/grass_block"),
            Map.entry("block/door_bottom", "block/door_bottom_left"), Map.entry("block/door_top", "block/door_top_left"),
            Map.entry("block/door_bottom_rh", "block/door_bottom_right"), Map.entry("block/door_top_rh", "block/door_top_right"),
            Map.entry("block/wall_post", "block/template_wall_post"), Map.entry("block/wall_side", "block/template_wall_side"),
            Map.entry("block/fence_gate_closed", "block/template_fence_gate"), Map.entry("block/fence_gate_open", "block/template_fence_gate_open"),
            Map.entry("block/wall_gate_closed", "block/template_fence_gate_wall"), Map.entry("block/wall_gate_open", "block/template_fence_gate_wall_open"),
            Map.entry("block/pane_post", "block/template_glass_pane_post"), Map.entry("block/pane_side", "block/template_glass_pane_side"),
            Map.entry("block/pane_side_alt", "block/template_glass_pane_side_alt"), Map.entry("block/pane_noside", "block/template_glass_pane_noside"),
            Map.entry("block/pane_noside_alt", "block/template_glass_pane_noside_alt"),
            Map.entry("block/wooden_trapdoor_top", "block/template_orientable_trapdoor_top"), Map.entry("block/wooden_trapdoor_bottom", "block/template_orientable_trapdoor_bottom"),
            Map.entry("block/wooden_trapdoor_open", "block/template_orientable_trapdoor_open"),
            Map.entry("block/trapdoor_top", "block/template_orientable_trapdoor_top"), Map.entry("block/trapdoor_bottom", "block/template_orientable_trapdoor_bottom"),
            Map.entry("block/trapdoor_open", "block/template_orientable_trapdoor_open"),
            Map.entry("block/orientable_trapdoor_top", "block/template_orientable_trapdoor_top"), Map.entry("block/orientable_trapdoor_bottom", "block/template_orientable_trapdoor_bottom"),
            Map.entry("block/orientable_trapdoor_open", "block/template_orientable_trapdoor_open"),
            Map.entry("block/normal_torch", "block/template_torch"), Map.entry("block/normal_torch_wall", "block/template_torch_wall"),
            Map.entry("block/tall_grass", "block/short_grass"),
            Map.entry("block/waterlily", "block/lily_pad"), Map.entry("block/torch_wall", "block/wall_torch"),
            // iron doors (EnderIO's dark steel door) and the plain rail (Tinkers' wooden rail); the slots are the same
            Map.entry("block/iron_door_bottom", "block/iron_door_bottom_left"), Map.entry("block/iron_door_top", "block/iron_door_top_left"),
            Map.entry("block/iron_door_bottom_rh", "block/iron_door_bottom_right"), Map.entry("block/iron_door_top_rh", "block/iron_door_top_right"),
            Map.entry("block/normal_rail_flat", "block/rail_flat"), Map.entry("block/normal_rail_curved", "block/rail_curved"),
            Map.entry("block/normal_rail_raised_ne", "block/template_rail_raised_ne"), Map.entry("block/normal_rail_raised_sw", "block/template_rail_raised_sw"),
            Map.entry("block/portal_ns", "block/nether_portal_ns"), Map.entry("block/portal_ew", "block/nether_portal_ew"),
            Map.entry("block/enchanting_table_base", "block/enchanting_table"), Map.entry("block/anvil_undamaged", "block/anvil"), Map.entry("block/anvil_slightly_damaged", "block/chipped_anvil"), Map.entry("block/anvil_very_damaged", "block/damaged_anvil"), Map.entry("block/farmland_dry", "block/farmland"), Map.entry("block/hopper_down", "block/hopper"), Map.entry("block/end_portal_frame_empty", "block/end_portal_frame"));

    /** The 1.13+ name of a vanilla model path 1.12 had under another name ("block/half_slab" is "block/slab"), or null. */
    public static String renamedVanillaModel(String path) {
        return VANILLA_MODEL_RENAMES.get(path);
    }

    private static final java.util.regex.Pattern VINE_MODEL = java.util.regex.Pattern.compile("vine_([1-4])?(u)?(_opposite)?");

    /**
     * The 1.12 vine models ("block/vine_1", "vine_2u", "vine_2_opposite"...) no longer exist in 1.13+; the same geometry (a quad of the "vine" texture 0.8
     * pixels inside the block per side, a ceiling quad for the "u" ones) written into the mod's namespace. Null when the name is not a vine model.
     * The loader generates the same models into the minecraft namespace for model files that name them as parent.
     */
    private static String vineModelPath(String name, String namespace, Map<String, Supplier<byte[]>> out) {
        java.util.regex.Matcher m = VINE_MODEL.matcher(name);
        if (!m.matches() || (m.group(1) == null && m.group(2) == null)) return null;
        String path = "block/lc1122/" + name;
        String file = "assets/" + namespace + "/models/" + path + ".json";
        if (out.containsKey(file)) return path;
        int sides = m.group(1) == null ? 0 : Integer.parseInt(m.group(1));
        boolean[] on = new boolean[4]; // north, east, south, west; vine_2_opposite is north and south
        if (m.group(3) != null) {
            on[0] = on[2] = true;
        } else {
            for (int i = 0; i < sides; i++) on[i] = true;
        }
        double[][] from = {{0, 0, 0.8}, {15.2, 0, 0}, {0, 0, 15.2}, {0.8, 0, 0}};
        double[][] to = {{16, 16, 0.8}, {15.2, 16, 16}, {16, 16, 15.2}, {0.8, 16, 16}};
        String[][] faces = {{"north", "south"}, {"west", "east"}, {"north", "south"}, {"west", "east"}};
        JsonArray elements = new JsonArray();
        for (int i = 0; i < 4; i++) {
            if (on[i]) elements.add(vineElement(from[i], to[i], faces[i][0], faces[i][1], new int[] {16, 0, 0, 16}));
        }
        if (m.group(2) != null) elements.add(vineElement(new double[] {0, 15.2, 0}, new double[] {16, 15.2, 16}, "up", "down", new int[] {0, 0, 16, 16}));
        JsonObject model = new JsonObject();
        model.addProperty("ambientocclusion", false);
        JsonObject textures = new JsonObject();
        textures.addProperty("particle", "#vine");
        textures.addProperty("vine", "minecraft:block/vine");
        model.add("textures", textures);
        model.add("elements", elements);
        byte[] bytes = GSON.toJson(model).getBytes(StandardCharsets.UTF_8);
        out.put(file, () -> bytes);
        return path;
    }

    private static JsonObject vineElement(double[] from, double[] to, String face1, String face2, int[] uv1) {
        JsonObject element = new JsonObject();
        JsonArray f = new JsonArray();
        JsonArray t = new JsonArray();
        for (int i = 0; i < 3; i++) {
            f.add(from[i]);
            t.add(to[i]);
        }
        element.add("from", f);
        element.add("to", t);
        element.addProperty("shade", false);
        JsonObject faces = new JsonObject();
        for (int k = 0; k < 2; k++) {
            JsonObject face = new JsonObject();
            JsonArray uv = new JsonArray();
            int[] u = k == 0 ? uv1 : new int[] {0, 0, 16, 16};
            for (int v : u) uv.add(v);
            face.add("uv", uv);
            face.addProperty("texture", "#vine");
            face.addProperty("tintindex", 0);
            faces.add(k == 0 ? face1 : face2, face);
        }
        element.add("faces", faces);
        return element;
    }

    /**
     * The model of a variant or submodel. A Forge transform that says more than the quarter turns about x and y of a vanilla variant (a turn about
     * z, several turns, a post-rotation, a translation, a scale) stays whole and becomes a wrapper model's root transform: without it Tinkers'
     * slime channels, EnderIO's dialing device and Blood Magic's routing nodes stood in their unturned pose.
     */
    private static JsonObject blockModels(JsonObject source, ResourceLocation blockId, String key, Map<String, Supplier<byte[]>> out) {
        JsonObject base = wholeTransform(source);
        if (base == null) return plainModels(source, blockId, key, out);
        JsonObject resolved = plainModels(loaderSource(source), blockId, key, out);
        if (resolved == null || !resolved.has("model")) return resolved;
        String model = resolved.get("model").getAsString();
        if (model.contains("_fallback_")) return resolved; // a plain cube, or the stand-in of a loader's model, which is baked with the transform
        JsonObject file = transformedModel(model, base, ownsGeometry(model, out));
        String json = GSON.toJson(file);
        String path = "block/lc1122/turned/" + blockId.getPath() + "_" + fileKey(key, json);
        String same = SHARE_MODELS && LOOK_RUN.get() == null ? GENERATED_MODELS.putIfAbsent(modelKey(blockId.getNamespace(), json), path) : null;
        if (same != null) {
            path = same;
        } else {
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            out.put("assets/" + blockId.getNamespace() + "/models/" + path + ".json", () -> bytes);
        }
        resolved.addProperty("model", blockId.getNamespace() + ":" + path);
        return resolved;
    }

    /**
     * The part of a variant's Forge transform that moves the model itself, when vanilla's x/y rotation does not already say it; null otherwise. A
     * transform still under its own name ({@code "transform"}: a submodel's, or the defaults' when the variant has none) was never made into x/y.
     */
    static JsonObject wholeTransform(JsonObject source) {
        boolean folded = source.has(ITEM_TRANSFORM);
        JsonElement transform = source.get(folded ? ITEM_TRANSFORM : "transform");
        if (transform == null || !transform.isJsonObject()) return null;
        JsonObject base = new JsonObject();
        for (var e : transform.getAsJsonObject().entrySet()) if (!isView(e.getKey())) base.add(e.getKey(), e.getValue());
        if (base.size() == 0 || trsr(base).equals(new org.joml.Matrix4f(), 1.0E-5F)) return null;
        return folded && isQuarterTurn(base) ? null : base;
    }

    /** Whether a transform is one turn about x or y by a multiple of 90 degrees, which a vanilla variant says as x/y. */
    private static boolean isQuarterTurn(JsonObject base) {
        if (base.size() != 1 || !base.has("rotation") || !base.get("rotation").isJsonObject()) return false;
        for (var axis : base.getAsJsonObject("rotation").entrySet()) {
            if (axis.getKey().equals("z") || !axis.getValue().isJsonPrimitive() || axis.getValue().getAsDouble() % 90 != 0) return false;
        }
        return true;
    }

    private static boolean isView(String key) {
        return key.equals("thirdperson") || key.equals("firstperson") || java.util.Arrays.asList(PERSPECTIVES).contains(key);
    }

    /**
     * A model drawing {@code model} moved by a Forge 1.12 transform, about the block centre (NeoForge reads the same keys). A json model takes it as
     * the root transform of a child; NeoForge's OBJ loader ignores root transforms, so such a model goes through {@code variant1122}.
     */
    static JsonObject transformedModel(String model, JsonObject base, boolean ownGeometry) {
        JsonObject file = new JsonObject();
        file.addProperty("parent", model);
        if (ownGeometry) {
            file.addProperty("loader", "legacyconnector:variant1122");
            file.addProperty("model", model);
        }
        JsonObject transform = base.deepCopy();
        if (transform.has("matrix")) {
            // NeoForge takes no origin beside a matrix: the matrix about the block centre, said about the corner
            org.joml.Matrix4f m = new org.joml.Matrix4f().translation(0.5F, 0.5F, 0.5F).mul(trsr(base)).translate(-0.5F, -0.5F, -0.5F);
            JsonArray rows = new JsonArray();
            for (int row = 0; row < 3; row++) {
                JsonArray cells = new JsonArray();
                for (int column = 0; column < 4; column++) cells.add(m.get(column, row));
                rows.add(cells);
            }
            transform.add("matrix", rows);
        } else {
            transform.addProperty("origin", "center");
        }
        file.add("transform", transform);
        return file;
    }

    /** Whether a model draws with a root transform, its own or its parent's. */
    private static boolean isMoved(String model, Map<String, Supplier<byte[]>> out) {
        for (int depth = 0; model != null && depth < 16; depth++) {
            JsonObject json = modelJson(model.indexOf(':') < 0 ? "minecraft:" + model : model, out);
            if (json == null) return false;
            if (json.has("transform")) return true;
            model = json.has("parent") && json.get("parent").isJsonPrimitive() ? json.get("parent").getAsString() : null;
        }
        return false;
    }

    /** Whether a model's geometry comes from a model loader and not from json elements. */
    private static boolean ownsGeometry(String model, Map<String, Supplier<byte[]>> out) {
        for (int depth = 0; model != null && depth < 16; depth++) {
            JsonObject json = modelJson(model.indexOf(':') < 0 ? "minecraft:" + model : model, out);
            if (json == null) return false;
            if (json.has("loader")) return true;
            model = json.has("parent") && json.get("parent").isJsonPrimitive() ? json.get("parent").getAsString() : null;
        }
        return false;
    }

    private static JsonObject plainModels(JsonObject source, ResourceLocation blockId, String key, Map<String, Supplier<byte[]>> out) {
        String defaultNamespace = blockId.getNamespace();
        JsonObject copy = new JsonObject();
        String model = null;
        // the name as the file has it, for the mods' model loaders: some test its end ("oakbranch#dynamicthick"), which no modern id can hold
        String loaderPath = null;
        for (var e : source.entrySet()) {
            String k = e.getKey();
            if (k.equals("model") && e.getValue().isJsonPrimitive()) {
                String m = e.getValue().getAsString().toLowerCase(java.util.Locale.ROOT);
                int colon = m.indexOf(':');
                if (m.indexOf('#') > 0 || m.lastIndexOf(':') != colon) loaderPath = "block/" + m.substring(colon + 1);
                String path = colon >= 0 ? m.substring(colon + 1) : m;
                String normalized = Ids.normalizePath(path);
                String ns = colon >= 0 ? m.substring(0, colon) : modelExists(defaultNamespace, "block/" + normalized) ? defaultNamespace : "minecraft";
                // a name that already carries the folder ("block/cube_all") would be models/block/block/..., which only exists by mistake
                if (UnitIds1122.namespace(ns).equals("minecraft") && normalized.startsWith("block/") && !normalized.startsWith("block/builtin/")) normalized = normalized.substring(6);
                model = UnitIds1122.namespace(ns) + ":block/" + normalized;
            } else if (k.equals("x") || k.equals("y")) {
                int angle = e.getValue().isJsonPrimitive() ? Math.floorMod((int) Math.round(Math.round(e.getValue().getAsDouble() / 90.0) * 90.0), 360) : 0;
                if (angle != 0) copy.addProperty(k, angle);
            } else if (k.equals("uvlock") || k.equals("weight")) {
                copy.add(k, e.getValue());
            }
        }
        if (model == null) return null;
        String written = source.get(org.kylebeep.legacyconnector.v1_12_2.client.LegacyVariants1122.LEGACY_MODEL) instanceof com.google.gson.JsonPrimitive p && p.isString() ? p.getAsString() : null;
        if (written != null) loaderPath = "block/" + written.substring(written.indexOf(':') + 1).toLowerCase(java.util.Locale.ROOT);
        int c = model.indexOf(':');
        String modelNs = model.substring(0, c);
        String modelPath = model.substring(c + 1);
        if (modelPath.startsWith("builtin/") || modelPath.startsWith("block/builtin/")) {
            // "builtin/generated", "builtin/entity": the block is drawn by code (a model replaced in ModelBakeEvent, a TESR); the game's own model
            // is an empty one, so nothing is drawn if the mod does not replace it and no missing-model warning is logged per variant
            // but for the texture its breaking particles take
            String particle = particleOf(source);
            String emptyPath = "block/lc1122/builtin_empty" + (particle == null ? "" : "_" + particle.replace(':', '/'));
            if (LOOK_RUN.get() != null || GENERATED_MODELS.putIfAbsent(blockId.getNamespace() + "|" + emptyPath, emptyPath) == null) {
                JsonObject empty = new JsonObject();
                empty.add("elements", new JsonArray());
                if (particle != null) {
                    JsonObject textures = new JsonObject();
                    textures.addProperty("particle", particle);
                    empty.add("textures", textures);
                }
                String emptyJson = GSON.toJson(empty);
                byte[] emptyBytes = emptyJson.getBytes(StandardCharsets.UTF_8);
                out.put("assets/" + blockId.getNamespace() + "/models/" + emptyPath + ".json", () -> emptyBytes);
            }
            copy.addProperty("model", blockId.getNamespace() + ":" + emptyPath);
            return copy;
        }
        if (modelNs.equals("minecraft") && modelPath.startsWith("block/")) {
            String vine = vineModelPath(modelPath.substring(6), blockId.getNamespace(), out);
            if (vine != null) {
                modelNs = blockId.getNamespace();
                modelPath = vine;
                model = modelNs + ":" + modelPath;
            }
        }
        if (modelNs.equals("minecraft") && VANILLA_MODEL_RENAMES.containsKey(modelPath)) {
            // a vanilla model of 1.12 that 1.13 renamed (the loader renames the same ones in the mod's own model files)
            modelPath = VANILLA_MODEL_RENAMES.get(modelPath);
            model = "minecraft:" + modelPath;
        }
        // a variant with a "type" of the mod's own: its reader of that type could name a model at the root of models/, where the game's own
        // variants only ever mean block/. Taken only when there is no file under block/ and there is one at the root
        if (source.has("type") && !modelNs.equals("minecraft") && modelPath.startsWith("block/")) {
            String bare = modelPath.substring(6);
            if (!modelExists(modelNs, modelPath) && modelExists(modelNs, bare)) {
                modelPath = bare;
                model = modelNs + ":" + bare;
            }
        }
        if (ObjAssets1122.isObj(model)) {
            // a Forge OBJ model: NeoForge's OBJ loader draws it (with the variant's texture overrides and flip-v)
            if (!modelNs.equals("minecraft") && !resourceExists("assets/" + modelNs + "/models/" + modelPath)) return null;
            if (LOOK_RUN.get() instanceof LookRun run) {
                // its geometry and material files are read by path from the pack, which a look built later is not in
                run.loadOnly = true;
                return null;
            }
            JsonObject textures = FORGE_MARKER.get() && source.has("textures") && source.get("textures").isJsonObject() ? source.getAsJsonObject("textures") : null;
            copy.addProperty("model", ObjAssets1122.model(modelNs, modelPath, textures, ObjAssets1122.custom(source),
                    textures == null ? null : blockId.getPath() + "_" + key, out));
            return copy;
        }
        if (!modelResolves(modelNs, modelPath, out, 0) || readerMakes(modelNs, modelPath)) {
            // a model no json file describes may belong to a mod's own ModelLoader (Immersive Engineering's "smartmodel/connector"): the
            // variant is baked from that loader at ModelEvent (CustomModels1122), the blockstate gets a plain cube until then
            java.util.regex.Matcher meta = modelKey(key);
            IBlockState ofState = key.startsWith("state_") ? LOADER_STATE.get() : null;
            if (loaderPath != null && loaderAccepts(modelNs, loaderPath)) modelPath = loaderPath;
            if (LOOK_RUN.get() instanceof LookRun run) {
                run.loadOnly |= loaderAccepts(modelNs, modelPath);
                return null;
            }
            if (meta.matches() && loaderAccepts(modelNs, modelPath) && (ofState != null || meta.group("meta") != null)) {
                int n = meta.group("meta") != null ? Integer.parseInt(meta.group("meta")) : -1;
                if (meta.group("sub") != null) {
                    LoaderSub sub = loaderSub(meta, blockId, n, modelNs, modelPath, loaderSource(source), ofState);
                    // a part of one alternative only: when that one is a json model nothing would replace the stand-in cube
                    if (sub.alternative() >= 0 && !ofLoaderVariant(sub)) return null;
                    addLoaderSub(sub);
                } else {
                    int alternative = meta.group("alt") == null ? 0 : Integer.parseInt(meta.group("alt"));
                    if (LOADER_KEYS.add(Arrays.asList(blockId, n, ofState, alternative))) {
                        LOADER_KEYS.add(Arrays.asList(blockId, n, ofState, "any"));
                        LOADER_VARIANTS.add(new LoaderVariant(blockId, n, modelNs, modelPath, loaderSource(source), ofState, alternative));
                    }
                }
                return fallbackModel(blockId, source, key, out) instanceof JsonObject placeholder ? placeholder : null;
            }
            return null;
        }
        // a plain json submodel of a variant whose own model is a mod loader's (The Betweenlands' walls: a blank loader model and vanilla's wall_post /
        // wall_side as submodels): the loader variant is baked by CustomModels1122 and takes its submodels from LOADER_SUBS, so this one goes there too
        java.util.regex.Matcher plainSub = modelKey(key);
        if (LOOK_RUN.get() == null && plainSub.matches() && plainSub.group("sub") != null) {
            IBlockState ofState = key.startsWith("state_") ? LOADER_STATE.get() : null;
            int n = plainSub.group("meta") != null ? Integer.parseInt(plainSub.group("meta")) : -1;
            if (plainSub.group("meta") != null || ofState != null) {
                LoaderSub sub = loaderSub(plainSub, blockId, n, modelNs, modelPath, loaderSource(source), ofState);
                if (ofLoaderVariant(sub)) addLoaderSub(sub);
            }
        }
        if (FORGE_MARKER.get() && source.has("textures") && source.get("textures").isJsonObject() && source.getAsJsonObject("textures").size() > 0) {
            JsonObject generated = new JsonObject();
            generated.addProperty("parent", model);
            JsonObject textures = new JsonObject();
            for (var t : source.getAsJsonObject("textures").entrySet()) {
                if (t.getValue().isJsonPrimitive()) textures.addProperty(t.getKey().startsWith("#") ? t.getKey().substring(1) : t.getKey(), lowerRef(t.getValue().getAsString()));
            }
            generated.add("textures", textures);
            String json = GSON.toJson(generated);
            String path = "block/lc1122/" + blockId.getPath() + "_" + fileKey(key, json);
            String same = SHARE_MODELS && LOOK_RUN.get() == null ? GENERATED_MODELS.putIfAbsent(modelKey(blockId.getNamespace(), json), path) : null;
            if (same != null) {
                path = same;
            } else {
                byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
                out.put("assets/" + blockId.getNamespace() + "/models/" + path + ".json", () -> bytes);
            }
            model = blockId.getNamespace() + ":" + path;
        }
        copy.addProperty("model", model);
        return copy;
    }

    /** The particle texture of a variant without a model of its own: the one it names, or its first layer. */
    static String particleOf(JsonObject variant) {
        if (!variant.has("textures") || !variant.get("textures").isJsonObject()) return null;
        JsonObject textures = variant.getAsJsonObject("textures");
        for (String name : List.of("particle", "layer0")) {
            if (textures.has(name) && textures.get(name).isJsonPrimitive() && !textures.get(name).getAsString().startsWith("#")) return lowerRef(textures.get(name).getAsString());
        }
        return null;
    }

    static String lowerRef(String ref) {
        if (ref.startsWith("#")) return ref;
        int colon = ref.indexOf(':');
        String ns = UnitIds1122.domainOf(ref);
        String path = colon < 0 ? ref : ref.substring(colon + 1);
        String normalized = Ids.normalizePath(path);
        // vanilla textures are named the 1.12 way in a mod's blockstate ("blocks/dirt", "minecraft:blocks/slime")
        if (UnitIds1122.namespace(ns).equals("minecraft")) normalized = VanillaTextures1122.modern(normalized);
        return UnitIds1122.namespace(ns) + ":" + normalized;
    }

    /** A plain cube textured with the first texture the variant names (or the block's own texture, or gray concrete): never a missing model. */
    private static JsonElement fallbackModel(ResourceLocation id, JsonObject hint, String key, Map<String, Supplier<byte[]>> out) {
        // a block model named like the block (models/block/<name>.json) is the best guess for a block nothing else describes
        if (hint == null && modelResolves(id.getNamespace(), "block/" + id.getPath(), out, 0) && modelExists(id.getNamespace(), "block/" + id.getPath())) {
            JsonObject named = new JsonObject();
            named.addProperty("model", id.getNamespace() + ":block/" + id.getPath());
            return named;
        }
        // a redstone wire of a mod (it replaced vanilla's in 1.12 and was filed under the mod's name, see Registries1122) without a blockstate of
        // its own: the flat dust, which the block's colour handler tints
        if (hint == null && BuiltInRegistries.BLOCK.get(id) instanceof Legacy1122Block wire
                && wire.legacy() instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockRedstoneWire) {
            // cut out: the dot texture is mostly transparent, and on the solid layer the transparent texels drew black (vanilla's wire is cutout by block)
            JsonObject wrapper = new JsonObject();
            wrapper.addProperty("parent", "minecraft:block/redstone_dust_dot");
            wrapper.addProperty("render_type", "minecraft:cutout");
            String dotPath = "block/lc1122/" + id.getPath() + "_dust";
            byte[] dotBytes = GSON.toJson(wrapper).getBytes(StandardCharsets.UTF_8);
            out.put("assets/" + id.getNamespace() + "/models/" + dotPath + ".json", () -> dotBytes);
            JsonObject dust = new JsonObject();
            dust.addProperty("model", id.getNamespace() + ":" + dotPath);
            return dust;
        }
        String texture = pickTexture(id, hint);
        JsonObject generated = new JsonObject();
        generated.addProperty("parent", "minecraft:block/cube_all");
        JsonObject textures = new JsonObject();
        textures.addProperty("all", texture);
        generated.add("textures", textures);
        String path = "block/lc1122/" + id.getPath() + "_fallback_" + Ids.normalizePath(key);
        byte[] bytes = GSON.toJson(generated).getBytes(StandardCharsets.UTF_8);
        out.put("assets/" + id.getNamespace() + "/models/" + path + ".json", () -> bytes);
        JsonObject variant = new JsonObject();
        variant.addProperty("model", id.getNamespace() + ":" + path);
        return variant;
    }

    private static String pickTexture(ResourceLocation id, JsonObject hint) {
        if (hint != null && hint.has("textures") && hint.get("textures").isJsonObject()) {
            JsonObject textures = hint.getAsJsonObject("textures");
            List<String> order = new ArrayList<>(List.of("all", "texture", "side", "front", "top", "bottom", "particle"));
            for (String k : textures.keySet()) if (!order.contains(k)) order.add(k);
            for (String k : order) {
                if (!textures.has(k) || !textures.get(k).isJsonPrimitive()) continue;
                String ref = lowerRef(textures.get(k).getAsString());
                if (ref.startsWith("#") || !textureExists(ref)) continue;
                return ref;
            }
        }
        for (String candidate : new String[] {id.getNamespace() + ":blocks/" + id.getPath(), id.getNamespace() + ":blocks/" + id.getPath() + "_0",
                id.getNamespace() + ":block/" + id.getPath()}) {
            if (textureExists(candidate)) return candidate;
        }
        return "minecraft:block/gray_concrete";
    }

    private static boolean textureExists(String ref) {
        int colon = ref.indexOf(':');
        String ns = colon < 0 ? "minecraft" : ref.substring(0, colon);
        String path = colon < 0 ? ref : ref.substring(colon + 1);
        if (ns.equals("minecraft")) return !path.startsWith("blocks/") && !path.startsWith("items/");
        return resourceExists("assets/" + ns + "/textures/" + path + ".png")
                || (path.startsWith("blocks/") && resourceExists("assets/" + ns + "/textures/block/" + path.substring(7) + ".png"));
    }

    /** Whether the model {@code ns:path} (a path under models/) is in the mods or this pack; vanilla's models are assumed present. */
    private static boolean modelPresent(String ref, Map<String, Supplier<byte[]>> out) {
        int colon = ref.indexOf(':');
        String ns = colon < 0 ? "minecraft" : ref.substring(0, colon);
        String path = colon < 0 ? ref : ref.substring(colon + 1);
        if (ns.equals("minecraft")) return true;
        return out.containsKey("assets/" + ns + "/models/" + path + ".json") || modelExists(ns, path);
    }

    /**
     * Items that ended with no model file (the mod's item model json is missing, the model the mod registered is a custom-loader one nobody backs, or
     * the item was never registered with ModelLoader): vanilla's loader logs "Unable to load model" for each and shows the missing-model cube. Such an
     * item gets a flat model of its texture ({@code textures/items/<name>.png} or {@code item/<name>.png}), or its block's model for an ItemBlock.
     */
    private static void itemFallbackModels(Map<String, Supplier<byte[]>> out) {
        int made = 0, codeDrawn = 0;
        // spawn eggs of mod entities (EntityRegistry egg colours): vanilla's tinted egg model
        Set<ResourceLocation> eggs = new java.util.LinkedHashSet<>(org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.spawnEggIds());
        eggs.addAll(org.kylebeep.legacyconnector.v1_7_10.entity.LegacySpawnEggs.unlisted());
        for (ResourceLocation eggId : eggs) {
            String file = "assets/" + eggId.getNamespace() + "/models/item/" + eggId.getPath() + ".json";
            if (out.containsKey(file) || modelExists(eggId.getNamespace(), "item/" + eggId.getPath())) continue;
            String json = "{\"parent\":\"minecraft:item/template_spawn_egg\"}";
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            out.put(file, () -> bytes);
            if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.v1_7_10.client.SharedItemModels.note(eggId, json);
        }
        for (legacyconnector.v1_12_2.net.minecraft.item.Item item : org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.modItems()) {
            if (item.getRegistryName() == null) continue;
            for (int meta : org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.variants(item).keySet()) {
                var modern = org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.modern(item, meta);
                if (modern == null) continue;
                ResourceLocation id = BuiltInRegistries.ITEM.getKey(modern);
                String ns = id.getNamespace();
                String file = "assets/" + ns + "/models/item/" + id.getPath() + ".json";
                if (modelExists(ns, "item/" + id.getPath()) || inAddedPack(ns + ":item/" + id.getPath(), out)) continue;
                JsonObject model = new JsonObject();
                String base = id.getPath().replaceFirst("_\\d+$", "");
                String texture = null;
                for (String candidate : new String[] {id.getPath(), base}) {
                    for (String dir : new String[] {"items/", "item/"}) {
                        if (texture == null && resourceExists("assets/" + ns + "/textures/" + dir + candidate + ".png")) texture = ns + ":" + dir + candidate;
                    }
                }
                if (texture != null) {
                    model.addProperty("parent", "minecraft:item/generated");
                    JsonObject textures = new JsonObject();
                    textures.addProperty("layer0", texture);
                    model.add("textures", textures);
                    var mrl = legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.mcc$model(item, meta);
                    String atNs = UnitIds1122.namespace(mrl != null ? mrl.getNamespace() : item.getRegistryName().getNamespace());
                    String at = Ids.normalizePath(mrl != null ? mrl.getPath() : item.getRegistryName().getPath());
                    if (noModel(atNs, at, file1122 -> readJson(file1122) != null) && !loaderAccepts(atNs, "item/" + at)
                            && (mrl == null || legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoaderRegistry.mcc$loaderFor(mrl) == null)) {
                        FALLBACK_STATES.add(id + "#inventory");
                    }
                } else if (item instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemBlock && modelExists(ns, "block/" + base)) {
                    model.addProperty("parent", ns + ":block/" + base);
                } else {
                    // no file and no texture: the item is drawn by code (a model a mod replaces in ModelBakeEvent, a TEISR, a TESR bound with
                    // registerTESRItemStack); a built-in model keeps the game from logging "Unable to load model" per item, and draws nothing
                    // by itself (LegacyItemStackRenderer1122 draws it when the item has a renderer)
                    model.addProperty("parent", "minecraft:builtin/entity");
                    FALLBACK_STATES.add(id + "#inventory");
                    codeDrawn++;
                }
                String json = GSON.toJson(model);
                byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
                out.put(file, () -> bytes);
                if (!model.has("textures") && model.get("parent").getAsString().equals("minecraft:builtin/entity")) continue;
                if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.v1_7_10.client.SharedItemModels.note(id, json);
                made++;
            }
        }
        if (codeDrawn > 0) LOG.info("1.12.2 item models: {} item(s) without a model file or texture got a built-in model (drawn by code)", codeDrawn);
        if (made > 0) LOG.info("1.12.2 item models: {} item(s) without a model file got a flat model of their texture", made);
    }

    /**
     * Whether 1.12.2 had the missing model at an item's location: Forge's ModelLoader.loadItemModels read {@code models/item/<path>}, then the blockstate
     * file's variant, and put the missing model where neither was there. A mod that asks the registry (and puts its own model there) must see that,
     * not the flat model the layer draws instead. With a blockstate file the answer is no: its variant may be there.
     */
    static boolean noModel(String ns, String path, java.util.function.Predicate<String> file) {
        return !file.test("assets/" + ns + "/models/item/" + path + ".json") && !file.test("assets/" + ns + "/blockstates/" + path + ".json");
    }

    /** The item models of a block's items (an ItemBlock without a model file of its own draws the block's model of its metadata). */
    private static void blockItemModels(Block block, ResourceLocation blockId, Map<Integer, String> models, Map<String, Supplier<byte[]>> out) {
        var item = org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.itemOf(block);
        if (item == null || item.getRegistryName() == null) return;
        var variants = org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.variants(item);
        for (int meta = 0; meta < 16; meta++) {
            // an ItemBlock with subtypes has an item (and so a model) per metadata; one without has one item, which any metadata's model may stand for
            var modern = variants.size() > 1 ? variants.get(meta) : org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.modern(item, meta);
            if (modern == null) continue;
            ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(modern);
            if (!itemId.getNamespace().equals(blockId.getNamespace()) || modelExists(itemId.getNamespace(), "item/" + itemId.getPath())
                    || out.containsKey("assets/" + itemId.getNamespace() + "/models/item/" + itemId.getPath() + ".json")) continue;
            String m = models.get(meta);
            if (m == null) continue;
            if (FALLBACK_STATES.contains(blockId + "#meta=" + meta)) FALLBACK_STATES.add(itemId + "#inventory");
            JsonObject model = new JsonObject();
            String flat = crossTexture(m, out);
            if (flat != null) {
                // plants (saplings, bushes, mushrooms) drawn as crossed quads in the world are flat sprites in the inventory, as 1.12's ItemBlock of a plant was
                model.addProperty("parent", "minecraft:item/generated");
                JsonObject textures = new JsonObject();
                textures.addProperty("layer0", flat);
                model.add("textures", textures);
            } else {
                model.addProperty("parent", m);
                // Forge drew the item from the blockstate variant its model location names: a mod's "inventory" variant names its own model
                // (Tinkers' faucet: the block is drawn from several, the item from "inventory"), and the variant's "transform" applied to the
                // item (a model with no display of its own is drawn at identity scale, a corner of the slot)
                var mrl = legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.mcc$model(item, meta);
                JsonObject alt = mrl == null ? null : variantAlt(mrl);
                if (alt != null) {
                    String variant = mrl.getVariant();
                    if (variant != null && (variant.equals("inventory") || variant.startsWith("inventory,")) && alt.has("model") && alt.get("model").isJsonPrimitive()) {
                        String named = alt.get("model").getAsString().toLowerCase(java.util.Locale.ROOT);
                        int colon = named.indexOf(':');
                        String mNs = colon < 0 ? blockId.getNamespace() : UnitIds1122.namespace(named.substring(0, colon));
                        String mPath = Ids.normalizePath(colon < 0 ? named : named.substring(colon + 1));
                        if (!mNs.equals("forge") && !ObjAssets1122.isObj(mPath)) {
                            String folderPath = mPath.startsWith("item/") || mPath.startsWith("block/") ? mPath : "block/" + mPath;
                            if (modelExists(mNs, folderPath)) model.addProperty("parent", mNs + ":" + folderPath);
                        }
                    }
                    applyItemTransform(model, alt, out);
                }
                // the views above hold the base of the item's own variant; the placed block's (its facing) is not the item's
                if (isMoved(m, out)) model.addProperty("transform", "identity");
            }
            String json = GSON.toJson(model);
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            out.put("assets/" + itemId.getNamespace() + "/models/item/" + itemId.getPath() + ".json", () -> bytes);
            if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.v1_7_10.client.SharedItemModels.note(itemId, json);
        }
    }

    /**
     * The sprite of a model that is a plain crossed-quads plant ({@code block/cross}, {@code block/tinted_cross} or a mod model whose parent chain ends there),
     * as "namespace:path", or null for any other model.
     */
    private static String crossTexture(String model, Map<String, Supplier<byte[]>> out) {
        Map<String, String> textures = new java.util.HashMap<>();
        String current = model;
        for (int depth = 0; depth < 8 && current != null; depth++) {
            String c = current.toLowerCase(java.util.Locale.ROOT);
            String bare = c.startsWith("minecraft:") ? c.substring("minecraft:".length()) : c;
            if (bare.equals("block/cross") || bare.equals("block/tinted_cross")) {
                String t = textures.get("cross");
                for (int hops = 0; t != null && t.startsWith("#") && hops < 6; hops++) t = textures.get(t.substring(1));
                return t == null || t.startsWith("#") ? null : (t.indexOf(':') < 0 ? "minecraft:" + t : t);
            }
            JsonObject json = modelJson(current, out);
            if (json == null) return null;
            if (json.has("elements")) return null;
            if (json.has("textures") && json.get("textures").isJsonObject()) {
                for (var e : json.getAsJsonObject("textures").entrySet()) {
                    if (e.getValue().isJsonPrimitive()) textures.putIfAbsent(e.getKey(), e.getValue().getAsString());
                }
            }
            if (!json.has("parent") || !json.get("parent").isJsonPrimitive()) return null;
            String parent = json.get("parent").getAsString();
            // a parent without a namespace is looked up in the model's own namespace first
            int colon = current.indexOf(':');
            if (parent.indexOf(':') < 0 && colon >= 0 && modelExists(current.substring(0, colon), parent)) parent = current.substring(0, colon) + ":" + parent;
            current = parent;
        }
        return null;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static String nameOf(IProperty property, Comparable<?> value) {
        return property.getName((Comparable) value);
    }

    /**
     * The mod's own blockstate file (a copy), or null. The resource manager serves the converted {@code meta=N} file of a registered block in its place,
     * which has none of the legacy variant names.
     */
    public static JsonObject originalBlockstate(String namespace, String path) {
        return readJson("assets/" + namespace + "/blockstates/" + path + ".json");
    }

    private static JsonObject readOriginal(ResourceLocation id) {
        return readJson("assets/" + id.getNamespace() + "/blockstates/" + id.getPath() + ".json");
    }

    /** Parsed mod JSON files by path (callers change what they get, so they receive copies). */
    private static final Map<String, java.util.Optional<JsonObject>> JSON_FILES = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<String, java.nio.file.Path> JSON_EXTERNAL_FILES = new java.util.concurrent.ConcurrentHashMap<>();

    private static JsonObject readJson(String path) {
        if (LOOK_RUN.get() instanceof LookRun run) {
            var known = run.json.get(path);
            if (known == null) {
                JsonObject parsed = withChosenPacks(path, parseJson(path));
                known = java.util.Optional.ofNullable(parsed);
                run.json.put(path, known);
            }
            return known.map(JsonObject::deepCopy).orElse(null);
        }
        var cached = JSON_FILES.get(path);
        if (cached == null) {
            JsonObject parsed = withChosenPacks(path, parseJson(path));
            cached = java.util.Optional.ofNullable(parsed);
            if (parsed != null || !path.contains("/blockstates/")) JSON_FILES.put(path, cached);
        }
        var external = JSON_EXTERNAL_FILES.get(path);
        if (cached.isPresent() && external != null) USED_EXTERNAL_BLOCKSTATES.get().add(external);
        return cached.map(JsonObject::deepCopy).orElse(null);
    }

    /** A mod file, or else a file a pack the mod installed at run time serves (GregTech generates its blockstates that way). */
    private static final ThreadLocal<java.util.Map<net.minecraft.resources.ResourceLocation, java.nio.file.Path>> EXTERNAL_BLOCKSTATES =
            ThreadLocal.withInitial(java.util.Map::of);

    private static final ThreadLocal<java.util.Set<java.nio.file.Path>> USED_EXTERNAL_BLOCKSTATES =
            ThreadLocal.withInitial(java.util.HashSet::new);

    private static java.io.InputStream openResource(ClassLoader loader, String path) {
        if (path.startsWith("assets/") && path.contains("/blockstates/")) {
            int slash = path.indexOf('/', 7);
            var id = slash < 0 ? null : net.minecraft.resources.ResourceLocation.tryBuild(path.substring(7, slash), path.substring(slash + 1));
            var file = id == null ? null : EXTERNAL_BLOCKSTATES.get().get(id);
            if (file != null) {
                try {
                    var stream = java.nio.file.Files.newInputStream(file);
                    JSON_EXTERNAL_FILES.put(path, file);
                    USED_EXTERNAL_BLOCKSTATES.get().add(file);
                    return stream;
                } catch (java.io.IOException | RuntimeException ignored) { /* try the mod resource */ }
            }
        }
        java.io.InputStream in = org.kylebeep.legacyconnector.core.pack.ModAssetIndex.open(path, loader);
        if (in != null || !path.startsWith("assets/")) return in;
        int slash = path.indexOf('/', 7);
        if (slash < 0) return null;
        try {
            return legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().mcc$runtimePackStream(
                    new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(path.substring(7, slash), path.substring(slash + 1)));
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** A blockstate file with those of the resource packs the player chose over it, as 1.12.2 read them. */
    private static JsonObject withChosenPacks(String path, JsonObject own) {
        int slash = path.startsWith("assets/") ? path.indexOf('/', 7) : -1;
        if (slash < 0 || !path.startsWith("/blockstates/", slash) || !path.endsWith(".json")) return own;
        var file = net.minecraft.resources.ResourceLocation.tryBuild(path.substring(7, slash), path.substring(slash + 1));
        return file == null ? own : org.kylebeep.legacyconnector.core.pack.ChosenBlockstates.over(file, own);
    }

    private static JsonObject parseJson(String path) {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        try (var in = openResource(loader, path)) {
            if (in == null) return null;
            JsonElement root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            return root.isJsonObject() ? root.getAsJsonObject() : null;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }
}
