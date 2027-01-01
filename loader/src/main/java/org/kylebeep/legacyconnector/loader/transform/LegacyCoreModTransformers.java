package org.kylebeep.legacyconnector.loader.transform;

import org.kylebeep.legacyconnector.loader.LoaderFlags;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.UnaryOperator;
import java.util.function.BiConsumer;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.transform.compat.HookReplacerChecks;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The class transformers of legacy 1.7.10 coremods, applied to legacy mod classes before translation - as
 * LaunchWrapper did when it loaded them. Coremods routinely rewrite other mods' classes: CoFH's {@code @Strippable} and
 * AE2's {@code @Integration} remove interfaces of absent mods, OpenMods and EnderCore inject interfaces, and patcher
 * mods fix API mismatches between mods. Transformers aimed at Minecraft's own classes find nothing to do (Minecraft is
 * not present here; the shim replaces it).
 *
 * <p>Coremod plugins are loaded in an isolated class loader (a stand-in {@code LaunchClassLoader} over the legacy jars,
 * with a legacy-named LaunchWrapper/FML API from {@code coremod-api.jar}) and see the production environment: SRG
 * names, {@code runtimeDeobfuscationEnabled}. A plugin or transformer that fails is skipped and logged.</p>
 */
public final class LegacyCoreModTransformers {
    private static final Logger LOG = LoggerFactory.getLogger("Legacy Connector");
    private static final String API_RESOURCE = "/META-INF/legacyconnector/coremod-api/%s";

    /** @param afterDeobf its plugin sorts after FML's deobfuscation (sorting index above 1000): it saw Minecraft's classes in SRG names */
    /** {@code mc}: the Minecraft version of the jar the transformer comes from (one class loader serves 1.6.4, 1.5.2 and 1.4.7 jars). */
    /** {@code srgSource}: the source version of a coremod hosted as 1.12.2 that names its targets by SRG id ({@link SourceCoremodNames}); null for every other one. {@code from132}: of a 1.3.2 jar ({@link Notch132View}). */
    /** {@code mcpSource}: the source version of a 1.8.9 to 1.11.2 coremod that names them otherwise and is told it runs in a development environment. */
    private record Transformer(String name, Object instance, boolean afterDeobf, String mc, Path owner, LegacyVersion srgSource, LegacyVersion mcpSource, boolean from132) {}

    /** In-memory observations of actual transformer calls, not proof of cache contents or mixin application. */
    public record TransformEvidence(Path owner, Path targetOwner, String transformer, String className, String inputSha256,
                                    String outputSha256, Status status, String finalRawSha256) {
        public enum Status { CHANGED, UNCHANGED, FAILED }
    }
    public record TransformSite(Path owner, Path targetOwner, String transformer, String className) {}

    private final List<Transformer> transformers = new ArrayList<>();
    private final Set<String> exclusions;
    private final Method transform;
    private final Map<String, Integer> failures = new HashMap<>();
    private List<StagedMixinRegistrations.Request> mixinRequests = List.of();
    private boolean captureEvidence;
    private java.util.function.Predicate<TransformSite> evidenceFilter = site -> false;
    private boolean evidenceStarted;
    private final List<TransformEvidence> evidence = new ArrayList<>();

    /** Requests captured in the isolated staging loader; the host must apply them. */
    public List<StagedMixinRegistrations.Request> mixinRequests() { return mixinRequests; }
    private Set<String> registeredConfigs = Set.of();
    /** The mixin configs the coremods' own code registered while it ran, whatever that depended on. What is not named here may still be registered later. */
    public Set<String> registeredConfigs() { return Set.copyOf(registeredConfigs); }
    public synchronized List<TransformEvidence> transformEvidence() { return List.copyOf(evidence); }
    /** Select sites before translation; absence of an observation is never proof of a successful transform. */
    public synchronized void observeOnly(java.util.function.Predicate<TransformSite> filter) {
        if (!captureEvidence) throw new IllegalStateException("coremod evidence requires staging");
        if (evidenceStarted) throw new IllegalStateException("evidence filter must be set before translation");
        evidenceFilter = java.util.Objects.requireNonNull(filter);
    }

    private MixinQueue mixinQueue;
    private LateMixinLists1710 lateMixins;

    /** Asks the mods of this set which of their mixins apply; null for an empty set and versions other than 1.12.2. */
    public MixinQueue mixinQueue() { return mixinQueue; }

    /** Asks 1.7.10 mods' late mixin loaders; null for another API flavour, or when nothing of the set runs before the translation. */
    public LateMixinLists1710 lateMixins() { return lateMixins; }

    /** The classes this set's frame computations merge (its own launch class loader); null for an empty set. */
    private CompatClassWriter.Frames frames;
    private CoremodStatics statics = new CoremodStatics();

    /** What the coremods' classes hold in their static fields. */
    CoremodStatics statics() {
        return statics;
    }


    /** This set's frames, for a caller that runs other sets' coremods on a class of this set ({@link CompatClassWriter#within}). */
    public CompatClassWriter.Frames frames() {
        return frames;
    }

    private LegacyCoreModTransformers(List<Transformer> transformers, Set<String> exclusions, Method transform) {
        this.transformers.addAll(transformers);
        this.exclusions = exclusions;
        this.transform = transform;
    }

    /**
     * Results per class and input ({@link #key}): the patched bytes, or {@link #UNCHANGED} when no transformer changed the class. A jar is
     * read twice (the hierarchy scan, then the translation); remembering unchanged results too spares the second run of every transformer
     * over every class (40 transformers in a large 1.7.10 pack), and lets {@link #remembered} answer without the lock.
     */
    private final java.util.Map<String, byte[]> results = new java.util.concurrent.ConcurrentHashMap<>();
    private static final byte[] UNCHANGED = new byte[0];
    /** Time spent in each transformer (nanoseconds, same order as {@link #transformers}) and classes run, for {@link #timingSummary}. */
    private long[] nanos;
    private long classesRun;
    /**
     * Calls of each transformer that returned (same order as {@link #transformers}), and the transformers switched off: one that has
     * thrown on its first {@link #GIVE_UP_AFTER} classes without ever returning cannot patch anything, and a failure costs an exception
     * per class (a transformer whose setup fails and retries on every call spent 21 s of a 41000-class pack).
     */
    private int[] returned;
    private final Set<Integer> gaveUp = new java.util.HashSet<>();
    private static final int GIVE_UP_AFTER = 200;

    private static String key(String name, byte[] bytes) {
        return name + ':' + bytes.length + ":" + java.util.Arrays.hashCode(bytes);
    }

    /**
     * The remembered result for a class without taking the lock: its patched bytes, {@code bytes} itself when no transformer changed it,
     * or null when it has not been run yet (or when transform evidence is being captured: {@link #apply} decides then).
     */
    public byte[] remembered(String internalName, byte[] bytes) {
        if (transformers.isEmpty()) return bytes;
        if (captureEvidence) return null;
        byte[] r = results.get(key(internalName.replace('/', '.'), bytes));
        return r == null ? null : r == UNCHANGED ? bytes : r;
    }

    /** Forgets the remembered results once every jar is translated (a later call runs the transformers again). */
    public void releaseResults() {
        results.clear();
    }

    /** The slowest transformers of this launch and their share, one line; empty when none ran. */
    public synchronized String timingSummary(int count) {
        if (nanos == null || classesRun == 0) return "";
        Integer[] order = new Integer[transformers.size()];
        for (int i = 0; i < order.length; i++) order[i] = i;
        java.util.Arrays.sort(order, (a, b) -> Long.compare(nanos[b], nanos[a]));
        long total = 0;
        for (long n : nanos) total += n;
        StringBuilder out = new StringBuilder();
        out.append(classesRun).append(" classes, ").append(total / 1_000_000).append(" ms in ").append(transformers.size()).append(" transformer(s); slowest:");
        for (int i = 0; i < Math.min(count, order.length); i++) {
            out.append(' ').append(transformers.get(order[i]).name).append(' ').append(nanos[order[i]] / 1_000_000).append(" ms");
            if (i + 1 < Math.min(count, order.length)) out.append(',');
        }
        return out.toString();
    }

    public boolean isEmpty() {
        return transformers.isEmpty();
    }

    private ShimLoader shimClasses;

    /**
     * Minecraft's classes under their obfuscated names, as class files for the coremods while they are shown these classes (null: no more). They were files of the
     * class path, and a library that follows the superclasses of the class it is shown reads them ({@code squeek.asmhelper}: BiomeTweaker failed on every one of
     * Minecraft's classes that has a superclass of Minecraft's).
     */
    void obfuscatedClasses(CoremodHookScan.OldClasses classes) {
        if (shimClasses != null) shimClasses.obfuscated = classes == null ? Map.of() : classes.classes();
        if (gameUrls != null) gameUrls.game = classes == null ? null : classes.jar();
        if (fmlRemapper == null) return;
        try {
            fmlRemapper.getField("mcc$srg").set(null, classes == null ? null : classes.srg());
        } catch (ReflectiveOperationException e) {
            LOG.debug("Legacy Connector: the coremod remapper has no SRG names: {}", e.toString());
        }
    }

    private ApiLoader gameUrls;

    /**
     * The loader of the coremod API's classes, in LaunchWrapper's place of the JVM's own class loader. That one had the Minecraft jar on its class path, and
     * coremods build a class loader of their own from its URLs to compare Minecraft's obfuscated types in their frames (Random Things): while Minecraft's
     * classes are shown it names the old client jar too. It never loads from it itself.
     */
    private static final class ApiLoader extends URLClassLoader {
        private volatile Path game;

        ApiLoader(URL api, ClassLoader parent) {
            super("legacyconnector-coremod-api", new URL[] {api}, parent);
        }

        @Override
        public URL[] getURLs() {
            URL[] own = super.getURLs();
            Path jar = game;
            if (jar == null) return own;
            try {
                URL[] all = java.util.Arrays.copyOf(own, own.length + 1);
                all[own.length] = jar.toUri().toURL();
                return all;
            } catch (java.net.MalformedURLException e) {
                return own;
            }
        }
    }

    /** The stand-in for FML's remapper: also asked for the names behind the obfuscated ones while the classes are shown. */
    private Class<?> fmlRemapper;

    /** The class names of the transformers, in their order. */
    public List<String> names() {
        return transformers.stream().map(Transformer::name).toList();
    }

    /**
     * Launcher-provided libraries that legacy coremods may use. Scala 2.10 and 2.11 are not binary compatible;
     * only expose the family corresponding to this isolated loader's Forge API.
     */
    static boolean isCoremodLibrary(String fileName, LegacyVersion api) {
        if (fileName.startsWith("scala-")) {
            boolean scala210 = fileName.startsWith("scala-library-2.10") || fileName.startsWith("scala-reflect-2.10");
            return api == LegacyVersion.V1_6_4 ? scala210 : !scala210;
        }
        return fileName.startsWith("argo-") || fileName.startsWith("trove4j-") || fileName.startsWith("lzma-")
                || fileName.startsWith("akka-actor") || fileName.startsWith("config-")
                || fileName.startsWith("vecmath-") || fileName.startsWith("jakarta.activation-");
    }

    /** The coremod API flavour a version's plugins link against: 1.7.10's, or Forge 1.6.4's (java.util.logging, getLibraryRequestClass; also 1.5.2). */
    public static LegacyVersion apiFor(LegacyVersion version) {
        return version.numericIds() ? LegacyVersion.V1_6_4 : version == LegacyVersion.V1_12_2 ? LegacyVersion.V1_12_2 : LegacyVersion.V1_7_10;
    }

    /** Versions whose coremods run: the 1.7.10 family (1.4.7 to 1.7.10) and 1.12.2. */
    public static boolean supports(LegacyVersion version) {
        return version.family() == LegacyVersion.V1_7_10 || version == LegacyVersion.V1_12_2;
    }

    /** The FML package of an API flavour: {@code cpw.mods.fml} (to 1.7.10) or {@code net.minecraftforge.fml} (1.12.2). */
    private static String fmlPackage(LegacyVersion api) {
        return api == LegacyVersion.V1_12_2 ? "net.minecraftforge.fml" : "cpw.mods.fml";
    }

    /** The cache file name of an API flavour's jar. */
    public static String apiJarName(LegacyVersion api) {
        return api == LegacyVersion.V1_6_4 ? "coremod-api-1.6.4.jar" : api == LegacyVersion.V1_12_2 ? "coremod-api-1.12.2.jar" : "coremod-api.jar";
    }

    /**
     * The transformers of every coremod among {@code jars} whose version uses the {@code api} flavour (1.7.10, or 1.6.4 and 1.5.2 together); empty when
     * there are none or loading failed. Each flavour has its own isolated class loader.
     */
    public static LegacyCoreModTransformers load(List<LegacyJar> jars, Path cacheDir, Path gameDir, String side, Path runtimeJar, LegacyVersion api) {
        return load(jars, cacheDir, gameDir, side, runtimeJar, api, null, false);
    }

    /** The optional adapter receives actual plugin instances before sorting. Capturing requests is opt-in:
     * the caller must arrange host-side registration of every returned request. */
    public static LegacyCoreModTransformers load(List<LegacyJar> jars, Path cacheDir, Path gameDir, String side, Path runtimeJar, LegacyVersion api,
            BiConsumer<List<Object>, ClassLoader> earlyHook, boolean captureMixinRequests) {
        return load(jars, cacheDir, gameDir, side, runtimeJar, api, earlyHook, captureMixinRequests, name -> true);
    }

    /** Restrict mixin-call capture to explicitly selected original coremod classes. */
    public static LegacyCoreModTransformers load(List<LegacyJar> jars, Path cacheDir, Path gameDir, String side, Path runtimeJar, LegacyVersion api,
            BiConsumer<List<Object>, ClassLoader> earlyHook, boolean captureMixinRequests, java.util.function.Predicate<String> captureClass) {
        return load(jars, cacheDir, gameDir, side, runtimeJar, api, earlyHook, captureMixinRequests, captureClass, null);
    }

    /** The optional callback runs after a plugin's own injectData completes in the original loader. */
    public static LegacyCoreModTransformers load(List<LegacyJar> jars, Path cacheDir, Path gameDir, String side, Path runtimeJar, LegacyVersion api,
            BiConsumer<List<Object>, ClassLoader> earlyHook, boolean captureMixinRequests, java.util.function.Predicate<String> captureClass,
            java.util.function.BiFunction<Object, ClassLoader, List<String>> completedHook) {
        return load(jars, cacheDir, gameDir, side, runtimeJar, api, earlyHook, captureMixinRequests, captureClass, completedHook, null);
    }

    /** The selected bundled library paths are those actually admitted for this launch; null is for standalone probes. */
    public static LegacyCoreModTransformers load(List<LegacyJar> jars, Path cacheDir, Path gameDir, String side, Path runtimeJar, LegacyVersion api,
            BiConsumer<List<Object>, ClassLoader> earlyHook, boolean captureMixinRequests, java.util.function.Predicate<String> captureClass,
            java.util.function.BiFunction<Object, ClassLoader, List<String>> completedHook, Set<Path> selectedLibraries) {
        java.util.Objects.requireNonNull(captureClass);
        List<StagedMixinRegistrations.Request> requests = new ArrayList<>();
        Set<String> registeredConfigs = StagedMixins.note();
        List<LegacyJar> legacy = jars.stream().filter(j -> supports(j.version) && apiFor(j.version) == api).toList();
        List<LegacyJar> coremods = legacy.stream().filter(j -> j.coreModClass != null && !j.coreModClass.isBlank()).toList();
        // jars whose own classes register a transformer when they load, coremod or not (Immibis Core 57 and later are ordinary mods)
        Map<LegacyJar, List<StaticRegistration>> selfRegistered = new java.util.LinkedHashMap<>();
        for (LegacyJar j : legacy) {
            if (!coremods.contains(j) && !holdsTransformer(j.path)) continue;
            List<StaticRegistration> found = staticTransformerRegistrations(j.path);
            if (!found.isEmpty()) selfRegistered.put(j, found);
        }
        // tweakers the manifests name, in FML's order: by TweakOrder, else as the jars were found
        List<LegacyJar> tweaked = legacy.stream().filter(j -> j.ownTweaker() != null).sorted(Comparator.comparingInt(j -> j.tweakOrder)).toList();
        // jars that need the class loader only: the code that lists their mixins is asked over it
        LegacyJar asking = !coremods.isEmpty() || !tweaked.isEmpty() || !selfRegistered.isEmpty() || api != LegacyVersion.V1_7_10 ? null
                : legacy.stream().filter(j -> j.version == api && LateMixinLists1710.asks(j.path)).findFirst().orElse(null);
        if (coremods.isEmpty() && tweaked.isEmpty() && selfRegistered.isEmpty() && asking == null) return empty();
        LegacyVersion lead = (!coremods.isEmpty() ? coremods.get(0) : !tweaked.isEmpty() ? tweaked.get(0) : asking != null ? asking : selfRegistered.keySet().iterator().next()).version;
        LegacyStdout.install(); // their raw prints become log lines, as under FML (launchers read the console as log events)
        try {
            Path apiJar = cacheDir.resolve(apiJarName(api));
            String apiResource = API_RESOURCE.formatted(api.id());
            var embeddedApi = org.kylebeep.legacyconnector.loader.EmbeddedJar.find(apiResource);
            if (embeddedApi == null) {
                LOG.warn("Legacy Connector: {} is missing; legacy coremod transformers are not applied", apiResource);
                return empty();
            }
            embeddedApi.extract(apiJar);
            System.setProperty("java.awt.headless", "true");
            if (side != null) LoaderFlags.SIDE.set(side);
            ClassLoader parent = HostClassFiles.of(LegacyCoreModTransformers.class.getClassLoader(), LegacyCoreModTransformers.class.getModule().getLayer());
            ApiLoader apiLoader = new ApiLoader(apiJar.toUri().toURL(), parent);
            Path runtimeClasses = runtimeJar != null ? runtimeJar
                    : LoaderFlags.RUNTIME_CLASSES.get() != null ? Path.of(LoaderFlags.RUNTIME_CLASSES.get()) : null;
            ClassLoader fml = runtimeClasses == null ? apiLoader : new ShimLoader(runtimeClasses, apiLoader, api);
            if (fml instanceof ShimLoader shim) {
                java.util.Set<Path> running = new java.util.LinkedHashSet<>();
                for (LegacyJar j : coremods) running.add(j.path);
                for (LegacyJar j : tweaked) running.add(j.path);
                for (LegacyJar j : selfRegistered.keySet()) running.add(j.path);
                shim.modJars = List.copyOf(running);
            }
            List<URL> urls = new ArrayList<>();
            for (LegacyJar j : legacy) urls.add(j.path.toUri().toURL());
            // Only admit selected files in a game launch: stale libraries in the cache need not
            // have been chosen by BundledLibraries for the current mod set.
            if (selectedLibraries != null) {
                for (Path lib : selectedLibraries.stream().sorted().toList())
                    if (isCoremodLibrary(lib.getFileName().toString(), api) && Files.isRegularFile(lib)) urls.add(lib.toUri().toURL());
            } else {
                try (var dirs = Files.list(cacheDir)) {
                    for (Path dir : dirs.filter(d -> Files.isDirectory(d) && d.getFileName().toString().startsWith("libs-")).toList()) {
                        try (var libs = Files.list(dir)) {
                            for (Path lib : libs.filter(f -> isCoremodLibrary(f.getFileName().toString(), api) && f.toString().endsWith(".jar")).toList()) urls.add(lib.toUri().toURL());
                        }
                    }
                }
            }
            Class<?> lclClass = apiLoader.loadClass("net.minecraft.launchwrapper.LaunchClassLoader");
            LegacyVersion renameVersion = api == LegacyVersion.V1_6_4 ? lead : null;
            lclClass.getField("mcc$definer").set(null, (UnaryOperator<byte[]>) b -> {
                byte[] transformed = HookReplacerChecks.lenient(
                        CoremodPresenceProbe.rewrite(forwardRenames(modernizeApi(DependencyLoaderStubs.applyToBytes(b)), renameVersion)));
                if (captureMixinRequests && captureClass.test(new ClassReader(transformed).getClassName())) transformed = StagedMixinRegistrations.redirect(transformed);
                transformed = CoremodMixinBootstrap.quiet(transformed);
                return api == LegacyVersion.V1_12_2 ? MixinQueue.answers(transformed) : transformed;
            });
            CoremodStatics statics = new CoremodStatics();
            lclClass.getField("mcc$marker").set(null, (UnaryOperator<byte[]>) CoremodStatics::mark);
            lclClass.getField("mcc$onInitialised").set(null, (java.util.function.Consumer<Class<?>>) statics::initialised);
            Class<?> lclImpl = api == LegacyVersion.V1_6_4 ? apiLoader.loadClass("cpw.mods.fml.relauncher.RelaunchClassLoader") : lclClass;
            URLClassLoader lcl = (URLClassLoader) lclImpl.getConstructor(URL[].class, ClassLoader.class)
                    .newInstance(urls.toArray(URL[]::new), fml);
            lclClass.getMethod("mcc$setKnownParentClass", java.util.function.Predicate.class).invoke(lcl,
                    (java.util.function.Predicate<String>) name -> fml instanceof ShimLoader shim && shim.canProbe(name));
            if ("SERVER".equals(side)) lclClass.getMethod("mcc$setClassFiles", UnaryOperator.class).invoke(lcl, (UnaryOperator<byte[]>) ListingHooks::forServer);
            lclClass.getMethod("mcc$setVanillaStubs", java.util.function.Function.class).invoke(lcl,
                    VanillaClassStubs.forVersion(lead.id()));
            // Forge 1.12 plugins bootstrap SpongePowered Mixin (MixinBooter and mixin-only coremods): their copy lives in the isolated loader, the game's own is not theirs to drive
            if (api == LegacyVersion.V1_12_2) lclClass.getMethod("mcc$isolate", String.class).invoke(lcl, "org.spongepowered.");
            openLegacyReflectionPackages(lcl);
            CompatClassWriter.Frames frames = CompatClassWriter.framesLoader(lcl, api);
            Class<?> launch = apiLoader.loadClass("net.minecraft.launchwrapper.Launch");
            launch.getField("classLoader").set(null, lcl);
            String fmlPkg = fmlPackage(api);
            apiLoader.loadClass(fmlPkg + ".relauncher.FMLLaunchHandler").getMethod("mcc$setClassLoader", Object.class).invoke(null, lcl);
            apiLoader.loadClass(fmlPkg + ".relauncher.FMLInjectionData").getField("mcVersion").set(null, lead.id());
            launch.getField("minecraftHome").set(null, gameDir.toFile());
            Set<String> handedOut = java.util.concurrent.ConcurrentHashMap.newKeySet();
            installUnmapper(apiLoader, api, lead.id(), handedOut);
            @SuppressWarnings("unchecked")
            Map<String, Object> blackboard = (Map<String, Object>) launch.getField("blackboard").get(null);
            blackboard.put("fml.deobfuscatedEnvironment", Boolean.FALSE);
            // LaunchWrapper's own entries: plugins read (and add to) the tweaker lists without a null check
            blackboard.putIfAbsent("TweakClasses", new java.util.ArrayList<String>());
            blackboard.putIfAbsent("Tweaks", new java.util.ArrayList<Object>());
            blackboard.putIfAbsent("ArgumentList", new java.util.ArrayList<String>());

            if (api == LegacyVersion.V1_12_2) MixinQueue.loading(legacy, api.id());
            Class<?> pluginType = apiLoader.loadClass(fmlPkg + ".relauncher.IFMLLoadingPlugin");
            Class<? extends java.lang.annotation.Annotation> sortingIndex = annotation(apiLoader, fmlPkg, "SortingIndex");
            Class<? extends java.lang.annotation.Annotation> exclusionsAnn = annotation(apiLoader, fmlPkg, "TransformerExclusions");
            @SuppressWarnings("unchecked")
            Set<String> exclusions = (Set<String>) lclClass.getMethod("mcc$transformerExclusions").invoke(lcl);
            Method addExclusion = lclClass.getMethod("addTransformerExclusion", String.class);
            Method bootstrapTarget = lclClass.getMethod("mcc$bootstrapTarget", String.class);
            Method bootstrapAdd = lclClass.getMethod("mcc$addBootstrapTransformer", apiLoader.loadClass("net.minecraft.launchwrapper.IClassTransformer"));
            Method bootstrapBegin = lclClass.getMethod("mcc$beginBootstrap", java.util.concurrent.atomic.AtomicBoolean.class);
            Method bootstrapEnd = lclClass.getMethod("mcc$endBootstrap");
            Method bootstrapCancel = lclClass.getMethod("mcc$cancelBootstrap", java.util.concurrent.atomic.AtomicBoolean.class);
            Method bootstrapBusy = lclClass.getMethod("mcc$busyBootstrapTransformers");

            // FML handed an ArrayList (MysteriumLib casts "coremodList" to ArrayList)
            ArrayList<String> coremodNames = new ArrayList<>(coremods.stream().map(j -> j.coreModClass.trim()).toList());
            Class<?> transformerType = apiLoader.loadClass("net.minecraft.launchwrapper.IClassTransformer");
            Method transform = transformerType.getMethod("transform", String.class, String.class, byte[].class);
            // As FML: every plugin is constructed first (in discovery order); then, by sorting index, each one's
            // transformers are created and its injectData runs (plugins check each other's state there).
            List<Plugin> plugins = new ArrayList<>();
            // what a plugin gives the class loader itself (Launch.classLoader.registerTransformer(...) in its constructor or injectData) runs like the named ones
            Method registered = lclClass.getMethod("getTransformers");
            Set<Object> collected = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            Map<LegacyJar, List<Object>> atConstruction = new java.util.IdentityHashMap<>(), tweakers = new java.util.IdentityHashMap<>();
            for (LegacyJar jar : coremods) {
                String pluginClass = jar.coreModClass.trim();
                if (MixinQueue.booter(pluginClass)) continue;
                Plugin p = timed(pluginClass, jar, lcl, () -> {
                    addExclusion.invoke(lcl, pluginClass);
                    Class<?> cls = Class.forName(pluginClass, true, lcl);
                    if (!pluginType.isAssignableFrom(cls)) return null;
                    var ex = cls.getAnnotation(exclusionsAnn);
                    if (ex != null) for (String e : (String[]) exclusionsAnn.getMethod("value").invoke(ex)) if (!e.isEmpty()) addExclusion.invoke(lcl, e);
                    var si = cls.getAnnotation(sortingIndex);
                    int index = si == null ? 0 : (Integer) sortingIndex.getMethod("value").invoke(si);
                    return new Plugin(jar, index, cls.getDeclaredConstructor().newInstance());
                });
                if (p != null) plugins.add(p);
                atConstruction.put(jar, newlyRegistered(registered, lcl, collected));
                tweakers.put(jar, queuedTweakers(blackboard, lcl));
                // A plugin may add other plugins to FML's CoreModManager.loadPlugins while it is constructed (CodeChickenCore's deobfuscation plugin): they join the set
                if (p != null) drainInjectedPlugins(apiLoader, fmlPkg, jar, plugins, pluginType);
            }
            if (earlyHook != null) {
                try {
                    earlyHook.accept(plugins.stream().map(Plugin::instance).toList(), lcl);
                } catch (Throwable e) {
                    LOG.warn("Legacy Connector: coremod early staging hook failed: {}", rootChain(e));
                }
            }
            plugins.sort(Comparator.comparingInt(Plugin::index));
            record Loaded(String jar, List<Transformer> transformers) {}
            List<Loaded> loaded = new ArrayList<>();
            Map<LegacyJar, LegacyVersion> srgSources = new java.util.IdentityHashMap<>();
            Map<LegacyJar, LegacyVersion> mcpSources = new java.util.IdentityHashMap<>();
            Map<LegacyJar, SourceCoremodNames.Kind> kinds = new java.util.IdentityHashMap<>();
            Map<LegacyJar, List<Object>> containers = new LinkedHashMap<>();
            for (LegacyJar jar : coremods) {
                SourceCoremodNames.Kind kind = SourceCoremodNames.kind(jar);
                kinds.put(jar, kind);
                if (kind == SourceCoremodNames.Kind.SRG_ID) srgSources.put(jar, jar.sourceVersion);
                else if (jar.sourceVersion != null && jar.sourceVersion.isSourceOn1122()) mcpSources.put(jar, jar.sourceVersion);
            }
            for (Plugin p : plugins) {
                LegacyJar jar = p.jar();
                var bootstrapPermit = new java.util.concurrent.atomic.AtomicBoolean(true);
                List<StagedMixinRegistrations.Request> pluginRequests = new ArrayList<>();
                Loaded l = timed(jar.coreModClass.trim(), jar, lcl, () -> {
                    bootstrapBegin.invoke(lcl, bootstrapPermit);
                    if (captureMixinRequests) StagedMixinRegistrations.begin(jar.path, pluginRequests);
                    try {
                    String[] names;
                    // Some plugins use a class literal in this callback, defining their next
                    // transformer before they return its name. Earlier transformers must see it.
                    bootstrapTarget.invoke(lcl, "*");
                    try { names = (String[]) pluginType.getMethod("getASMTransformerClass").invoke(p.instance()); }
                    finally { bootstrapTarget.invoke(lcl, (Object) null); }
                    List<Transformer> created = new ArrayList<>();
                    if (names != null) for (String name : names) {
                        if (name == null || name.isBlank()) continue;
                        try {
                            String transformerName = name.trim();
                            Object instance;
                            bootstrapTarget.invoke(lcl, transformerName);
                            try { instance = Class.forName(transformerName, true, lcl).getDeclaredConstructor().newInstance(); }
                            finally { bootstrapTarget.invoke(lcl, (Object) null); }
                            if (transformerType.isInstance(instance)) {
                                created.add(new Transformer(transformerName, instance, p.index() > 1000, jar.version.id(), jar.path, srgSources.get(jar), mcpSources.get(jar), jar.sourceVersion == LegacyVersion.V1_3_2));
                                bootstrapAdd.invoke(lcl, instance);
                            }
                        } catch (Throwable e) {
                            LOG.warn("Legacy Connector: class transformer {} of {} could not be created and is skipped: {}", name, jar.fileName(), rootChain(e));
                            if (e instanceof StackOverflowError || e.getCause() instanceof StackOverflowError) LOG.warn("Legacy Connector: {} overflowed the stack in: {}", name, loopFrames(e instanceof StackOverflowError ? e : e.getCause()));
                        }
                    }
                    if (api == LegacyVersion.V1_12_2) {
                        Class<?> manager = apiLoader.loadClass(fmlPkg + ".relauncher.CoreModManager");
                        manager.getMethod("mcc$recordTransformers", pluginType, java.io.File.class, List.class)
                                .invoke(null, p.instance(), jar.path.toFile(), created.stream().map(Transformer::name).toList());
                    }
                    Map<String, Object> data = new HashMap<>();
                    data.put("mcLocation", gameDir.toFile());
                    data.put("coremodList", coremodNames);
                    data.put("runtimeDeobfuscationEnabled", obfuscatedNames(jar, kinds.get(jar)));
                    data.put("coremodLocation", jar.path.toFile());
                    data.put("classLoader", lcl);   // FML 1.5.2 handed the RelaunchClassLoader to the plugin (CodeChickenCore keeps it)
                    pluginType.getMethod("injectData", Map.class).invoke(p.instance(), data);
                    if (completedHook != null) {
                        for (String config : completedHook.apply(p.instance(), lcl)) {
                            if (config == null || config.isBlank()) throw new IllegalStateException("empty completed coremod configuration");
                            pluginRequests.add(new StagedMixinRegistrations.Request(jar.path, config));
                        }
                    }
                    // FML constructed the plugin's mod container before any class was transformed; transformers rely on
                    // what its constructor sets up (loggers, shared state).
                    try {
                        String containerClass = (String) pluginType.getMethod("getModContainerClass").invoke(p.instance());
                        if (containerClass != null && !containerClass.isBlank()) {
                            Object container = Class.forName(containerClass.trim(), true, lcl).getDeclaredConstructor().newInstance();
                            containers.computeIfAbsent(jar, k -> new ArrayList<>()).add(container);
                        }
                    } catch (Throwable e) {
                        LOG.warn("Legacy Connector: mod container of {} could not be created: {}", jar.fileName(), cause(e).toString());
                    }
                    List<Object> own = new ArrayList<>(atConstruction.getOrDefault(jar, List.of()));
                    atConstruction.remove(jar);
                    own.addAll(newlyRegistered(registered, lcl, collected));
                    for (Object instance : own) {
                        created.add(new Transformer(instance.getClass().getName(), instance, p.index() > 1000, jar.version.id(), jar.path, srgSources.get(jar), mcpSources.get(jar), jar.sourceVersion == LegacyVersion.V1_3_2));
                    }
                    List<Object> queued = new ArrayList<>(tweakers.getOrDefault(jar, List.of()));
                    tweakers.remove(jar);
                    queued.addAll(queuedTweakers(blackboard, lcl));
                    for (Object tweaker : queued) {
                        int order = tweakerOrder(apiLoader, fmlPkg, tweaker.getClass().getName());
                        try {
                            runTweaker(tweaker, gameDir, lcl);
                        } catch (Throwable e) {
                            LOG.warn("Legacy Connector: tweaker {} of {} failed: {}", tweaker.getClass().getName(), jar.fileName(), rootChain(e));
                        }
                        for (Object instance : newlyRegistered(registered, lcl, collected)) {
                            created.add(new Transformer(instance.getClass().getName(), instance, order > 1000, jar.version.id(), jar.path, srgSources.get(jar), mcpSources.get(jar), jar.sourceVersion == LegacyVersion.V1_3_2));
                        }
                    }
                    return new Loaded(jar.fileName(), created);
                    } finally {
                        if (captureMixinRequests) StagedMixinRegistrations.end();
                        bootstrapEnd.invoke(lcl);
                    }
                });
                if (l != null) {
                    loaded.add(l);
                    requests.addAll(pluginRequests);
                    for (Transformer transformer : l.transformers()) bootstrapAdd.invoke(lcl, transformer.instance());
                } else bootstrapCancel.invoke(lcl, bootstrapPermit);
            }
            for (LegacyJar jar : tweaked) {
                String tweakerClass = jar.ownTweaker();
                var permit = new java.util.concurrent.atomic.AtomicBoolean(true);
                Loaded l = timed(tweakerClass, jar, lcl, () -> {
                    bootstrapBegin.invoke(lcl, permit);
                    Map<Object, Object> properties = new HashMap<>(System.getProperties());
                    try {
                        runTweaker(Class.forName(tweakerClass, true, lcl).getDeclaredConstructor().newInstance(), gameDir, lcl);
                        List<Transformer> created = new ArrayList<>();
                        for (Object instance : newlyRegistered(registered, lcl, collected)) {
                            created.add(new Transformer(instance.getClass().getName(), instance, jar.tweakOrder > 1000, jar.version.id(), jar.path, srgSources.get(jar), mcpSources.get(jar), false));
                        }
                        return new Loaded(jar.fileName(), created);
                    } finally {
                        forgetProperties(properties, tweakerClass);
                        bootstrapEnd.invoke(lcl);
                    }
                });
                if (l != null) {
                    loaded.add(l);
                    for (Transformer transformer : l.transformers()) bootstrapAdd.invoke(lcl, transformer.instance());
                } else bootstrapCancel.invoke(lcl, permit);
            }
            // This bootstrap reproduces the 1.7.10 AE2 rv3 integration transformer's
            // pre-init config, not the unrelated 1.12.2 AE2 coremod API.
            if (api == LegacyVersion.V1_7_10) Ae2CoremodConfig.prepare(lcl, gameDir);
            @SuppressWarnings("unchecked")
            Set<Object> busyBootstrap = (Set<Object>) bootstrapBusy.invoke(lcl);
            List<Transformer> out = new ArrayList<>();
            Map<String, String> owners = new LinkedHashMap<>();
            for (Loaded l : loaded) {
                for (Transformer tr : l.transformers()) {
                    if (busyBootstrap.contains(tr.instance())) {
                        LOG.warn("Legacy Connector: transformer {} is still preparing a timed-out coremod and is skipped", tr.name());
                        continue;
                    }
                    out.add(tr);
                    owners.put(tr.name(), l.jar());
                }
            }
            // FML registered the class a plugin names in getAccessTransformerClass as one more class transformer, right behind its deobfuscation. Mostly it is a rules
            // file for FML's AccessTransformer (nothing to do: the shim is public), but some coremods bring all their patches this way (Astral Sorcery).
            int behindDeobf = 0;
            while (behindDeobf < out.size() && !out.get(behindDeobf).afterDeobf()) behindDeobf++;
            for (Plugin p : plugins) {
                LegacyJar jar = p.jar();
                Transformer late = timed(jar.coreModClass.trim(), jar, lcl, () -> {
                    String name;
                    try {
                        name = (String) pluginType.getMethod("getAccessTransformerClass").invoke(p.instance());
                    } catch (NoSuchMethodException olderForge) {
                        return null;
                    }
                    if (name == null || name.isBlank()) return null;
                    String transformerName = name.trim().replace('/', '.');
                    try {
                        Class<?> cls = Class.forName(transformerName, true, lcl);
                        if (!transformerType.isAssignableFrom(cls) || cls.getMethod("transform", String.class, String.class, byte[].class).getDeclaringClass().getName()
                                .startsWith(fmlPkg + ".common.asm.transformers.")) return null;
                        return new Transformer(transformerName, cls.getDeclaredConstructor().newInstance(), true, jar.version.id(), jar.path, srgSources.get(jar), mcpSources.get(jar), false);
                    } catch (Throwable e) {
                        LOG.warn("Legacy Connector: access transformer class {} of {} could not be created and is skipped: {}", transformerName, jar.fileName(), rootChain(e));
                        return null;
                    }
                });
                if (late == null || out.stream().anyMatch(o -> o.name().equals(late.name()))) continue;
                out.add(behindDeobf++, late);
                owners.put(late.name(), jar.fileName());
            }
            // Transformers a mod registers itself ({@code Launch.classLoader.registerTransformer(X.class.getName())} in a static initialiser, which FML 1.5
            // ran while loading the mod's classes: Immibis Core's trait injection). The initialiser itself touches the game (it cannot run here), so
            // its constant parts are replayed: the registered transformer classes, and the constant pairs it puts into static maps.
            try {
                for (var self : selfRegistered.entrySet()) {
                    LegacyJar jar = self.getKey();
                    for (StaticRegistration reg : self.getValue()) {
                        timed(reg.holder(), jar, lcl, () -> {
                            for (String[] put : reg.puts()) {
                                try {
                                    @SuppressWarnings("unchecked")
                                    Map<Object, Object> map = (Map<Object, Object>) Class.forName(put[0], true, lcl).getField(put[1]).get(null);
                                    map.put(Class.forName(put[2], true, lcl), Class.forName(put[3], true, lcl));
                                } catch (Throwable e) {
                                    LOG.warn("Legacy Connector: {} of {}: a registration of the static initialiser could not be replayed: {}", reg.holder(), jar.fileName(), rootChain(e));
                                }
                            }
                            for (String name : reg.transformers()) {
                                try {
                                    Object instance = Class.forName(name, true, lcl).getDeclaredConstructor().newInstance();
                                    if (transformerType.isInstance(instance) && out.stream().noneMatch(o -> o.name().equals(name))) {
                                        out.add(new Transformer(name, instance, reg.afterDeobf(), jar.version.id(), jar.path, srgSources.get(jar), mcpSources.get(jar), jar.sourceVersion == LegacyVersion.V1_3_2));
                                        owners.put(name, jar.fileName());
                                    }
                                } catch (Throwable e) {
                                    LOG.warn("Legacy Connector: class transformer {} registered by {} could not be created and is skipped: {}", name, reg.holder(), rootChain(e));
                                }
                            }
                            return null;
                        });
                    }
                }
            } catch (Throwable e) {
                LOG.warn("Legacy Connector: transformers registered by mod classes could not be collected: {}", rootChain(e));
            }
            for (Plugin p : plugins) EarlyMixinLoaders1122.queued(p.instance(), StagedMixins::note);
            replayTransformerLookups(out, legacy, lcl);
            if (api == LegacyVersion.V1_12_2 && !out.isEmpty()) sendConstruction(containers, legacy, lcl);
            replayConstructionCalls(legacy, lcl);
            LegacyLogParts.sweep(); // plugins attach 1.7.10-era log filters; they would stop the launch
            if (!out.isEmpty()) LOG.info("Legacy Connector: applying {} legacy coremod class transformer(s): {}", out.size(), owners);
            LegacyCoreModTransformers result = new LegacyCoreModTransformers(out, exclusions, transform);
            result.mixinRequests = List.copyOf(requests);
            result.registeredConfigs = registeredConfigs;
            result.frames = frames;
            result.statics = statics;
            result.gameUrls = apiLoader;
            result.fmlRemapper = apiLoader.loadClass(remapperClass(api));
            result.shimClasses = fml instanceof ShimLoader shim ? shim : null;
            if (api == LegacyVersion.V1_12_2) {
                @SuppressWarnings("unchecked")
                UnaryOperator<byte[]> definer = (UnaryOperator<byte[]>) lclClass.getField("mcc$definer").get(null);
                result.mixinQueue = new MixinQueue(lcl, (name, bytes) -> definer.apply(result.apply(name.replace('.', '/'), bytes)));
            } else if (api == LegacyVersion.V1_7_10) {
                @SuppressWarnings("unchecked")
                UnaryOperator<byte[]> definer = (UnaryOperator<byte[]>) lclClass.getField("mcc$definer").get(null);
                result.lateMixins = new LateMixinLists1710(lcl, (name, bytes) -> definer.apply(result.apply(name.replace('.', '/'), bytes)));
            }
            result.handedOut = handedOut;
            result.mixed132 = mixed132(legacy);
            result.captureEvidence = captureMixinRequests;
            return result;
        } catch (Throwable e) {
            LOG.warn("Legacy Connector: legacy coremod transformers are not applied", e);
            return empty();
        }
    }

    private static String remapperClass(LegacyVersion api) {
        return (api == LegacyVersion.V1_12_2 ? "net.minecraftforge.fml" : "cpw.mods.fml") + ".common.asm.transformers.deobf.FMLDeobfuscatingRemapper";
    }

    /** FML's remapper unmaps SRG class names to the obfuscated ones; the stand-in does so for the version's notch table (see {@code FMLDeobfuscatingRemapper.mcc$unmapper}). */
    private static void installUnmapper(ClassLoader apiLoader, LegacyVersion api, String mc, Set<String> handedOut) {
        try {
            var notch = org.kylebeep.legacyconnector.loader.mapping.NotchNames.get(mc);
            if (notch.isEmpty()) return;
            apiLoader.loadClass(remapperClass(api)).getField("mcc$unmapper").set(null, (UnaryOperator<String>) name -> {
                String obf = notch.notchClass(name);
                if (obf != null) handedOut.add(obf);
                return obf;
            });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.debug("Legacy Connector: the coremod remapper has no notch names: {}", e.toString());
        }
    }

    /**
     * Whether a jar's coremod is told it runs on the obfuscated game ({@code runtimeDeobfuscationEnabled}), so that it writes the version's notch names. A source
     * version hosted as 1.12.2 (1.8.9 to 1.11.2) is not: its notch names are those of its own Minecraft, not of the 1.12.2 table the loader has, so a name such as
     * 1.9.4's {@code buh} (RenderPlayer) would be read as 1.12.2's {@code buh} (ParticleTotem). Such a coremod writes MCP names, which the jar's own name
     * chain (source version to 1.12.2) translates like every other reference of the jar. One that names its targets by SRG id
     * ({@link SourceCoremodNames}) is told the truth: those ids are the ones the shown classes and the jar's own classes have. A 1.7.2 coremod (hosted as 1.7.10)
     * is told otherwise only when it writes obfuscated names.
     */
    static boolean obfuscatedNames(LegacyJar jar, SourceCoremodNames.Kind kind) {
        if (kind == SourceCoremodNames.Kind.SRG_ID || jar.sourceVersion == null) return true;
        return !jar.sourceVersion.isSourceOn1122() && !(jar.sourceVersion == LegacyVersion.V1_7_2 && kind == SourceCoremodNames.Kind.NOTCH);
    }

    /**
     * The tweakers coremod plugins queued since the last call, taken off LaunchWrapper's lists: class names in {@code TweakClasses}, instances in {@code Tweaks}.
     * LaunchWrapper ran them once the plugins were set up; some register the coremod's class transformer there (Chocolate Quest Repoured). Mixin's and FML's
     * own are left out: their work is done here.
     */
    static List<Object> queuedTweakers(Map<String, Object> blackboard, ClassLoader loader) {
        List<Object> out = new ArrayList<>();
        for (String key : new String[] {"Tweaks", "TweakClasses"}) {
            if (!(blackboard.get(key) instanceof List<?> list) || list.isEmpty()) continue;
            for (Object o : List.copyOf(list)) {
                String name = o instanceof String n ? n : o.getClass().getName();
                if (name.startsWith("org.spongepowered.") || name.startsWith("net.minecraftforge.fml.") || name.startsWith("cpw.mods.")) continue;
                list.remove(o);
                try {
                    out.add(o instanceof String ? Class.forName(name, true, loader).getDeclaredConstructor().newInstance() : o);
                } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                    LOG.warn("Legacy Connector: tweaker {} queued by a coremod could not be created: {}", name, rootChain(e));
                }
            }
        }
        return out;
    }

    /** LaunchWrapper's calls on a tweaker, in its order. */
    static void runTweaker(Object tweaker, Path gameDir, ClassLoader loader) throws Throwable {
        for (Method m : tweaker.getClass().getMethods()) {
            if (!m.getName().equals("acceptOptions") || m.getParameterCount() != 4) continue;
            m.setAccessible(true);
            m.invoke(tweaker, new ArrayList<String>(), gameDir.toFile(), gameDir.resolve("assets").toFile(), null);
            break;
        }
        for (Method m : tweaker.getClass().getMethods()) {
            if (!m.getName().equals("injectIntoClassLoader") || m.getParameterCount() != 1) continue;
            m.setAccessible(true);
            m.invoke(tweaker, loader);
            return;
        }
    }

    /**
     * Takes back the system properties a tweaker's own package names (they start with it): it is run a second time for the running game
     * ({@code CoreModPlugins}), and must find the state it found in the original.
     */
    private static void forgetProperties(Map<Object, Object> before, String tweaker) {
        int dot = tweaker.lastIndexOf('.');
        if (dot <= 0) return;
        for (String name : System.getProperties().stringPropertyNames()) {
            if (!name.startsWith(tweaker.substring(0, dot + 1))) continue;
            if (before.get(name) instanceof String old) System.setProperty(name, old);
            else System.clearProperty(name);
        }
    }

    /** The place a plugin gave its tweaker in FML's {@code CoreModManager.tweakSorting}; above 1000 it runs after the names are SRG names. */
    private static int tweakerOrder(ClassLoader apiLoader, String fmlPkg, String tweaker) {
        try {
            java.lang.reflect.Field field = apiLoader.loadClass(fmlPkg + ".relauncher.CoreModManager").getDeclaredField("tweakSorting");
            field.setAccessible(true);
            return ((Map<?, ?>) field.get(null)).get(tweaker) instanceof Integer i ? i : 0;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return 0; // this API flavour has no such list
        }
    }

    private record Plugin(LegacyJar jar, int index, Object instance) {}

    /** Moves the wrappers plugins added to {@code CoreModManager.loadPlugins} into the plugin list (each counts as belonging to the jar that added it). */
    private static void drainInjectedPlugins(ClassLoader apiLoader, String fmlPkg, LegacyJar jar, List<Plugin> plugins, Class<?> pluginType) {
        try {
            Class<?> manager = apiLoader.loadClass(fmlPkg + ".relauncher.CoreModManager");
            java.lang.reflect.Field field = manager.getDeclaredField("loadPlugins");
            field.setAccessible(true);
            List<?> list = (List<?>) field.get(null);
            if (list == null || list.isEmpty()) return;
            for (Object wrapper : new ArrayList<>(list)) {
                Class<?> wc = wrapper.getClass();
                Object instance = wc.getField("coreModInstance").get(wrapper);
                int index = wc.getField("sortIndex").getInt(wrapper);
                if (instance != null && instance.getClass().getClassLoader() != apiLoader && pluginType.isInstance(instance) && plugins.stream().noneMatch(o -> o.instance() == instance)) {
                    plugins.add(new Plugin(jar, index, instance));
                }
            }
            list.removeIf(w -> {
                try {
                    return w.getClass().getField("coreModInstance").get(w).getClass().getClassLoader() != apiLoader;
                } catch (ReflectiveOperationException e) {
                    return false;
                }
            });
        } catch (ClassNotFoundException | NoSuchFieldException e) {
            // this API flavour has no plugin list
        } catch (Throwable e) {
            LOG.warn("Legacy Connector: plugins added by {} to the coremod manager could not be taken over: {}", jar.fileName(), rootChain(e));
        }
    }

    /** The transformers in the class loader's own list that no plugin has been given yet, in the order they were registered; {@code collected} remembers them. */
    static List<Object> newlyRegistered(Method getTransformers, Object classLoader, Set<Object> collected) throws ReflectiveOperationException {
        List<Object> out = new ArrayList<>();
        for (Object t : new ArrayList<>((List<?>) getTransformers.invoke(classLoader))) if (collected.add(t)) out.add(t);
        return out;
    }

    /** The coremods' containers that read the mods' annotations at construction get them before the first class is transformed. */
    private static void sendConstruction(Map<LegacyJar, List<Object>> containers, List<LegacyJar> jars, ClassLoader lcl) throws InterruptedException {
        Object[] table = new Object[1];
        for (var e : containers.entrySet()) {
            for (Object container : e.getValue()) {
                timed(container.getClass().getName(), e.getKey(), lcl, () -> {
                    try {
                        List<Method> handlers = CoremodConstruction.handlers(container.getClass());
                        if (handlers.isEmpty()) return null;
                        if (table[0] == null) table[0] = CoremodConstruction.table(jars.stream().map(j -> j.path).toList(), lcl);
                        CoremodConstruction.send(container, handlers, table[0]);
                        LOG.info("Legacy Connector: the container of {} read the mods' annotations before the first class", e.getKey().fileName());
                    } catch (Throwable t) {
                        LOG.warn("Legacy Connector: the container of {} failed at construction; what its transformers take from the mods' annotations is missing: {}", e.getKey().fileName(), rootChain(t));
                    }
                    return null;
                });
            }
        }
    }

    /** What the mods register with these transformers while they are constructed ({@link CoremodConstructionCalls}): FML loaded the classes to patch after that. */
    private static Set<String> listedIds(List<LegacyJar> jars) {
        Set<String> modIds = new java.util.HashSet<>();
        for (LegacyJar jar : jars) {
            jar.listedMods().forEach(m -> modIds.add(m.legacyId));
            modIds.addAll(jar.containerModIds);
        }
        return modIds;
    }

    private static void replayConstructionCalls(List<LegacyJar> jars, URLClassLoader lcl) throws InterruptedException {
        Set<String> modIds = listedIds(jars);
        for (LegacyJar jar : jars) {
            if (jar.mods.isEmpty()) continue;
            try {
                List<CoremodConstructionCalls.Call> calls = CoremodConstructionCalls.of(jar.existing(), jar.mods.stream().map(m -> m.mainClass).toList(), modIds, name -> {
                    // the mod set's own files only: the shim's and the JDK's classes hold no transformer state
                    URL file = lcl.findResource(name + ".class");
                    if (file == null) return null;
                    try (InputStream in = file.openStream()) {
                        return in.readAllBytes();
                    } catch (java.io.IOException e) {
                        return null;
                    }
                });
                if (calls.isEmpty()) continue;
                timed("construction handler", jar, lcl, () -> {
                    int made = 0;
                    for (CoremodConstructionCalls.Call call : calls) {
                        try {
                            call.replay(lcl);
                            made++;
                        } catch (Throwable e) {
                            LOG.warn("Legacy Connector: {} of {}: a registration made at construction could not be replayed: {}", call.owner() + "." + call.name(), jar.fileName(), rootChain(e));
                        }
                    }
                    if (made > 0) LOG.info("Legacy Connector: {} registration(s) {} makes with class transformers at construction are known before the first class", made, jar.fileName());
                    return null;
                });
            } catch (java.io.IOException | RuntimeException e) {
                LOG.debug("Legacy Connector: {} could not be scanned for registrations at construction: {}", jar.fileName(), e.toString());
            }
        }
    }

    /** Whether a class of the jar is named like a class transformer (asked before every class of an ordinary mod is read). */
    static boolean holdsTransformer(Path jar) {
        try (var zip = new java.util.zip.ZipFile(jar.toFile())) {
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                String name = entries.nextElement().getName();
                if (name.endsWith(".class") && name.contains("Transformer")) return true;
            }
        } catch (java.io.IOException | RuntimeException ex) {
            LOG.debug("Legacy Connector: {} could not be listed: {}", jar.getFileName(), ex.toString());
        }
        return false;
    }

    /** The classes of a jar whose static initialiser calls {@code registerTransformer} on a class loader (mods that install their own transformers). */
    /**
     * What a static initialiser registers: transformer classes and constant (map field, key class, value class) puts.
     * {@code afterDeobf}: registered from a hook in FML's {@code Loader.injectData}, when FML's own deobfuscation was in place.
     */
    private record StaticRegistration(String holder, List<String> transformers, List<String[]> puts, boolean afterDeobf) {}

    /**
     * Whether a method is a coremod library's hook into FML's {@code Loader.injectData(Object...)}: a static method of that name that takes the loader first. FML called it
     * once, before it looked for mods; hook libraries register their second transformer there, the one that runs on SRG names and for the mods' classes.
     */
    static boolean loaderHook(int access, String name, String desc) {
        return (access & org.objectweb.asm.Opcodes.ACC_STATIC) != 0 && name.equals("injectData")
                && (desc.startsWith("(Lcpw/mods/fml/common/Loader;") || desc.startsWith("(Lnet/minecraftforge/fml/common/Loader;"));
    }

    /**
     * The classes of a jar that call {@code registerTransformer} on a class loader in their static initialiser (mods that install their own transformers) or in
     * a hook into FML's loader ({@link #loaderHook}).
     */
    private static List<StaticRegistration> staticTransformerRegistrations(Path jar) {
        List<StaticRegistration> found = new ArrayList<>();
        try (var zip = new java.util.zip.ZipFile(jar.toFile())) {
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                var e = entries.nextElement();
                if (!e.getName().endsWith(".class") || e.getSize() > 400_000) continue;
                byte[] bytes;
                try (InputStream in = zip.getInputStream(e)) {
                    bytes = in.readAllBytes();
                }
                if (indexOf(bytes, "registerTransformer".getBytes(java.nio.charset.StandardCharsets.ISO_8859_1)) < 0) continue;
                var node = new org.objectweb.asm.tree.ClassNode();
                new ClassReader(bytes).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                for (var m : node.methods) {
                    boolean hook = loaderHook(m.access, m.name, m.desc);
                    if (!hook && !m.name.equals("<clinit>")) continue;
                    List<String> transformers = new ArrayList<>();
                    List<String[]> puts = new ArrayList<>();
                    var insns = m.instructions.toArray();
                    for (int i = 0; i < insns.length; i++) {
                        if (!(insns[i] instanceof org.objectweb.asm.tree.MethodInsnNode mi)) continue;
                        if (mi.name.equals("registerTransformer") && mi.owner.endsWith("ClassLoader")) {
                            // ... ldc X.class; invokevirtual Class.getName; invokevirtual registerTransformer  (or ldc "x.Y")
                            for (int k = i - 1; k >= Math.max(0, i - 4); k--) {
                                if (insns[k] instanceof org.objectweb.asm.tree.LdcInsnNode l) {
                                    if (l.cst instanceof org.objectweb.asm.Type t) transformers.add(t.getClassName());
                                    else if (l.cst instanceof String str) transformers.add(str);
                                    break;
                                }
                            }
                        } else if (constantPut(insns, i) != null) {
                            puts.add(constantPut(insns, i));
                        }
                    }
                    if (!transformers.isEmpty()) found.add(new StaticRegistration(node.name.replace('/', '.'), transformers, puts, hook));
                }
            }
        } catch (java.io.IOException | RuntimeException ex) {
            LOG.debug("Legacy Connector: {} could not be scanned for transformer registrations: {}", jar.getFileName(), ex.toString());
        }
        return found;
    }

    /**
     * A transformer that asks a static map of its own jar what to do with a class (Immibis Core's trait injection: interface to implementation) finds it
     * filled by a static initialiser FML had run, by loading the mod, before the classes it covers were loaded. Here they are translated before the mod
     * loads, so the constant class pairs of those initialisers are put in first, then those the mod chooses at construction ({@link ChosenPuts}).
     */
    private static void replayTransformerLookups(List<Transformer> transformers, List<LegacyJar> jars, ClassLoader loader) {
        Set<String> modIds = listedIds(jars);
        Map<Path, Set<String>> read = new java.util.LinkedHashMap<>();
        for (Transformer t : transformers) {
            try (var zip = new java.util.zip.ZipFile(t.owner().toFile())) {
                var entry = zip.getEntry(t.name().replace('.', '/') + ".class");
                if (entry == null) continue;
                try (InputStream in = zip.getInputStream(entry)) {
                    for (String field : mapFieldsRead(in.readAllBytes())) {
                        if (zip.getEntry(field.substring(0, field.indexOf(':')) + ".class") != null) read.computeIfAbsent(t.owner(), k -> new java.util.LinkedHashSet<>()).add(field);
                    }
                }
            } catch (java.io.IOException | RuntimeException e) {
                LOG.debug("Legacy Connector: {} could not be read for what it looks up: {}", t.name(), e.toString());
            }
        }
        read.forEach((jar, fields) -> {
            List<String[]> puts = new ArrayList<>(staticPuts(jar, fields));
            puts.addAll(ChosenPuts.of(jar, fields, modIds));
            for (String[] put : puts) {
                try {
                    @SuppressWarnings("unchecked")
                    Map<Object, Object> map = (Map<Object, Object>) Class.forName(put[0], true, loader).getField(put[1]).get(null);
                    map.put(Class.forName(put[2], true, loader), Class.forName(put[3], true, loader));
                } catch (Throwable e) {
                    LOG.warn("Legacy Connector: {}: a registration a class transformer looks up could not be replayed: {}", jar.getFileName(), rootChain(e));
                }
            }
        });
    }

    /** The static maps a class reads, as {@code owner/Name:field}. */
    static Set<String> mapFieldsRead(byte[] bytes) {
        var node = new org.objectweb.asm.tree.ClassNode();
        new ClassReader(bytes).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        Set<String> found = new java.util.LinkedHashSet<>();
        for (var m : node.methods) {
            for (var insn : m.instructions) {
                if (insn instanceof org.objectweb.asm.tree.FieldInsnNode f && f.getOpcode() == org.objectweb.asm.Opcodes.GETSTATIC && f.desc.equals("Ljava/util/Map;"))
                    found.add(f.owner + ":" + f.name);
            }
        }
        return found;
    }

    /** The {@code map.put(A.class, B.class)} calls the jar's static initialisers make on those maps: owner, field, A, B. */
    static List<String[]> staticPuts(Path jar, Set<String> fields) {
        List<String[]> puts = new ArrayList<>();
        try (var zip = new java.util.zip.ZipFile(jar.toFile())) {
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                var e = entries.nextElement();
                if (!e.getName().endsWith(".class") || e.getSize() > 400_000) continue;
                byte[] bytes;
                try (InputStream in = zip.getInputStream(e)) {
                    bytes = in.readAllBytes();
                }
                var node = new org.objectweb.asm.tree.ClassNode();
                new ClassReader(bytes).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                for (var m : node.methods) {
                    if (!m.name.equals("<clinit>")) continue;
                    var insns = m.instructions.toArray();
                    for (int i = 3; i < insns.length; i++) {
                        String[] put = constantPut(insns, i);
                        if (put != null && fields.contains(put[0].replace('.', '/') + ":" + put[1])) puts.add(put);
                    }
                }
            }
        } catch (java.io.IOException | RuntimeException ex) {
            LOG.debug("Legacy Connector: {} could not be scanned for registrations: {}", jar.getFileName(), ex.toString());
        }
        return puts;
    }

    /** {@code getstatic map; ldc A; ldc B; invoke put} ending at {@code i}, as owner, field, A, B; else null. */
    private static String[] constantPut(org.objectweb.asm.tree.AbstractInsnNode[] insns, int i) {
        return i >= 3 && insns[i] instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.name.equals("put") && mi.owner.equals("java/util/Map")
                && insns[i - 3] instanceof org.objectweb.asm.tree.FieldInsnNode f && f.getOpcode() == org.objectweb.asm.Opcodes.GETSTATIC
                && insns[i - 2] instanceof org.objectweb.asm.tree.LdcInsnNode k && k.cst instanceof org.objectweb.asm.Type kt
                && insns[i - 1] instanceof org.objectweb.asm.tree.LdcInsnNode v && v.cst instanceof org.objectweb.asm.Type vt
                ? new String[] {f.owner.replace('/', '.'), f.name, kt.getClassName(), vt.getClassName()} : null;
    }

    private static int indexOf(byte[] data, byte[] needle) {
        outer:
        for (int i = 0; i + needle.length <= data.length; i++) {
            for (int j = 0; j < needle.length; j++) if (data[i + j] != needle[j]) continue outer;
            return i;
        }
        return -1;
    }

    /** Coremods use Java 8 reflection on ClassLoader and MethodHandles.Lookup during early configuration. */
    private static void openLegacyReflectionPackages(ClassLoader lcl) {
        try {
            java.lang.reflect.Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            sun.misc.Unsafe unsafe = (sun.misc.Unsafe) f.get(null);
            java.lang.reflect.Field implField = java.lang.invoke.MethodHandles.Lookup.class.getDeclaredField("IMPL_LOOKUP");
            var impl = (java.lang.invoke.MethodHandles.Lookup) unsafe.getObject(unsafe.staticFieldBase(implField), unsafe.staticFieldOffset(implField));
            var addOpens = impl.findVirtual(Module.class, "implAddOpens", java.lang.invoke.MethodType.methodType(void.class, String.class, Module.class));
            addOpens.invoke(Object.class.getModule(), "java.lang", lcl.getUnnamedModule());
            addOpens.invoke(Object.class.getModule(), "java.lang.invoke", lcl.getUnnamedModule());
        } catch (Throwable t) {
            LOG.debug("Legacy Connector: could not open legacy reflection packages to the coremod class loader: {}", t.toString());
        }
    }

    private interface Step<T> {
        T run() throws Throwable;
    }

    /** Runs one step of a plugin on its own thread (plugins may block on network or UI), with a time limit. */
    private static <T> T timed(String plugin, LegacyJar jar, ClassLoader context, Step<T> step) throws InterruptedException {
        AtomicReference<T> result = new AtomicReference<>();
        AtomicReference<Throwable> error = new AtomicReference<>();
        Thread t = new Thread(() -> {
            try {
                result.set(step.run());
            } catch (Throwable e) {
                error.set(cause(e));
            }
        }, "Legacy Connector coremod " + plugin);
        t.setDaemon(true);
        t.setContextClassLoader(context);
        t.start();
        t.join(30_000);
        LegacyLogParts.sweep();
        if (t.isAlive()) LOG.warn("Legacy Connector: coremod plugin {} of {} did not finish in 30 s; its transformers are not applied", plugin, jar.fileName());
        else if (error.get() instanceof ClassNotFoundException && plugin.replace('.', '/').endsWith("codechicken/core/launch/DepLoader")) {
            // a jar naming CodeChickenCore's dependency downloader as its plugin, where the installed CodeChickenCore no longer has it
            // (GTNH's): the downloader is turned off anyway (DependencyLoaderStubs), so nothing is lost
            LOG.debug("Legacy Connector: coremod plugin {} of {} is a dependency downloader that is not installed; skipped", plugin, jar.fileName());
        }
        else if (error.get() != null) LOG.warn("Legacy Connector: coremod plugin {} of {} failed; its transformers are not applied: {}", plugin, jar.fileName(), rootChain(error.get()));
        return t.isAlive() ? null : result.get();
    }

    /** The exception with its cause chain, one line (a class that failed in a static initialiser hides the reason in a cause). */
    private static String rootChain(Throwable e) {
        StringBuilder sb = new StringBuilder();
        for (Throwable t = cause(e); t != null && sb.length() < 600; t = t.getCause() == t ? null : t.getCause()) {
            if (sb.length() > 0) sb.append(" <- ");
            sb.append(t);
            StackTraceElement[] st = t.getStackTrace();
            if (st.length > 0) sb.append(" at ").append(st[0]);
        }
        return sb.toString();
    }

    private static Throwable cause(Throwable e) {
        return e instanceof java.lang.reflect.InvocationTargetException ite && ite.getCause() != null ? ite.getCause() : e;
    }

    private static LegacyCoreModTransformers empty() {
        return new LegacyCoreModTransformers(List.of(), Set.of(), null);
    }

    @SuppressWarnings("unchecked")
    private static Class<? extends java.lang.annotation.Annotation> annotation(ClassLoader loader, String fmlPkg, String name) throws ClassNotFoundException {
        return (Class<? extends java.lang.annotation.Annotation>) loader.loadClass(fmlPkg + ".relauncher.IFMLLoadingPlugin$" + name);
    }

    /** Runs every transformer over one legacy class (internal name), in plugin order; failures leave the input. */
    public synchronized byte[] apply(String internalName, byte[] bytes) {
        return apply(null, internalName, bytes);
    }

    /** The target owner must be supplied by the translation caller when evidence is used for admission. */
    public synchronized byte[] apply(Path targetOwner, String internalName, byte[] bytes) {
        // this set's classes, after those of a set whose class this is (set by the caller) when there is one
        CompatClassWriter.Frames outer = CompatClassWriter.current();
        return CompatClassWriter.within(outer == null ? frames : outer.with(frames), () -> applyWithin(targetOwner, internalName, bytes));
    }

    private byte[] applyWithin(Path targetOwner, String internalName, byte[] bytes) {
        evidenceStarted = true;
        if (transformers.isEmpty()) return bytes;
        String name = internalName.replace('/', '.');
        for (String e : exclusions) if (name.startsWith(e)) return bytes;
        // A jar is read more than once (a scan for the hierarchy, then the translation) and FML ran each transformer once
        // per class: some remember what they patched (Binnie Patcher) and leave the second copy untouched. The first result
        // is therefore reused for the same input.
        boolean observe = captureEvidence && transformers.stream().anyMatch(t -> evidenceFilter.test(new TransformSite(t.owner, targetOwner, t.name, name)));
        String key = observe ? name + ':' + String.valueOf(targetOwner) + ':' + sha256(bytes) : key(name, bytes);
        byte[] remembered = results.get(key);
        if (remembered == UNCHANGED) return bytes;
        if (remembered != null) return remembered;
        if (nanos == null || nanos.length != transformers.size()) nanos = new long[transformers.size()];
        if (returned == null || returned.length != transformers.size()) returned = new int[transformers.size()];
        classesRun++;
        int index = -1;
        byte[] current = bytes;
        int evidenceStart = evidence.size();
        for (Transformer t : transformers) {
            index++;
            if (gaveUp.contains(index)) continue;
            long started = System.nanoTime();
            boolean track = observe && evidenceFilter.test(new TransformSite(t.owner, targetOwner, t.name, name));
            byte[] before = track ? current.clone() : null;
            try {
                byte[] next;
                CoremodLogQuiet.enter();
                try {
                    Boolean of132 = "1.4.7".equals(t.mc) ? is132(name) : null;
                    next = of132 == null || of132 == t.from132 || view132() == null ? (byte[]) transform.invoke(t.instance, name, name, current)
                            : otherNames(t, name, current);
                } finally {
                    CoremodLogQuiet.exit();
                }
                returned[index]++;
                if (t.srgSource != null && next != null && next != current && writesOwnNotch(t, name, current, next)) next = current;
                if (next != null && next != current) current = recomputeMaxs(next);
                if (track) evidence.add(new TransformEvidence(t.owner, targetOwner, t.name, name, sha256(before), sha256(current),
                        java.util.Arrays.equals(before, current) ? TransformEvidence.Status.UNCHANGED : TransformEvidence.Status.CHANGED, null));
            } catch (Throwable e) {
                if (track) {
                    current = before;
                    evidence.add(new TransformEvidence(t.owner, targetOwner, t.name, name, sha256(before), null, TransformEvidence.Status.FAILED, null));
                }
                Throwable cause = e instanceof java.lang.reflect.InvocationTargetException ite && ite.getCause() != null ? ite.getCause() : e;
                int n = failures.merge(t.name, 1, Integer::sum);
                if (n <= 3) LOG.warn("Legacy Connector: class transformer {} failed on {} (class left as it was): {}", t.name, name, cause.toString());
                if (n == 1) LOG.debug("Legacy Connector: class transformer {} failure detail", t.name, cause);
                if (n >= GIVE_UP_AFTER && returned[index] == 0 && !observe && gaveUp.add(index))
                    LOG.warn("Legacy Connector: class transformer {} failed on all of the first {} classes it was shown and never ran through; it is not shown the rest of this launch's classes", t.name, n);
            }
            nanos[index] += System.nanoTime() - started;
        }
        if (current != bytes) {
            // each Minecraft version's own obfuscated names (FML told the plugins runtimeDeobfuscationEnabled, so pre-deobf transformers emit them)
            for (String mc : transformers.stream().filter(t -> !t.afterDeobf && ("1.7.10".equals(t.mc) || "1.12.2".equals(t.mc))).map(t -> t.mc).distinct().toList()) current = deobfNotch(internalName, current, mc);
        }
        if (evidence.size() != evidenceStart) {
            String finalRawHash = sha256(current);
            for (int i = evidenceStart; i < evidence.size(); i++) {
                var e = evidence.get(i);
                evidence.set(i, new TransformEvidence(e.owner(), e.targetOwner(), e.transformer(), e.className(),
                        e.inputSha256(), e.outputSha256(), e.status(), finalRawHash));
            }
        }
        // unchanged results are remembered too (not while evidence is captured: each read then records its own evidence)
        if (current != bytes) results.put(key, current);
        else if (!observe) results.put(key, UNCHANGED);
        return current;
    }

    private static String sha256(byte[] bytes) {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    /**
     * Whether {@code after} differs from {@code before} in structure (super class, interfaces, members, instructions) and not only in bytes: a transformer that
     * hands every class it sees through a ClassWriter (Galacticraft's) changes the constant pool order of thousands of classes without touching them.
     */
    static boolean changedStructure(byte[] before, byte[] after) {
        try {
            return !CoremodHookDiscovery.sameStructure(structure(before), structure(after));
        } catch (RuntimeException e) {
            return true;
        }
    }

    private static org.objectweb.asm.tree.ClassNode structure(byte[] bytes) {
        org.objectweb.asm.tree.ClassNode node = new org.objectweb.asm.tree.ClassNode();
        new org.objectweb.asm.ClassReader(bytes).accept(node, org.objectweb.asm.ClassReader.SKIP_DEBUG | org.objectweb.asm.ClassReader.SKIP_FRAMES);
        return node;
    }

    /** The transformers that failed while Minecraft's classes were scanned, by name, with the first reason (an exit request is one of them). */
    private final Map<String, String> scanFailures = new java.util.LinkedHashMap<>();

    public synchronized Map<String, String> scanFailures() {
        return Map.copyOf(scanFailures);
    }

    /** Whether the failure is a legacy mod's request that the game exit ({@code FMLCommonHandler.exitJava}, see {@code JdkCompat.exitRequested}). */
    static boolean isExitRequest(Throwable cause) {
        for (Throwable t = cause; t != null; t = t.getCause()) {
            if (t.getMessage() != null && t.getMessage().startsWith("Legacy mod requested the game to exit")) return true;
            if (t.getCause() == t) break;
        }
        return false;
    }

    /** The obfuscated names FML's remapper gave the transformers ({@code unmap}): those of the hosting version, which its table reads back. */
    private Set<String> handedOut = Set.of();

    /** A patch with obfuscated names of the coremod's own Minecraft version cannot be read with 1.12.2's table (issue 704: a VerifyError): it is left out. */
    private boolean writesOwnNotch(Transformer t, String className, byte[] before, byte[] after) {
        Set<String> notch = SourceCoremodNames.writtenNotch(before, after);
        notch.removeAll(handedOut);
        if (notch.isEmpty()) return false;
        LOG.info("Legacy Connector: the patch of {} for {} is left out: it writes Minecraft {}'s obfuscated names {}", t.name, className, t.srgSource.id(), new java.util.TreeSet<>(notch));
        return true;
    }

    /** Used under this object's lock only ({@link #applyToVanilla}). */
    private final SourceCoremodView.Views sourceViews = new SourceCoremodView.Views();

    /**
     * Shows a source version's coremod the class under that version's names ({@link SourceCoremodView}): its class names and SRG ids, or its MCP names when it
     * was told that it runs in a development environment. Of the latter only patches that keep the game's code are taken: they add to the class, or move a
     * method's body as it is into an added one (Render Player API), which is swapped in place on the shim class ({@link CoremodInPlaceSwaps}).
     *
     * @return the patched class in 1.12.2's SRG names, or null when it changed nothing or its patch cannot be used
     */
    private byte[] throughOldNames(Transformer t, String name, String transformedName, byte[] bytes) throws ReflectiveOperationException {
        boolean mcp = t.srgSource == null;
        LegacyVersion source = mcp ? t.mcpSource : t.srgSource;
        String internal = transformedName.replace('.', '/');
        SourceCoremodView view = sourceViews.of(source, internal, bytes, mcp);
        for (String shown : view.names) {
            String as = shown.replace('/', '.');
            byte[] next;
            CoremodLogQuiet.enter();
            try {
                next = (byte[]) transform.invoke(t.instance, mcp || name.equals(transformedName) ? as : name, as, view.bytes.clone());
            } finally {
                CoremodLogQuiet.exit();
            }
            if (next == null || java.util.Arrays.equals(next, view.bytes) || !changedStructure(view.bytes, next)) continue;
            next = view.back(next);
            Transformer named = mcp ? new Transformer(t.name, t.instance, t.afterDeobf, t.mc, t.owner, source, null, false) : t;
            if (writesOwnNotch(named, transformedName, bytes, next)) return null;
            if (!mcp) next = deobfNotch(internal, next, t.mc); // names from FML's remapper
            next = SourceCoremodNames.renamed(source, bytes, next);
            return mcp && !SourceCoremodView.onlyAdds(bytes, next) && !SourceCoremodView.keepsBodies(bytes, next) ? null : next;
        }
        return null;
    }

    /** The transformers of {@code mc} jars that are source coremods shown the MCP names of their Minecraft version. */
    Map<String, String> mcpSources(String mc) {
        Map<String, String> out = new LinkedHashMap<>();
        for (Transformer t : transformers) if (t.mcpSource != null && t.mc.equals(mc)) out.put(t.name, t.mcpSource.id());
        return out;
    }

    /** The transformers of {@code mc} jars that are source coremods naming their targets by SRG id, with their Minecraft version. */
    Map<String, String> srgSources(String mc) {
        Map<String, String> out = new LinkedHashMap<>();
        for (Transformer t : transformers) if (t.srgSource != null && t.mc.equals(mc)) out.put(t.name, t.srgSource.id());
        return out;
    }

    /** The run time's stand-in of a class the game's own jar never had (its sound library's), under its old name; null without one. */
    byte[] standIn(String internal) {
        ShimLoader shim = shimClasses;
        if (shim == null) return null;
        try (InputStream in = shim.getResourceAsStream(internal + ".class")) {
            return in == null ? null : in.readAllBytes();
        } catch (java.io.IOException e) {
            return null;
        }
    }

    /** What one transformer made of a Minecraft class it was shown. */
    public interface VanillaResult {
        void accept(String transformer, byte[] transformed);
    }

    /**
     * Shows one of Minecraft's own classes to every transformer separately, as LaunchWrapper did ({@code name} is the name in the jar, {@code transformedName}
     * the deobfuscated one), and reports each transformer that changed it. Nothing is kept: the game's classes are not present at run time, so this only tells
     * which hooks a coremod puts where (see {@code CoremodHookDiscovery}).
     *
     * @param afterDeobf which transformers: those sorted after FML's deobfuscation, or those before it
     * @param mc the Minecraft version the class is from: only the transformers of that version's jars see it
     * @param notchBytes the class is in obfuscated names: a source version's coremod does not see it (its own version's obfuscated names would match other
     *         members of {@code mc}'s class; one told that it runs in a development environment finds none of its targets there and only adds members, and
     *         that change was kept instead of the one under its own names, issue 704)
     */
    public void applyToVanilla(String name, String transformedName, byte[] bytes, boolean afterDeobf, String mc, boolean notchBytes, VanillaResult out) {
        applyToVanilla(name, transformedName, bytes, afterDeobf, mc, notchBytes, java.util.Set.of(), out);
    }

    /**
     * The same without the transformers named in {@code done}: the game showed a class once, and a transformer that patched it under one name finds nothing
     * under the next. Fisk's Superheroes logged "Patching Class ... FAILED!" twice for each of the 46 classes it had just patched.
     */
    public synchronized void applyToVanilla(String name, String transformedName, byte[] bytes, boolean afterDeobf, String mc, boolean notchBytes, java.util.Set<String> done,
            VanillaResult out) {
        for (Transformer t : transformers) {
            if (t.afterDeobf != afterDeobf || !t.mc.equals(mc) || notchBytes && (t.srgSource != null || t.mcpSource != null)) continue;
            if (done.contains(t.name)) continue;
            if (t.from132 && (!notchBytes || view132() == null)) continue; // FML 1.3.2 had one name per class, the obfuscated one
            try {
                if (t.from132) {
                    applyTo132(t, name, bytes, out);
                    continue;
                }
                if (!notchBytes && (t.srgSource != null || t.mcpSource != null && (t.afterDeobf || name.equals(transformedName)))) {
                    byte[] made = throughOldNames(t, name, transformedName, bytes);
                    if (made != null) out.accept(t.name, made);
                    if (made != null || t.srgSource != null) continue;
                }
                byte[] next;
                CoremodLogQuiet.enter();
                try {
                    next = (byte[]) transform.invoke(t.instance, name, transformedName, bytes.clone());
                } finally {
                    CoremodLogQuiet.exit();
                }
                if (next != null && !java.util.Arrays.equals(next, bytes) && changedStructure(bytes, next)) {
                    out.accept(t.name, next);
                }
            } catch (Throwable e) {
                Throwable cause = cause(e);
                int n = failures.merge(t.name + "#vanilla", 1, Integer::sum);
                if (n <= 3) LOG.debug("Legacy Connector: class transformer {} failed on Minecraft's {}: {}", t.name, transformedName, cause.toString());
                // a transformer that gives up by asking the game to exit (it found nothing to patch, or the wrong build of its target) is a recorded failure of
                // that transformer, once: the game goes on and its hooks are simply not listed
                if (scanFailures.putIfAbsent(t.name, isExitRequest(cause) ? "asked the game to exit on " + transformedName : cause.toString() + " on " + transformedName) == null && isExitRequest(cause)) {
                    LOG.warn("Legacy Connector: class transformer {} asked the game to exit while Minecraft's {} was scanned; ignored, its patch of Minecraft is not replayed", t.name, transformedName);
                }
            }
        }
    }

    private Notch132View view132;

    /** 1.4.7's classes in 1.3.2's names; null when this build has no 1.3.2 table (then no 1.3.2 jar is hosted either). */
    private Notch132View view132() {
        if (view132 == null) {
            Notch125To147.Table table = Notch125To147.table132();
            if (table != null) view132 = new Notch132View(table, org.kylebeep.legacyconnector.loader.mapping.NotchNames.get("1.4.7"), name -> modClasses().get(name));
        }
        return view132;
    }

    /** The jars hosted as 1.4.7, when there are 1.3.2 ones and others among them; else empty: every coremod knows every class. */
    private List<LegacyJar> mixed132 = List.of();
    private Map<String, Notch132View.ModClass> modClasses;

    private static List<LegacyJar> mixed132(List<LegacyJar> jars) {
        List<LegacyJar> hosted = jars.stream().filter(j -> j.version == LegacyVersion.V1_4_7 && (j.sourceVersion == null || j.sourceVersion == LegacyVersion.V1_3_2)).toList();
        long old = hosted.stream().filter(j -> j.sourceVersion != null).count();
        return old == 0 || old == hosted.size() ? List.of() : hosted;
    }

    /** The classes of those jars; of two with one name the first jar's, as on a class path. */
    private Map<String, Notch132View.ModClass> modClasses() {
        if (modClasses != null) return modClasses;
        Map<String, Notch132View.ModClass> out = new HashMap<>();
        for (LegacyJar jar : mixed132) {
            try (var zip = new java.util.zip.ZipFile(jar.path.toFile())) {
                for (var e : java.util.Collections.list(zip.entries())) {
                    if (e.isDirectory() || !e.getName().endsWith(".class")) continue;
                    try (InputStream in = zip.getInputStream(e)) {
                        var reader = new org.objectweb.asm.ClassReader(in.readAllBytes());
                        List<String> supers = new ArrayList<>(List.of(reader.getInterfaces()));
                        if (reader.getSuperName() != null) supers.add(0, reader.getSuperName());
                        out.putIfAbsent(reader.getClassName(), new Notch132View.ModClass(supers.toArray(String[]::new), jar.sourceVersion != null));
                    } catch (RuntimeException broken) {
                        // the translation reports it
                    }
                }
            } catch (java.io.IOException e) {
                LOG.debug("Legacy Connector: {} is not read for the names of its classes: {}", jar.fileName(), e.toString());
            }
        }
        return modClasses = out;
    }

    /** Whether a mod class is in 1.3.2's names; null when that does not matter (one version only) or no jar hosted as 1.4.7 has it. */
    private Boolean is132(String name) {
        if (mixed132.isEmpty()) return null;
        var mod = modClasses().get(name.replace('.', '/'));
        return mod == null ? null : mod.from132();
    }

    /** A 1.3.2 coremod on a 1.4.7 mod's class, or the other way round: it sees the class in the names it knows. The same array when it changed nothing. */
    private byte[] otherNames(Transformer t, String name, byte[] bytes) throws ReflectiveOperationException {
        Notch132View view = view132();
        ReflectiveOperationException[] failed = new ReflectiveOperationException[1];
        java.util.function.UnaryOperator<byte[]> run = shown -> {
            try {
                return (byte[]) transform.invoke(t.instance, name, name, shown);
            } catch (ReflectiveOperationException e) {
                failed[0] = e;
                return null;
            }
        };
        byte[] next;
        if (t.from132) {
            byte[] shown = view.shown(bytes);
            next = run.apply(shown.clone());
            next = next == null || java.util.Arrays.equals(next, shown) || !changedStructure(shown, next) ? null : view.back(next);
        } else {
            next = view.throughHostNames(bytes, run);
        }
        if (failed[0] != null) throw failed[0];
        return next == null ? bytes : next;
    }

    private void applyTo132(Transformer t, String name, byte[] bytes, VanillaResult out) throws ReflectiveOperationException {
        Notch132View view = view132();
        byte[] shown = view.shown(bytes);
        String shownName = view.toSource.map(name.replace('.', '/')).replace('/', '.');
        byte[] next;
        CoremodLogQuiet.enter();
        try {
            next = (byte[]) transform.invoke(t.instance, shownName, shownName, shown.clone());
        } finally {
            CoremodLogQuiet.exit();
        }
        if (next != null && !java.util.Arrays.equals(next, shown) && changedStructure(shown, next)) out.accept(t.name, view.back(next));
    }

    /** The distinct frames of a stack overflow, in order of first appearance (the loop that overflowed). */
    static String loopFrames(Throwable t) {
        java.util.LinkedHashSet<String> frames = new java.util.LinkedHashSet<>();
        for (StackTraceElement e : t.getStackTrace()) {
            frames.add(e.getClassName() + "." + e.getMethodName() + ":" + e.getLineNumber());
            if (frames.size() >= 40) break;
        }
        return String.join(" < ", frames);
    }

    /**
     * Legacy FML/Forge classes beyond the launch API, served from Legacy Connector's own shim with the relocation undone
     * ({@code legacyconnector/v1_7_10/cpw/mods/fml/common/DummyModContainer} as {@code cpw/mods/fml/common/DummyModContainer}).
     * Coremod plugins extend and call these (mod containers, versioning, events). Parts that reach into the running game
     * cannot link here and fail only if used.
     */
    /**
     * A vanilla class named by its obfuscated (notch) name, as the 1.4.7 to 1.6.4 transformers name them ({@code uk}, {@code c}): a bare class of that name, so
     * that a transformer which only looks the class up (frame computation, {@code Class.forName}) finds it. Null when no version's table has the name.
     */
    static byte[] notchStub(String internal) {
        return notchStub(internal, false);
    }

    /** @param iface an interface of that name: the JVM refuses a class that implements what is served as a class (Immibis Core's inventory trait over {@code md}) */
    static byte[] notchStub(String internal, boolean iface) {
        if (internal.indexOf('/') >= 0 || internal.isEmpty()) return null;
        for (String id : new String[] {"1.6.4", "1.5.2", "1.4.7"}) {
            if (org.kylebeep.legacyconnector.loader.mapping.NotchNames.get(id).mcpClass(internal) == null) continue;
            ClassWriter bare = new ClassWriter(0);
            bare.visit(org.objectweb.asm.Opcodes.V17, org.objectweb.asm.Opcodes.ACC_PUBLIC
                    | (iface ? org.objectweb.asm.Opcodes.ACC_INTERFACE | org.objectweb.asm.Opcodes.ACC_ABSTRACT : 0), internal, null, "java/lang/Object", null);
            bare.visitEnd();
            return bare.toByteArray();
        }
        return null;
    }

    /**
     * The names without a package that classes of the jars implement or extend as an interface. The same obfuscated name is a class in one release and an
     * interface in the next, so the jars that use it say which it is.
     */
    static java.util.Set<String> implementedNames(java.util.Collection<Path> jars) {
        java.util.Set<String> names = new java.util.HashSet<>();
        for (Path jar : jars) {
            try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jar.toFile())) {
                for (var entries = zip.entries(); entries.hasMoreElements(); ) {
                    var entry = entries.nextElement();
                    if (!entry.getName().endsWith(".class")) continue;
                    try (InputStream in = zip.getInputStream(entry)) {
                        for (String name : new ClassReader(in.readAllBytes()).getInterfaces()) if (name.indexOf('/') < 0) names.add(name);
                    } catch (RuntimeException unreadable) {
                        // a broken class says nothing
                    }
                }
            } catch (java.io.IOException e) {
                LOG.debug("Legacy Connector: {} could not be read for the interfaces it uses: {}", jar.getFileName(), e.toString());
            }
        }
        return names;
    }


    static final class ShimLoader extends ClassLoader {
        private static final String PREFIX = LegacyVersion.V1_7_10.shimPrefix();
        private final LegacyVersion hierarchy;
        /** The API flavour's own version when it is not the hierarchy's (1.6.4: classes of Forge 1.6 the 1.7.10 data lacks, e.g. IChatListener). */
        private final LegacyVersion ownHierarchy;
        /** Shim roots tried in order: the 1.6.4 API (ITickHandler, TickType...) lives in its own root over the 1.7.10 one. */
        private final List<String> prefixes;
        private final java.util.zip.ZipFile jar;
        private final Path dir;
        /** The jars whose classes run here (for {@link #implementedNames}, read when the first obfuscated name is asked for). */
        volatile List<Path> modJars = List.of();
        private volatile java.util.Set<String> implemented;

        private java.util.Set<String> implemented() {
            java.util.Set<String> names = implemented;
            if (names == null) implemented = names = implementedNames(modJars);
            return names;
        }

        /** @param runtime the runtime jar, or (development) its classes directory */
        ShimLoader(Path runtime, ClassLoader parent, LegacyVersion api) throws java.io.IOException {
            super("legacyconnector-coremod-shim", parent);
            this.prefixes = api == LegacyVersion.V1_6_4 ? List.of(LegacyVersion.V1_6_4.shimPrefix(), PREFIX)
                    : api == LegacyVersion.V1_12_2 ? List.of(LegacyVersion.V1_12_2.shimPrefix()) : List.of(PREFIX);
            this.hierarchy = api == LegacyVersion.V1_12_2 ? LegacyVersion.V1_12_2 : LegacyVersion.V1_7_10;
            this.ownHierarchy = api == LegacyVersion.V1_6_4 ? LegacyVersion.V1_6_4 : null;
            this.dir = Files.isDirectory(runtime) ? runtime : null;
            this.jar = dir == null ? new java.util.zip.ZipFile(runtime.toFile()) : null;
        }

        private byte[] read(String entry) throws java.io.IOException {
            RuntimeReads.read(entry);
            if (dir != null) {
                Path p = dir.resolve(entry);
                return Files.exists(p) ? Files.readAllBytes(p) : null;
            }
            var e = jar.getEntry(entry);
            if (e == null) return null;
            try (InputStream in = jar.getInputStream(e)) {
                return in.readAllBytes();
            }
        }

        /** Verify a class exists without defining it or exposing the host's Minecraft classes. */
        boolean canProbe(String name) {
            String internal = name.replace('.', '/');
            // The parent's real shared libraries are part of the launch classpath; only
            // legacy platform names must avoid accidentally probing the modern host.
            if (!hierarchy.relocatesRoot(internal) || name.startsWith("net.minecraft.launchwrapper.")) {
                if (getParent().getResource(internal + ".class") != null) return true;
                // In the module layer ASM classes can be loadable while their class files
                // are hidden from the launch loader's parent resource lookup. This is the
                // same trusted library the coremod staging pipeline already links against.
                if (name.startsWith("org.objectweb.asm.")) {
                    try {
                        Class.forName(name, false, org.objectweb.asm.ClassReader.class.getClassLoader());
                        return true;
                    } catch (ClassNotFoundException | LinkageError ignored) {
                        return false;
                    }
                }
                return false;
            }
            try {
                for (String prefix : prefixes) {
                    String entry = prefix + internal + ".class";
                    RuntimeReads.probe(entry);
                    if (dir != null ? Files.isRegularFile(dir.resolve(entry)) : jar.getEntry(entry) != null) return true;
                }
            } catch (RuntimeException ignored) { return false; }
            return org.kylebeep.legacyconnector.loader.synth.LegacyHierarchyData.forVersion(hierarchy).get(internal) != null
                    || ownHierarchy != null && org.kylebeep.legacyconnector.loader.synth.LegacyHierarchyData.forVersion(ownHierarchy).get(internal) != null;
        }

        private final Map<String, byte[]> classFiles = new java.util.concurrent.ConcurrentHashMap<>();
        private volatile Map<String, byte[]> obfuscated = Map.of();

        /**
         * A legacy Minecraft, FML or Forge class as a class file. Under LaunchWrapper these were files of the class path, and coremod libraries read them
         * as resources for their own frame computation (hooklib's ClassMetadataReader: without them every merge of two Minecraft types fell to Object and
         * Alfheim's hooks left Botania's TileCocoon.hatch unverifiable). The parent is not asked first: a host class could share a legacy name.
         */
        @Override
        public java.net.URL getResource(String name) {
            String path = name.startsWith("/") ? name.substring(1) : name;
            if (path.endsWith(".class")) {
                String internal = path.substring(0, path.length() - 6);
                byte[] old = obfuscated.get(internal);
                if (old != null) return bytesUrl(path, old);
                if (hierarchy.relocatesRoot(internal) && !internal.startsWith("net/minecraft/launchwrapper/")) {
                    byte[] bytes = classFiles.computeIfAbsent(internal, k -> {
                        try {
                            byte[] b = classFile(k, false);
                            return b == null ? new byte[0] : b;
                        } catch (java.io.IOException e) {
                            return new byte[0];
                        }
                    });
                    if (bytes.length > 0) return bytesUrl(path, bytes);
                }
            }
            java.net.URL found = super.getResource(name);
            if (found == null && !path.endsWith(".class")) found = data(path);
            // a library the host adds to the game layer later (MixinExtras): on LaunchWrapper's single class path it was already there
            return found != null ? found : HostLibraries.classFile(path);
        }

        /**
         * A data file of the runtime, which its classes read here as they do in the game (the shim's Configuration asks a table for each switch: without it
         * every plugin that read its config when it was made failed, and its transformers were not applied).
         */
        private java.net.URL data(String path) {
            try {
                if (path.isEmpty() || path.endsWith("/")) return null;
                if (dir == null) {
                    if (jar.getEntry(path) == null) return null;
                    byte[] bytes = read(path);
                    return bytes == null ? null : bytesUrl(path, bytes);
                }
                // development: build/classes/java/<set> has its data files in build/resources/main
                Path build = dir.toAbsolutePath().normalize();
                for (int up = 0; up < 3 && build != null; up++) build = build.getParent();
                Path file = build == null ? null : build.resolve("resources/main").resolve(path);
                return file != null && Files.isRegularFile(file) ? bytesUrl(path, Files.readAllBytes(file)) : null;
            } catch (java.io.IOException | RuntimeException e) {
                return null;
            }
        }

        private static java.net.URL bytesUrl(String path, byte[] bytes) {
            return HostLibraries.url("legacyconnector-shim:/" + path, bytes);
        }

        /**
         * A Minecraft name neither the shim nor the legacy hierarchy knows: the host's own classes the shim code names (mojmap
         * {@code net.minecraft.ReportedException}). An empty interface links for any value, but a catch type must be a Throwable: the
         * hosted World caught ReportedException, failed to verify in the coremod loader, and CoFH's WorldProxy writer (it reads World's
         * methods) failed with it. A name that says Exception or Error is therefore such a class.
         */
        static byte[] unknownMinecraftStub(String internal) {
            String simple = internal.substring(internal.lastIndexOf('/') + 1);
            String superName = simple.endsWith("Exception") ? "java/lang/RuntimeException" : simple.endsWith("Error") ? "java/lang/Error" : null;
            ClassWriter stub = new ClassWriter(0);
            if (superName == null) {
                stub.visit(org.objectweb.asm.Opcodes.V17, org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_INTERFACE
                        | org.objectweb.asm.Opcodes.ACC_ABSTRACT, internal, null, "java/lang/Object", null);
            } else {
                stub.visit(org.objectweb.asm.Opcodes.V17, org.objectweb.asm.Opcodes.ACC_PUBLIC, internal, null, superName, null);
                var init = stub.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
                init.visitCode();
                init.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
                init.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKESPECIAL, superName, "<init>", "()V", false);
                init.visitInsn(org.objectweb.asm.Opcodes.RETURN);
                init.visitMaxs(1, 1);
                init.visitEnd();
            }
            stub.visitEnd();
            return stub.toByteArray();
        }

        /** The class file served for a class name; null when there is none. {@code define}: also the empty interface for unknown Minecraft names. */
        private byte[] classFile(String internal, boolean define) throws java.io.IOException {
            byte[] bytes = null;
            if (ownHierarchy != null && internal.startsWith("facade/")) {
                bytes = read(prefixes.get(0) + internal + ".class");
            } else if (hierarchy.relocatesRoot(internal)) {
                for (String prefix : prefixes) {
                    bytes = read(prefix + internal + ".class");
                    if (bytes != null) break;
                }
            } else {
                bytes = read(internal + ".class");
            }
            var entryData = org.kylebeep.legacyconnector.loader.synth.LegacyHierarchyData.forVersion(hierarchy).get(internal);
            if (entryData == null && ownHierarchy != null) entryData = org.kylebeep.legacyconnector.loader.synth.LegacyHierarchyData.forVersion(ownHierarchy).get(internal);
            if (bytes == null) {
                if (entryData == null) {
                    if (!define || !internal.startsWith("net/minecraft/")) return null;
                    return unknownMinecraftStub(internal);
                }
                ClassWriter bare = new ClassWriter(0);
                boolean iface = (entryData.access() & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0;
                bare.visit(org.objectweb.asm.Opcodes.V17, entryData.access() | org.objectweb.asm.Opcodes.ACC_PUBLIC, internal, null,
                        iface || entryData.superName() == null ? "java/lang/Object" : entryData.superName(),
                        entryData.interfaces().toArray(new String[0]));
                bare.visitEnd();
                return bare.toByteArray();
            }
            org.objectweb.asm.tree.ClassNode node = unrelocated(bytes);
            if (ownHierarchy != null && (node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) == 0) addFacadeMethods(node, internal);
            if (hierarchy.relocatesRoot(internal)) addVoidTwins(node);
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            return writer.toByteArray();
        }

        /**
         * Coremod classes run here unlinked, so a library version whose setter returns void (CodeChickenLib's newer
         * {@code ConfigTag.setValue(String)V}) finds only the shim's chained {@code ConfigTag setValue(String)}. The JVM allows overloads that differ only in
         * return type: give every public value-returning instance method of a served shim class a void twin that calls it and drops the result.
         */
        private static void addVoidTwins(org.objectweb.asm.tree.ClassNode node) {
            if ((node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0) return;
            java.util.Set<String> have = new java.util.HashSet<>();
            for (var m : node.methods) have.add(m.name + m.desc);
            java.util.List<org.objectweb.asm.tree.MethodNode> twins = new java.util.ArrayList<>();
            for (var m : node.methods) {
                if ((m.access & (org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_STATIC | org.objectweb.asm.Opcodes.ACC_ABSTRACT
                        | org.objectweb.asm.Opcodes.ACC_SYNTHETIC | org.objectweb.asm.Opcodes.ACC_BRIDGE)) != org.objectweb.asm.Opcodes.ACC_PUBLIC
                        || m.name.startsWith("<") || m.name.startsWith("mcc$")) continue;
                org.objectweb.asm.Type ret = org.objectweb.asm.Type.getReturnType(m.desc);
                if (ret.getSort() == org.objectweb.asm.Type.VOID) continue;
                String desc = m.desc.substring(0, m.desc.indexOf(')') + 1) + "V";
                if (!have.add(m.name + desc)) continue;
                var twin = new org.objectweb.asm.tree.MethodNode(org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_SYNTHETIC, m.name, desc, null, null);
                twin.instructions.add(new org.objectweb.asm.tree.VarInsnNode(org.objectweb.asm.Opcodes.ALOAD, 0));
                int slot = 1;
                for (var t : org.objectweb.asm.Type.getArgumentTypes(m.desc)) {
                    twin.instructions.add(new org.objectweb.asm.tree.VarInsnNode(t.getOpcode(org.objectweb.asm.Opcodes.ILOAD), slot));
                    slot += t.getSize();
                }
                twin.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKEVIRTUAL, node.name, m.name, m.desc, false));
                twin.instructions.add(new org.objectweb.asm.tree.InsnNode(ret.getSize() == 2 ? org.objectweb.asm.Opcodes.POP2 : org.objectweb.asm.Opcodes.POP));
                twin.instructions.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.RETURN));
                twins.add(twin);
            }
            node.methods.addAll(twins);
        }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
            String internal = name.replace('.', '/');
            if (hierarchy.relocatesRoot(internal) || internal.startsWith("facade/")) {
                byte[] out;
                try {
                    out = classFile(internal, true);
                } catch (java.io.IOException ex) {
                    throw new ClassNotFoundException(name, ex);
                }
                if (out == null) throw new ClassNotFoundException(name);
                return defineClass(name, out, 0, out.length);
            }
            byte[] bytes = null;
            try {
                if (ownHierarchy != null && internal.startsWith("facade/")) {
                    bytes = read(prefixes.get(0) + internal + ".class"); // the forward layer's facades (addFacadeMethods)
                } else if (hierarchy.relocatesRoot(internal)) {
                    for (String prefix : prefixes) {
                        bytes = read(prefix + internal + ".class");
                        if (bytes != null) break;
                    }
                } else {
                    bytes = read(internal + ".class");
                }
            } catch (java.io.IOException ex) {
                throw new ClassNotFoundException(name, ex);
            }
            if (bytes == null) {
                // A vanilla class the shim has no hand-written version of: coremods still name it (ClassWriter's
                // frame computation asks for common superclasses), so serve an empty class with its real supertypes.
                var entryData = org.kylebeep.legacyconnector.loader.synth.LegacyHierarchyData.forVersion(hierarchy).get(internal);
                if (entryData == null && ownHierarchy != null) entryData = org.kylebeep.legacyconnector.loader.synth.LegacyHierarchyData.forVersion(ownHierarchy).get(internal);
                if (entryData == null) {
                    // A Minecraft class of the mod's own version (1.5.2 names such as net.minecraft.network.packet.Packet are not in the 1.7.10
                    // data): mod classes whose static initialisers install transformers (Immibis Core) only name it in signatures, and the verifier
                    // accepts any value for an interface type, so an empty interface lets them link.
                    byte[] notch = LegacyCoreModTransformers.notchStub(internal, implemented().contains(internal));
                    if (notch != null) return defineClass(name, notch, 0, notch.length);
                    if (!internal.startsWith("net/minecraft/")) throw new ClassNotFoundException(name);
                    byte[] bytesOut = unknownMinecraftStub(internal);
                    return defineClass(name, bytesOut, 0, bytesOut.length);
                }
                ClassWriter bare = new ClassWriter(0);
                boolean iface = (entryData.access() & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0;
                bare.visit(org.objectweb.asm.Opcodes.V17, entryData.access() | org.objectweb.asm.Opcodes.ACC_PUBLIC, internal, null,
                        iface || entryData.superName() == null ? "java/lang/Object" : entryData.superName(),
                        entryData.interfaces().toArray(new String[0]));
                bare.visitEnd();
                byte[] out = bare.toByteArray();
                return defineClass(name, out, 0, out.length);
            }
            org.objectweb.asm.tree.ClassNode node = unrelocated(bytes);
            if (ownHierarchy != null && (node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) == 0) addFacadeMethods(node, internal);
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            byte[] out = writer.toByteArray();
            return defineClass(name, out, 0, out.length);
        }

        private Remapper unrelocate() {
            return new Remapper() {
                @Override
                public String map(String n) {
                    for (String prefix : prefixes) if (n.startsWith(prefix)) return n.substring(prefix.length());
                    return n;
                }
            };
        }

        private org.objectweb.asm.tree.ClassNode unrelocated(byte[] bytes) {
            org.objectweb.asm.tree.ClassNode raw = new org.objectweb.asm.tree.ClassNode();
            new ClassReader(bytes).accept(raw, 0);
            neutralizeBridgeCalls(raw, prefixes);
            org.objectweb.asm.tree.ClassNode node = new org.objectweb.asm.tree.ClassNode();
            raw.accept(new ClassRemapper(node, unrelocate()));
            return node;
        }

        /**
         * A shim class served here has lost its relocation, but the runtime's bridges (which the shim calls into the running game with) keep theirs, so a call whose
         * descriptor names shim types can never link. A coremod's class loader has no running game anyway: such a call pops its operands and answers the type's
         * default (null, 0, false), the way the game answers before it is set up.
         * A constructor call stays: without it the new object is never initialised and the JVM refuses the whole class ({@code World} with its first
         * {@code new GenerationReads(...)}, so that CoFH's coremod could not write its world proxies). It fails only if it is ever run here.
         */
        static void neutralizeBridgeCalls(org.objectweb.asm.tree.ClassNode node, List<String> prefixes) {
            for (org.objectweb.asm.tree.MethodNode m : node.methods) {
                for (org.objectweb.asm.tree.AbstractInsnNode insn = m.instructions.getFirst(); insn != null; ) {
                    org.objectweb.asm.tree.AbstractInsnNode next = insn.getNext();
                    if (insn instanceof org.objectweb.asm.tree.MethodInsnNode call && !call.name.equals("<init>") && call.owner.startsWith("org/kylebeep/legacyconnector/")
                            && namesShimType(call.desc, prefixes)) {
                        org.objectweb.asm.tree.InsnList code = new org.objectweb.asm.tree.InsnList();
                        org.objectweb.asm.Type[] args = org.objectweb.asm.Type.getArgumentTypes(call.desc);
                        for (int i = args.length - 1; i >= 0; i--) code.add(new org.objectweb.asm.tree.InsnNode(args[i].getSize() == 2 ? org.objectweb.asm.Opcodes.POP2 : org.objectweb.asm.Opcodes.POP));
                        if (call.getOpcode() != org.objectweb.asm.Opcodes.INVOKESTATIC) code.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.POP));
                        switch (org.objectweb.asm.Type.getReturnType(call.desc).getSort()) {
                            case org.objectweb.asm.Type.VOID -> { }
                            case org.objectweb.asm.Type.LONG -> code.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.LCONST_0));
                            case org.objectweb.asm.Type.FLOAT -> code.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.FCONST_0));
                            case org.objectweb.asm.Type.DOUBLE -> code.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.DCONST_0));
                            case org.objectweb.asm.Type.OBJECT, org.objectweb.asm.Type.ARRAY -> code.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.ACONST_NULL));
                            default -> code.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.ICONST_0));
                        }
                        m.instructions.insert(call, code);
                        m.instructions.remove(call);
                    }
                    insn = next;
                }
            }
        }

        private static boolean namesShimType(String desc, List<String> prefixes) {
            for (String prefix : prefixes) if (desc.contains(prefix)) return true;
            return false;
        }

        /** The forward layer's facade of a class ({@code <version root>facade/<name>}): static helpers taking the receiver first, for the calls the 1.7.10 shim shapes differently. */
        private org.objectweb.asm.tree.ClassNode facadeOf(String plainName) {
            try {
                byte[] bytes = read(prefixes.get(0) + "facade/" + plainName + ".class");
                return bytes == null ? null : unrelocated(bytes);
            } catch (java.io.IOException | RuntimeException e) {
                return null;
            }
        }

        /**
         * Gives the class the instance methods 1.4.7-1.6.4 mods call on it that the 1.7.10 shim shapes differently ({@code Configuration.getItem(String, int)}): each
         * public static method of its facade whose first parameter is the class becomes an instance method that calls it. Translated mods get the same through
         * {@code ForwardCalls}/{@code ForwardRedirects}; untranslated mod code a transformer runs sees the class this way.
         */
        private void addFacadeMethods(org.objectweb.asm.tree.ClassNode node, String facadeFor) {
            org.objectweb.asm.tree.ClassNode facade = facadeOf(facadeFor);
            if (facade == null) return;
            String receiverDesc = "L" + facadeFor + ";";
            for (org.objectweb.asm.tree.MethodNode m : facade.methods) {
                if ((m.access & (org.objectweb.asm.Opcodes.ACC_STATIC | org.objectweb.asm.Opcodes.ACC_PUBLIC)) != (org.objectweb.asm.Opcodes.ACC_STATIC | org.objectweb.asm.Opcodes.ACC_PUBLIC)
                        || !m.desc.startsWith("(" + receiverDesc)) continue;
                String desc = "(" + m.desc.substring(1 + receiverDesc.length());
                boolean exists = false;
                for (org.objectweb.asm.tree.MethodNode have : node.methods) if (have.name.equals(m.name) && have.desc.equals(desc)) exists = true;
                if (exists) continue;
                org.objectweb.asm.tree.MethodNode add = new org.objectweb.asm.tree.MethodNode(org.objectweb.asm.Opcodes.ACC_PUBLIC, m.name, desc, null, null);
                add.instructions.add(new org.objectweb.asm.tree.VarInsnNode(org.objectweb.asm.Opcodes.ALOAD, 0));
                int slot = 1;
                for (org.objectweb.asm.Type t : org.objectweb.asm.Type.getArgumentTypes(desc)) {
                    add.instructions.add(new org.objectweb.asm.tree.VarInsnNode(t.getOpcode(org.objectweb.asm.Opcodes.ILOAD), slot));
                    slot += t.getSize();
                }
                add.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, facade.name, m.name, m.desc, false));
                add.instructions.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Type.getReturnType(desc).getOpcode(org.objectweb.asm.Opcodes.IRETURN)));
                node.methods.add(add);
            }
        }
    }

    private static final String COMPAT_JDK = "org/kylebeep/legacyconnector/compat/jdk/";

    /**
     * The JDK redirects coremod-pass code needs although the game layer does not exist yet (ReflectionCompat, the translated mods'
     * target, reaches into game classes): {@code Method.invoke} answers a SecureJar module reader's null {@code list()}
     * ({@link org.kylebeep.legacyconnector.compat.jdk.ModuleReaders}: ClassGraph scans that Solaris's bootstrap runs failed the
     * whole scan), and a Java agent transformer is scoped to legacy class loaders (InstrumentationCompat: Solaris's agent attached in this
     * pass hooked every class of the JVM). The methods of a class are listed in one order ({@link org.kylebeep.legacyconnector.compat.jdk.MethodOrder}). A ByteBuddy agent installer is left alone: the system class loader runs it.
     */
    static byte[] coremodPassRedirects(byte[] bytes) {
        try {
            String text = new String(bytes, java.nio.charset.StandardCharsets.ISO_8859_1);
            boolean reflect = text.contains("java/lang/reflect/Method");
            boolean instrument = text.contains("java/lang/instrument/Instrumentation");
            boolean scan = text.contains("classgraph/ScanResult");
            boolean methods = text.contains("getDeclaredMethods") || text.contains("getMethods");
            if (!reflect && !instrument && !scan && !methods) return bytes;
            org.objectweb.asm.tree.ClassNode node = new org.objectweb.asm.tree.ClassNode();
            new ClassReader(bytes).accept(node, 0);
            if (JavaCompatRedirects.runsOutsideTheGame(node.name) || node.name.startsWith(COMPAT_JDK)) return bytes;
            boolean changed = false;
            for (org.objectweb.asm.tree.MethodNode m : node.methods) {
                for (var insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (!(insn instanceof org.objectweb.asm.tree.MethodInsnNode call) || call.getOpcode() == org.objectweb.asm.Opcodes.INVOKESPECIAL
                            || call.getOpcode() == org.objectweb.asm.Opcodes.INVOKESTATIC) continue;
                    var scanned = JavaCompatRedirects.classScan(m.instructions, call, node.name);
                    if (scanned != null) {
                        insn = scanned;
                        changed = true;
                        continue;
                    }
                    String target = null;
                    if (call.owner.equals("java/lang/reflect/Method") && call.name.equals("invoke")
                            && call.desc.equals("(Ljava/lang/Object;[Ljava/lang/Object;)Ljava/lang/Object;")) {
                        target = COMPAT_JDK + "ModuleReaders";
                    } else if (call.owner.equals("java/lang/instrument/Instrumentation")
                            && (call.name.equals("addTransformer") || call.name.equals("removeTransformer"))) {
                        target = COMPAT_JDK + "InstrumentationCompat";
                    } else if (call.owner.equals("java/lang/Class") && (call.name.equals("getDeclaredMethods") || call.name.equals("getMethods"))) {
                        target = COMPAT_JDK + "MethodOrder";
                    }
                    if (target == null) continue;
                    var replacement = new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, target, call.name,
                            "(L" + call.owner + ";" + call.desc.substring(1), false);
                    m.instructions.set(call, replacement);
                    insn = replacement;
                    changed = true;
                }
            }
            if (!changed) return bytes;
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            return writer.toByteArray();
        } catch (RuntimeException e) {
            return bytes;
        }
    }

    /**
     * Coremod classes run before (and outside) the jar translation: calls to Guava methods that newer Guava moved
     * (Objects.firstNonNull, used by OpenMods' transformer helpers) are redirected the way translated mods' are.
     */
    private static byte[] guavaCalls(byte[] bytes) {
        try {
            String text = new String(bytes, java.nio.charset.StandardCharsets.ISO_8859_1);
            // also the (URLClassLoader) casts of dependency loaders (Galacticraft's plugin adds its libraries to the class path)
            // any Guava/Netty use: Guava 17's CharMatcher constants (ASJCore's PreConfiguration reads JAVA_LETTER_OR_DIGIT) became factory methods too
            if (!text.contains("com/google/common/") && !text.contains("io/netty/") && !text.contains("java/net/URLClassLoader")) return bytes;
            org.objectweb.asm.tree.ClassNode node = new org.objectweb.asm.tree.ClassNode();
            new ClassReader(bytes).accept(node, 0);
            if (JavaCompatRedirects.apply(node) == 0) return bytes;
            ClassWriter writer = MethodMaximums.writer(node);
            node.accept(writer);
            return writer.toByteArray();
        } catch (RuntimeException e) {
            return bytes;
        }
    }

    /**
     * FML's deobfuscation transformer (sorting index 1000) renamed every class it loaded, mod classes included: a coremod running before it that
     * believes it is in production writes Minecraft's 1.7.10 obfuscated names into another mod's class (a hook that
     * builds {@code new add(Ladb;II)V} and calls {@code rg.a(String)Lrf;}). Those become the MCP class and SRG member names here, as FML made them.
     * Only default-package names the 1.7.10 table knows are touched (the class itself excepted), so code already in MCP names is unchanged.
     *
     * <p>A class such a coremod wrote into has the obfuscated names for its own members too, those it takes over from the game's class it extends (Render Player
     * API's {@code ModelPlayer}: {@code a(Random)Lbix;} for {@code getRandomModelBox}); FML looked them up in the superclasses, so they are found there here.
     */
    static byte[] deobfNotch(String internalName, byte[] bytes, String mc) {
        byte[] others = deobfNotch(internalName, bytes, mc, false);
        return others == bytes ? bytes : deobfNotch(internalName, bytes, mc, true);
    }

    private static byte[] deobfNotch(String internalName, byte[] bytes, String mc, boolean own) {
        org.kylebeep.legacyconnector.loader.mapping.NotchNames notch = org.kylebeep.legacyconnector.loader.mapping.NotchNames.get(mc);
        if (notch.isEmpty()) return bytes;
        try {
            boolean[] changed = {false};
            ClassReader reader = new ClassReader(bytes);
            Map<String, String[]> above = new HashMap<>();
            if (own && reader.getSuperName() != null) {
                List<String> up = new ArrayList<>(List.of(reader.getSuperName()));
                up.addAll(List.of(reader.getInterfaces()));
                above.put(internalName, up.toArray(new String[0]));
            }
            Remapper remapper = new Remapper() {
                private boolean isNotch(String owner) {
                    return owner != null && owner.indexOf('/') < 0 && !owner.equals(internalName) && notch.mcpClass(owner) != null;
                }

                @Override
                public String map(String name) {
                    if (!isNotch(name)) return name;
                    changed[0] = true;
                    return notch.mcpClass(name);
                }

                @Override
                public String mapMethodName(String owner, String name, String desc) {
                    if (!isNotch(owner) && !above.containsKey(owner) || name.startsWith("<")) return name;
                    String srg = notch.method(owner, name, desc, above);
                    return srg == null ? name : srg;
                }

                @Override
                public String mapFieldName(String owner, String name, String desc) {
                    if (!isNotch(owner) && !above.containsKey(owner)) return name;
                    String srg = above.containsKey(owner) ? notch.typedField(owner, name, desc, above) : notch.field(owner, name, desc, above);
                    return srg == null ? name : srg;
                }
            };
            ClassWriter writer = new ClassWriter(0);
            reader.accept(new ClassRemapper(writer, remapper), 0);
            return changed[0] ? writer.toByteArray() : bytes;
        } catch (RuntimeException e) {
            LOG.debug("Legacy Connector: obfuscated names left in {}: {}", internalName, e.toString());
            return bytes;
        }
    }

    /** Patched methods may need a deeper operand stack than they declare; FML's writers computed it, so do the same. */
    static byte[] recomputeMaxs(byte[] bytes) {
        // A coremod's own ClassWriter merged frame types through LaunchWrapper's class loader; coremods whose writer cannot see a
        // type merge it to Object (a local both branches set to an EntityFX became Object, and the class failed to verify). The
        // frames are therefore recomputed here against the full legacy hierarchy; a type nothing knows keeps the coremod's frames.
        try {
            ClassReader reader = new ClassReader(bytes);
            ClassWriter writer = new CompatClassWriter(ClassWriter.COMPUTE_FRAMES);
            reader.accept(writer, ClassReader.SKIP_FRAMES);
            return writer.toByteArray();
        } catch (RuntimeException | LinkageError e) {
            // a type the merge does not know: compute again with such types merged to Object (see CompatClassWriter.lenient)
            try {
                byte[] out = CompatClassWriter.lenient(() -> {
                    ClassReader reader = new ClassReader(bytes);
                    ClassWriter writer = new CompatClassWriter(ClassWriter.COMPUTE_FRAMES);
                    reader.accept(writer, ClassReader.SKIP_FRAMES);
                    return writer.toByteArray();
                });
                // Object is right only where the merged value is not used as a class; where it is, the coremod's own frames are no worse
                if (CompatClassWriter.lenientFramesVerify(out)) {
                    LOG.debug("Recomputed the frames of {} with unknown types merged to Object ({})", new ClassReader(bytes).getClassName(), e.toString());
                    return out;
                }
                LOG.debug("Kept the coremod's frames of {}: types it merges are unknown here ({})", new ClassReader(bytes).getClassName(), e.toString());
            } catch (RuntimeException | LinkageError again) {
                // fall back to the coremod's own frames
            }
        }
        try {
            ClassReader reader = new ClassReader(bytes);
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            reader.accept(writer, 0);
            return writer.toByteArray();
        } catch (RuntimeException e) {
            return bytes;
        }
    }

    /**
     * The class renames of the forward layer ({@code ForwardRenames}: 1.6.4's {@code Configuration} is the shim's {@code config.Configuration}) applied to a class
     * the coremod loader defines, so untranslated 1.4.7-1.6.4 mod code a transformer runs names the shim's classes, as translated mods do.
     */
    static byte[] forwardRenames(byte[] bytes, LegacyVersion version) {
        if (version == null || version.forward() == null) return bytes;
        try {
            ClassWriter writer = new ClassWriter(0);
            new ClassReader(bytes).accept(new ClassRemapper(writer, new Remapper() {
                @Override
                public String map(String internalName) {
                    return org.kylebeep.legacyconnector.loader.mapping.ForwardRenames.map(version, internalName);
                }
            }), 0);
            return writer.toByteArray();
        } catch (RuntimeException e) {
            return bytes;
        }
    }

    /** Classes of coremods compiled against ASM 5 use names ASM 9 replaced, and JDK classes removed since Java 8 (see {@link LegacyRemapper#JDK_RELOCATIONS}). */
    private static byte[] modernizeApi(byte[] bytes) {
        bytes = mixinRelocatedAsm(bytes);
        bytes = CoremodPatches.apply(bytes);
        bytes = LegacyAsmVisitorApi.upgrade(bytes);
        bytes = guavaCalls(bytes);
        bytes = coremodPassRedirects(bytes);
        bytes = CompatType.apply(bytes);
        bytes = AsmNodeCompat.apply(bytes);
        bytes = AsmVisitorCompat.apply(bytes);
        Map<String, String> renames = new HashMap<>();
        // the whole table, as translated jars get it: coremod code that runs in this pass (a transformer's static data built through
        // sun.reflect.Reflection) needs the JDK replacements too; they are runtime classes this pass's class loader serves
        renames.putAll(LegacyRemapper.JDK_RELOCATIONS);
        renames.put("org/objectweb/asm/ClassWriter", "org/kylebeep/legacyconnector/loader/transform/CompatClassWriter");
        // Mixin's ClassWriter, which merges frame types from Mixin's class information; no Mixin is in reach of these transformers
        renames.put("org/spongepowered/asm/transformers/MixinClassWriter", "org/kylebeep/legacyconnector/loader/transform/CompatClassWriter");
        // ASM 6+ prints methods differently (" (itf)", typed LDC constants): coremods that checksum another mod's printed method need ASM 5's text
        renames.put("org/objectweb/asm/util/Textifier", "org/kylebeep/legacyconnector/loader/transform/CompatTextifier");
        boolean mentions = false;
        String text = new String(bytes, java.nio.charset.StandardCharsets.ISO_8859_1);
        for (String k : renames.keySet()) if (text.contains(k)) mentions = true;
        if (!mentions) return bytes;
        ClassReader reader = new ClassReader(bytes);
        ClassWriter writer = new ClassWriter(0);
        reader.accept(new ClassRemapper(writer, new Remapper() {
            @Override
            public String map(String internalName) {
                return renames.getOrDefault(internalName, internalName);
            }
        }), 0);
        return writer.toByteArray();
    }

    private static final String MIXIN_ASM = "org/spongepowered/asm/lib/";

    /**
     * SpongePowered Mixin before 0.8 shipped ASM relocated to {@code org.spongepowered.asm.lib}, and 1.7.10 coremods written against it
     * (GTNH's) build their class writers from that package. The mixin loaders that provided it are not loaded here, so a coremod class outside
     * Mixin itself is pointed at the real ASM, which those classes were a verbatim copy of.
     */
    static byte[] mixinRelocatedAsm(byte[] bytes) {
        if (!new String(bytes, java.nio.charset.StandardCharsets.ISO_8859_1).contains(MIXIN_ASM)) return bytes;
        ClassReader reader = new ClassReader(bytes);
        if (reader.getClassName().startsWith("org/spongepowered/")) return bytes;
        ClassWriter writer = new ClassWriter(0);
        reader.accept(new ClassRemapper(writer, new Remapper() {
            @Override
            public String map(String internalName) {
                return internalName.startsWith(MIXIN_ASM) ? "org/objectweb/asm/" + internalName.substring(MIXIN_ASM.length()) : internalName;
            }
        }), 0);
        return writer.toByteArray();
    }
}
