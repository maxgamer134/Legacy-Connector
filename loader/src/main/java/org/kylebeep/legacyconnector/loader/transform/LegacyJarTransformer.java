package org.kylebeep.legacyconnector.loader.transform;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.kylebeep.legacyconnector.loader.ClassRefs;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyModDecl;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.mapping.McpMappings;
import org.kylebeep.legacyconnector.loader.meta.ModMetadataGenerator;
import org.kylebeep.legacyconnector.loader.resource.LegacyResourceConverter;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.kylebeep.legacyconnector.loader.synth.SynthDemand;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.tree.ClassNode;

/**
 * Rewrites one legacy jar into a jar NeoForge can load. Pure function of (input jar, shim index, mappings):
 * the result is cached by the locator and reused on later launches.
 */
public final class LegacyJarTransformer {
    /**
     * Format number written into a translated jar's provenance file. It is NOT part of the cache key and needs no bump when the loader's
     * output changes: the key holds a content hash of the loader build ({@code loader-build-id.txt}), which changes with every loader change.
     */
    public static final int TRANSFORMER_VERSION = 310;
    /** Names the legacy coremod plugin class of a translated jar. */
    public static final String COREMOD_RESOURCE = "META-INF/legacyconnector-coremod.txt";
    /** The tweaker of the manifest (its translated name, the {@code TweakOrder}), which the run time sets up beside the coremod plugins. */
    public static final String TWEAKER_RESOURCE = "META-INF/legacyconnector-tweaker.txt";

    /**
     * Class files before Java 6 (version 50) carry no stack map frames: the JVM verifies them by type inference, and ASM refuses to write a
     * compressed frame into one. The rewriters that add branches insert frames for modern classes; an old class (JourneyMap 1.7.10 still
     * ships Java 5 classes) keeps none.
     */
    static void dropFramesOfOldClasses(org.objectweb.asm.tree.ClassNode node) {
        if ((node.version & 0xFFFF) >= org.objectweb.asm.Opcodes.V1_6) return;
        for (var m : node.methods) {
            if (m.instructions == null) continue;
            for (var insn : m.instructions.toArray()) {
                if (insn instanceof org.objectweb.asm.tree.FrameNode) m.instructions.remove(insn);
            }
        }
    }

    private static final String SERVICES = "META-INF/services/";
    private static final java.util.regex.Pattern PROVIDER_LINE = java.util.regex.Pattern.compile("(?m)^([ \t]*)([^#\\s]+)(?=[ \t]*(?:#|$))");

    private final ShimIndex shim;
    private final ClassLoader libraries;

    /** Lower-cased ids of the legacy mods being loaded, for {@code @Optional} stripping. */
    private java.util.Map<LegacyVersion, java.util.Set<String>> presentMods = java.util.Map.of();

    private java.util.List<org.kylebeep.legacyconnector.loader.LegacyModDecl> installedMods = java.util.List.of();
    private java.util.function.BiFunction<LegacyJar, LegacyModSet, MixinQueue.Decisions> mixinDecisions;

    public LegacyJarTransformer(ShimIndex shim, ClassLoader libraries) {
        this.shim = shim;
        this.libraries = libraries;
    }

    /** "CLIENT" / "SERVER", or null to keep both sides (offline checks). */
    private String side;

    public LegacyJarTransformer side(String side) {
        this.side = side;
        return this;
    }

    private CrossVersionPackages crossVersion = CrossVersionPackages.NONE;

    /** Packages that jars of several legacy versions define; each version links to its own copy. */
    private ModernLibraries modernLibraries = ModernLibraries.NONE;

    /** Modern mods whose ids legacy mods may list as required dependencies (see {@link ModernLibraries}). */
    public LegacyJarTransformer modernLibraries(ModernLibraries libs) {
        this.modernLibraries = libs;
        return this;
    }

    /** Lower-case ids of the required dependencies ({@code required-after:...}) of the mods of {@code jar}. */
    private static java.util.Set<String> requiredIds(LegacyJar jar) {
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (LegacyModDecl mod : jar.mods) {
            for (var dep : org.kylebeep.legacyconnector.loader.LegacyDependencies.parse(mod.dependencies)) {
                if (dep.required()) ids.add(org.kylebeep.legacyconnector.loader.LibraryBridges.alias(dep.id()).toLowerCase(java.util.Locale.ROOT));
            }
        }
        return ids;
    }

    public LegacyJarTransformer crossVersion(CrossVersionPackages crossVersion) {
        this.crossVersion = crossVersion;
        return this;
    }

    private java.util.Map<LegacyVersion, java.util.Set<String>> bundledByOtherVersions = java.util.Map.of();

    /** Which family's jars alone hold each class, for calls into other versions' classes ({@link CrossVersionCalls}). */
    private CrossVersionFit.Result crossVersionFit = CrossVersionFit.Result.NONE;

    public LegacyJarTransformer crossVersionFit(CrossVersionFit.Result fit) {
        this.crossVersionFit = fit;
        return this;
    }

    private final java.util.Map<LegacyVersion, LegacyRemapper> foreignRemappers = new java.util.concurrent.ConcurrentHashMap<>();

    /** A method descriptor of another version's jar as that jar's translation has it. */
    String foreignDesc(LegacyVersion version, String desc) {
        LegacyRemapper r = foreignRemappers.computeIfAbsent(version, v -> remapperFor(v, new SynthDemand()));
        synchronized (r) {
            return r.mapMethodDesc(desc);
        }
    }

    /**
     * Per version, the names of the classes that jars of the OTHER legacy versions hold. A 1.7.10 mod probing for an optional API (Thermal Expansion's
     * {@code Class.forName("buildcraft.api.tools.IToolWrench")}) must not have its use of it stubbed as absent when a 1.4.7 mod of the same game bundles it:
     * the probe succeeds at run time, so the code behind it has to be real.
     */
    /** {@code desc} of a {@code version} jar as its translated classes have it (the jar's game types moved to that version's shim). */
    public java.util.function.BiFunction<LegacyVersion, String, String> foreignDescriptors() {
        return this::foreignDesc;
    }

    public LegacyJarTransformer bundledByOtherVersions(java.util.Map<LegacyVersion, java.util.Set<String>> names) {
        this.bundledByOtherVersions = names;
        return this;
    }

    private LegacyRemapper remapperFor(LegacyVersion version, SynthDemand demand) {
        return remapperFor(version, null, demand);
    }

    /** {@code source} is the jar's {@link LegacyJar#sourceVersion} (null for the jars hosted as what they are); 1.11.2 adds its MCP names and class renames. */
    private LegacyRemapper remapperFor(LegacyVersion version, LegacyVersion source, SynthDemand demand) {
        boolean from1112 = source != null && source.isSourceOn1122() && version == LegacyVersion.V1_12_2;
        LegacyRemapper remapper = new LegacyRemapper(version, McpMappings.forVersion(from1112 ? source : version), shim, demand);
        remapper.source(source);
        if (from1112) {
            remapper.sourceRenames(org.kylebeep.legacyconnector.loader.mapping.ForwardRenames.forVersion(source));
            remapper.sourceMembers(org.kylebeep.legacyconnector.loader.mapping.ForwardMembers.forVersion(source));
        }
        remapper.crossVersion(crossVersion);
        remapper.crossFills(crossVersionFit.fills().getOrDefault(version.family(), CrossFillTable.NONE));
        return remapper;
    }

    /** Rewrites a legacy class before translation (legacy coremods' class transformers); null leaves classes as shipped. */
    public interface ClassPatcher {
        byte[] patch(LegacyJar jar, String internalName, byte[] bytes);
    }

    private ClassPatcher patcher;

    public LegacyJarTransformer patcher(ClassPatcher patcher) {
        this.patcher = patcher;
        return this;
    }

    /** For which translations the user's jar serves the unchanged files (class-only cache, {@link org.kylebeep.legacyconnector.loader.OverlayJars}); null writes whole jars. */
    private java.util.function.BiPredicate<LegacyJar, Path> overlays;

    /** Writes class-only translations for the jars and outputs {@code which} accepts (the game launch; offline tools keep whole jars). */
    public LegacyJarTransformer overlays(java.util.function.BiPredicate<LegacyJar, Path> which) {
        this.overlays = which;
        return this;
    }

    /** The user's jar that serves the unchanged files of {@code output}, or null to write it whole. */
    Path overlayOriginal(LegacyJar jar, Path output) {
        return overlays != null && overlays.test(jar, output) ? jar.existing() : null;
    }

    private LegacyAccessTransformers accessTransformers;

    /** The set's legacy access transformers (FMLAT), applied to every jar's classes before the coremods, as FML did. */
    public LegacyJarTransformer accessTransformers(LegacyAccessTransformers accessTransformers) {
        this.accessTransformers = accessTransformers == null || accessTransformers.isEmpty() ? null : accessTransformers;
        return this;
    }

    private List<LegacyJar> annotationMixinSet;
    private org.kylebeep.legacyconnector.loader.transform.compat.AnnotationMixins1122 annotationMixins;

    /** The set whose annotation mixins ({@link org.kylebeep.legacyconnector.loader.transform.compat.AnnotationMixins1122}) are applied to its 1.12.2 jars. */
    public LegacyJarTransformer annotationMixins(List<LegacyJar> set) {
        this.annotationMixinSet = List.copyOf(set);
        this.annotationMixins = null;
        return this;
    }

    /** Read from the jars when the first 1.12.2 jar is: a launch that translates nothing reads none. */
    private synchronized org.kylebeep.legacyconnector.loader.transform.compat.AnnotationMixins1122 annotationMixins() {
        if (annotationMixins == null) annotationMixins = org.kylebeep.legacyconnector.loader.transform.compat.AnnotationMixins1122.of(annotationMixinSet,
                id -> presentMods.getOrDefault(LegacyVersion.V1_12_2, java.util.Set.of()).contains(id));
        return annotationMixins;
    }

    /** {@code others}: original class names of the other jars of the set; {@code peers}: their classes (empty while the jars are only scanned). */
    private Contents readPatched(LegacyJar jar, java.util.Set<String> others, Map<String, ClassInfo> peers) throws IOException {
        return readPatched(jar, others, peers, null);
    }

    /** As above; {@code deferred}: keeps the jar's large assets out of the heap until the translated jar is written (null: read whole). */
    private Contents readPatched(LegacyJar jar, java.util.Set<String> others, Map<String, ClassInfo> peers,
            org.kylebeep.legacyconnector.loader.DeferredAssets deferred) throws IOException {
        Contents c = readBeforeCoremods(jar, others, deferred);
        patch(jar, c, c.classes.keySet(), () -> {});
        return afterCoremods(jar, c, peers);
    }

    /** The jar as the legacy coremods get to see it. */
    private Contents readBeforeCoremods(LegacyJar jar, java.util.Set<String> others) throws IOException {
        return readBeforeCoremods(jar, others, null);
    }

    private Contents readBeforeCoremods(LegacyJar jar, java.util.Set<String> others, org.kylebeep.legacyconnector.loader.DeferredAssets deferred) throws IOException {
        Contents c = read(jar, deferred);
        // Forge gave obfuscated names their SRG names before any coremod or access transformer saw the class
        c.notes.addAll(ObfuscatedNames.apply(jar, c.classes, others, () -> c.foreignLetters[0] = true));
        if (accessTransformers != null && jar.version != LegacyVersion.V1_20_1) {
            int[] opened = {0};
            c.classes.replaceAll((name, bytes) -> {
                byte[] result = accessTransformers.apply(name, bytes);
                if (result != bytes) opened[0]++;
                return result;
            });
            if (opened[0] > 0) c.notes.add("A legacy access transformer of the set widens " + opened[0] + " class(es) of this jar");
        }
        if (jar.version == LegacyVersion.V1_12_2
                && org.kylebeep.legacyconnector.loader.transform.compat.LateMixinBootstrap1122.adapt(jar, c.classes, c.other)) {
            c.notes.add("The early mixin calls its bootstrap completion callback on mod construction; NeoForge registers the late config");
        }
        return c;
    }

    /** Shows the jar's classes to the legacy coremods, in the order of {@code names}. */
    private void patch(LegacyJar jar, Contents c, java.util.Collection<String> names, Runnable seen) {
        if (patcher == null) return;
        for (String name : names) {
            seen.run();
            // a multi-release jar's copy for this Java is here under the class's own name (MultiReleaseCopies), as a class loader hands it to a coremod
            if (!name.startsWith("META-INF/")) c.classes.computeIfPresent(name, (n, bytes) -> patcher.patch(jar, n, bytes));
        }
    }

    private Contents afterCoremods(LegacyJar jar, Contents c, Map<String, ClassInfo> peers) throws IOException {
        if (annotationMixinSet != null && jar.version == LegacyVersion.V1_12_2) {
            var mixins = annotationMixins();
            int[] changed = {0};
            if (!mixins.isEmpty()) c.classes.replaceAll((name, bytes) -> {
                byte[] result = name.startsWith("META-INF/") ? bytes : mixins.apply(bytes);
                if (result != bytes) changed[0]++;
                return result;
            });
            if (changed[0] > 0) c.notes.add("Annotation mixins of the set add members to " + changed[0] + " class(es) of this jar");
        }
        if (patcher != null) {
            // what coremods added to Minecraft's classes (interfaces and their accessors) becomes mixins on the shim classes, translated with the jar
            CoremodAdditionMixins.addTo(jar, c.classes, shim);
            // direct reads and writes of the fields coremods added to Minecraft's classes (hook classes, rewritten bodies) go to the same per-object state
            int fieldAccesses = CoremodAddedFields.rewrite(jar, c.classes, shim, peers);
            if (fieldAccesses > 0) c.notes.add(fieldAccesses + " access(es) of fields legacy coremods added to Minecraft's classes read and write the per-object coremod state");
        }
        c.notes.addAll(org.kylebeep.legacyconnector.loader.transform.compat.TinkersLoaded1122.apply(jar, c.classes));
        // mixins that name their target as text: the refmap's name for it, before anything asks what they target
        if (LegacyMixinConfigs.handles(jar.version)) c.notes.addAll(MixinTargetNames.apply(c.classes, c.other));
        // the mod's calls of its own accessor/invoker mixin interfaces on vanilla classes access the vanilla class directly
        if (LegacyMixinConfigs.handles(jar.version)) c.notes.addAll(AccessorCalls.rewrite(c.classes, c.other));
        // mixins on vanilla classes: their @Shadow fields become accesses of the vanilla class, translated like the mod's own code
        if (LegacyMixinConfigs.handles(jar.version)) c.notes.addAll(LegacyMixinConfigs.retargetShadowFields(c.classes));
        // handlers of mixins on vanilla classes that stand on their own: hooks at the same place of the modern game, if the mixin itself does not apply
        jar.mixinHooks = VanillaMixinHooks.extract(jar, c.classes, c.other);
        // Beta 1.7.3 jars are obfuscated: named first, then relocated like the other families
        if (jar.version == LegacyVersion.VB1_7_3) c.notes.addAll(BetaDeobfuscator.apply(jar, c.classes, c.other, shim));
        String ownArmor = OwnArmorNames.keep(jar.sourceVersion != null ? jar.sourceVersion : jar.version, c.classes, c.other);
        if (ownArmor != null) c.notes.add(ownArmor);
        // Minecraft 1.2.5 jars (opt-in) are renamed to 1.4.7's obfuscation first and are 1.4.7 jars from here on
        if (jar.sourceVersion != null && jar.sourceVersion.isNotchSource()) {
            if (!jar.droppedClasses.isEmpty()) {
                int before = c.classes.size();
                c.classes.keySet().removeAll(jar.droppedClasses);
                c.notes.add("Left out " + (before - c.classes.size()) + " class(es) another jar of the set owns (the mod that owns a package wins, see Mc125Builds)");
            }
            c.notes.addAll(Notch125To147.apply(jar, c.classes, shim));
        }
        else if (jar.neighbour != null) c.notes.add(NeighbourNames.apply(jar.neighbour, jar.version.id(), c.classes));
        c.notes.addAll(editedEnums(c.classes, jar.version));
        c.notes.addAll(editedMembers(c.classes, jar.version, shim));
        return c;
    }

    /**
     * What a 1.4.7 to 1.6.4 jar mod added to its obfuscated copies of game classes, which its own classes use ({@link EditedMembers}; 1.0 to 1.3.2 do it in their own name
     * step). The copies themselves are left out afterwards ({@link #dropBundledVanilla}), which is how they are recognised here: a notch name of the version
     * whose SourceFile is the vanilla class's. A class of the same letters that is the mod's own is not one.
     */
    static List<String> editedMembers(Map<String, byte[]> classes, LegacyVersion version, org.kylebeep.legacyconnector.loader.shim.ShimIndex shim) {
        if (!version.numericIds()) return List.of();
        org.kylebeep.legacyconnector.loader.mapping.NotchNames notch = org.kylebeep.legacyconnector.loader.mapping.NotchNames.get(version.id());
        if (notch == null || notch.isEmpty()) return List.of();
        EditedMembers.Game game = new EditedMembers.Game() {
            private final Map<String, Boolean> names = new java.util.HashMap<>();

            @Override
            public boolean hasClass(String name) {
                return names.computeIfAbsent(name, n -> {
                    if (n.indexOf('/') >= 0 || notch.mcpClass(n) == null) return false;
                    byte[] own = classes.get(n);
                    return own == null || vanillaCopy(own, notch.mcpClass(n));
                });
            }

            @Override
            public boolean hasMember(String owner, String name, String desc) {
                return desc.startsWith("(") ? notch.method(owner, name, desc, null) != null : notch.field(owner, name, null) != null;
            }

            @Override
            public String superOf(String name) {
                String[] up = notch.supertypes(name);
                return up == null ? null : up[0];
            }

            // one name for the field however it is reached: a layer that draws for the mod reads it as CoremodFields names it
            @Override
            public String stateName(String name) {
                String mcp = notch.mcpClass(name);
                return mcp.substring(mcp.lastIndexOf('/') + 1);
            }
        };
        List<String> notes = new java.util.ArrayList<>(EditedMembers.apply(classes, game, (owner, member) -> Notch125To147.provided(shim, notch.mcpClass(owner), member)));
        notes.addAll(EditedParticles.apply(classes, game::hasClass));
        return notes;
    }

    /** Whether the class file was compiled from the vanilla class of that MCP name. */
    private static boolean vanillaCopy(byte[] bytes, String mcp) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_FRAMES);
            String outer = mcp.substring(mcp.lastIndexOf('/') + 1);
            int dollar = outer.indexOf('$');
            if (dollar >= 0) outer = outer.substring(0, dollar);
            String source = node.sourceFile == null ? "" : node.sourceFile.replaceAll("INNER\\d+(?=\\.java$)", "");
            return source.equals(outer + ".java");
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Constants a 1.4.7 to 1.6.4 jar mod wrote into its obfuscated copy of a game enum ({@link EditedEnums}; the older versions and Beta do it in their own name step). */
    static List<String> editedEnums(Map<String, byte[]> classes, LegacyVersion version) {
        if (!version.numericIds()) return List.of();
        org.kylebeep.legacyconnector.loader.mapping.NotchNames notch = org.kylebeep.legacyconnector.loader.mapping.NotchNames.get(version.id());
        if (notch.isEmpty()) return List.of();
        return EditedEnums.apply(classes, new EditedEnums.Game() {
            @Override
            public boolean hasClass(String name) {
                return name.indexOf('/') < 0 && notch.mcpClass(name) != null;
            }

            @Override
            public boolean hasField(String owner, String name, String desc) {
                return notch.field(owner, name, null) != null;
            }
        });
    }

    /** The installed legacy mods; an id with a version family in front ({@code 1.7.10:Name}, a library bridged for that family only) counts for its jars. */
    public LegacyJarTransformer presentMods(java.util.Collection<String> legacyIds) {
        java.util.Map<LegacyVersion, java.util.Set<String>> byFamily = new java.util.EnumMap<>(LegacyVersion.class);
        for (LegacyVersion v : LegacyVersion.values()) {
            java.util.Set<String> s = new java.util.HashSet<>();
            for (String id : presentFor(legacyIds, v)) s.add(id.toLowerCase(java.util.Locale.ROOT));
            byFamily.put(v, s);
        }
        this.presentMods = byFamily;
        return this;
    }

    /** The installed legacy mods with their names and versions, for mixins made for some versions of another mod. */
    public LegacyJarTransformer installedMods(java.util.Collection<org.kylebeep.legacyconnector.loader.LegacyModDecl> mods) {
        this.installedMods = java.util.List.copyOf(mods);
        return this;
    }

    /** Answers which mixins of a jar its own code would apply ({@link MixinQueue}); null where no coremods run. */
    public LegacyJarTransformer mixinDecisions(java.util.function.BiFunction<LegacyJar, LegacyModSet, MixinQueue.Decisions> decisions) {
        this.mixinDecisions = decisions;
        return this;
    }

    /** The ids of {@link #presentMods} that count for a jar of {@code version}, without the family. */
    public static java.util.List<String> presentFor(java.util.Collection<String> ids, LegacyVersion version) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (String id : ids) {
            int colon = id.indexOf(':');
            if (colon < 0) out.add(id);
            else if (id.substring(0, colon).equals(version.family().id())) out.add(id.substring(colon + 1));
        }
        return out;
    }

    public static final class Result {
        public final LinkReport links = new LinkReport();
        /** Legacy API this jar needs synthesized (see {@code SynthJarBuilder}). */
        public final SynthDemand demand = new SynthDemand();
        public final List<String> notes = new ArrayList<>();
        /** 1.7.10: every handler of the jar's mixins on the game's own classes and what became of it ({@link MixinsInPlace1710}), for the offline check. */
        public final List<String> mixinsInPlace = new ArrayList<>();
        /** 1.20.1 pipeline: what became of the jar's mixins, for the offline survey ({@link Mixin1201Survey}); null when the jar went another way. */
        Mixin1201.Stats mixins;

        /** The mixin classes, injection targets and accessors the translation dropped because 1.21.1 has no place for them, one line each. */
        public List<String> mixinDropped() {
            if (mixins == null) return List.of();
            List<String> out = new ArrayList<>(mixins.dropped);
            mixins.repair.droppedTargets.forEach(t -> out.add(t.replace('\t', ' ')));
            return out;
        }
        public int classes;
        public int compatRedirects;
        public int virtualFieldRedirects;
        public int droppedShimDuplicates;
        /** 1.20.1: symbols of Minecraft 1.21.1 / NeoForge the mod references that do not exist and were replaced by stand-ins (SoftLink1201). */
        public int softLinked;
        /** The stand-ins, one entry per symbol: {@code class owner}, {@code method owner.name(desc)}, {@code field owner.name:desc} (internal names). */
        public final List<String> softSymbols = new ArrayList<>();
        /** The part of {@link #softSymbols} that mixin handler bodies refer to (same format). */
        public final List<String> softMixinSymbols = new ArrayList<>();
        /** Per entry of {@link #softSymbols}: the methods ({@code class.name(desc)}) that refer to it (offline gap report only). */
        public final Map<String, java.util.Set<String>> softSites = new java.util.TreeMap<>();
    }

    /** Raw contents of a legacy jar. */
    /** {@code foreignLetters}: one flag, set when the jar's obfuscated names are another release's. */
    private record Contents(Map<String, byte[]> classes, Map<String, byte[]> other, Manifest manifest, List<String> notes, boolean[] foreignLetters) {}

    private static Contents read(LegacyJar jar) throws IOException {
        return read(jar, null);
    }

    private static Contents read(LegacyJar jar, org.kylebeep.legacyconnector.loader.DeferredAssets deferred) throws IOException {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        Map<String, byte[]> other = new LinkedHashMap<>();
        Manifest manifest = null;
        try (ZipFile zip = new ZipFile(jar.existing().toFile())) {
            MultiReleaseCopies copies = MultiReleaseCopies.of(zip);
            // counts the deferred assets only, as before this read had no limit on the rest
            var budget = new org.kylebeep.legacyconnector.loader.ArchiveBudget(Long.MAX_VALUE, Long.MAX_VALUE);
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                if (e.isDirectory() || ClassRefs.isMacFile(e.getName())) continue;
                byte[] data;
                if (deferred != null && deferred.wants(e)) {
                    data = deferred.take(e, budget);
                } else {
                    try (InputStream in = zip.getInputStream(e)) {
                        data = in.readAllBytes();
                    }
                }
                String name = e.getName();
                if (name.matches("(?i)(.*/)?(lib|libs|libraries)/[^/]+\\.jar")) {
                    // A library bundled inside the mod (IC2's EJML): its classes join the mod's own, as if it had
                    // been put on the classpath by the mod's coremod. The file itself stays: a mod may open or unpack it.
                    other.put(name, data);
                    MultiReleaseCopies its = MultiReleaseCopies.of(data);
                    try (java.util.zip.ZipInputStream nested = new java.util.zip.ZipInputStream(new ByteArrayInputStream(data))) {
                        for (ZipEntry n; (n = nested.getNextEntry()) != null; ) {
                            String nn = its.nameOf(n.getName());
                            if (nn == null || n.isDirectory() || nn.startsWith("META-INF/") && !nn.startsWith("META-INF/services/")) continue;
                            byte[] bytes = nested.readAllBytes();
                            if (nn.endsWith(".class") && ClassRefs.isClassFile(bytes)) classes.putIfAbsent(nn.substring(0, nn.length() - 6), bytes);
                            else if (nn.startsWith(SERVICES)) other.merge(nn, bytes, LegacyJarTransformer::joinProviders);
                            else other.putIfAbsent(nn, bytes);
                        }
                    }
                    continue;
                }
                // every copy for a later Java stays a file; the one this Java takes is the class, instead of the file outside the folder
                if (MultiReleaseCopies.isCopy(name)) other.put(name, data);
                name = copies.nameOf(name);
                if (name == null) continue;
                if (name.equals(JarFile.MANIFEST_NAME)) {
                    manifest = org.kylebeep.legacyconnector.loader.LenientManifest.read(data);
                } else if (name.endsWith(".class") && name.startsWith("java/")) {
                    // a stray class in the JDK's own package tree (JEI 1.12.2 ships java/mezz/jei/config/Tags): Java 8 never loaded it, but
                    // the module layer refuses to define such a package at all and the game does not start
                    continue;
                } else if (name.endsWith(".class") && misfiledClass(name, data)) {
                    // a class file kept as data under assets/ or data/ (TFC Florae carries the TFC classes it replaces there): its internal name is
                    // not its path, so no class loader would load it from here; it stays a resource the mod reads
                    other.put(name, data);
                } else if (name.endsWith(".class") && ClassRefs.isClassFile(data)) {
                    classes.put(name.substring(0, name.length() - 6), data);
                } else if (name.startsWith(SERVICES)) {
                    other.merge(name, data, LegacyJarTransformer::joinProviders);
                } else {
                    other.put(name, data);
                }
            }
        }
        if (jar.version == LegacyVersion.VB1_7_3) stripInstallRoot(classes, other);
        for (var e : jar.adoptedResources.entrySet()) other.putIfAbsent(e.getKey(), e.getValue());
        return new Contents(classes, other, manifest, new ArrayList<>(), new boolean[1]);
    }

    /**
     * Beta mod archives keep the files that were copied into minecraft.jar under one folder ({@code jar/mod_X.class}, {@code jar/moon/earth.png}).
     * The folder is the install root, read from where each class sits against its own package name; the mod asks for its resources
     * ({@code /moon/earth.png}) as if the root were the jar's root, so the files below it move there.
     */
    private static void stripInstallRoot(Map<String, byte[]> classes, Map<String, byte[]> other) {
        String root = null;
        for (var c : classes.entrySet()) {
            String internal;
            try { internal = new org.objectweb.asm.ClassReader(c.getValue()).getClassName(); }
            catch (RuntimeException e) { return; }
            String key = c.getKey();
            if (key.equals(internal)) return; // a class at its package's own path: the jar root is the install root
            if (!key.endsWith("/" + internal)) return;
            String found = key.substring(0, key.length() - internal.length());
            if (root == null) root = found; else if (!root.equals(found)) return;
        }
        if (root == null || root.isEmpty()) return;
        for (var entry : List.copyOf(other.entrySet())) {
            if (!entry.getKey().startsWith(root)) continue;
            other.remove(entry.getKey());
            other.putIfAbsent(entry.getKey().substring(root.length()), entry.getValue());
        }
    }

    /**
     * Classes a legacy jar ships inside Minecraft/Forge packages: either a copy of something the shim already
     * provides (dropped - one canonical copy must exist) or a mod-owned addition (moved to a private package,
     * otherwise it would split a package with the runtime module and JPMS refuses to boot). Returns the number dropped.
     */
    private static void preventCollisions(Map<String, byte[]> classes, LegacyRemapper remapper) {
        for (byte[] data : classes.values()) {
            try {
                ClassNode n = new ClassNode();
                // Instructions are needed to see a class calling an inherited method under its SRG name while declaring the readable one
                // (Twilight Forest's Naga: getMaximumHomeDistance() { return func_110174_bM(); } would recurse once renamed); only classes
                // that mention an SRG method name can do that.
                // (and a notch-named class: its inherited calls collide with its own declarations without any func_ name, The Lion King's quiver)
                new ClassReader(data).accept(n, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                remapper.preventCollisions(n);
            } catch (RuntimeException ignored) {
                // unreadable classes are reported later
            }
        }
    }

    private static final List<String> PROVIDED_LIBRARIES = List.of("it/unimi/dsi/fastutil/", "com/google/common/", "com/google/thirdparty/", "com/google/gson/",
            "org/slf4j/", "org/apache/logging/", "io/netty/", "org/joml/", "org/apache/commons/lang3/", "org/apache/commons/io/", "org/apache/commons/codec/",
            "com/google/errorprone/", "com/google/j2objc/", "org/checkerframework/", "org/jetbrains/annotations/");

    /**
     * A class of a library the game ships (commons-lang3, Guava, Netty...): dropped from every legacy jar and served by the game's copy, so
     * it is never relocated either (a relocated reference would point at a copy no jar has any more).
     */
    public static boolean isProvidedLibrary(String internalName) {
        return PROVIDED_LIBRARIES.stream().anyMatch(internalName::startsWith) && !isOptionalNativeClass(internalName);
    }

    /**
     * A class of Netty's optional native transports (kqueue, epoll...) the game's own Netty does not ship (it has no kqueue): a mod that
     * bundles Netty and names them in its network code keeps its copy, which is a package of its own and so splits nothing. The
     * rest of a bundled Netty is dropped for the game's. The game's Netty is recognised by its core classes being visible here.
     */
    private static boolean isOptionalNativeClass(String name) {
        if (!name.startsWith("io/netty/channel/kqueue/") && !name.startsWith("io/netty/channel/epoll/") && !name.startsWith("io/netty/channel/unix/")
                && !name.startsWith("io/netty/channel/uring/")) {
            return false;
        }
        try {
            ClassLoader cl = LegacyJarTransformer.class.getClassLoader();
            if (cl == null || cl.getResource("io/netty/channel/Channel.class") == null) return false;
            return cl.getResource(name + ".class") == null;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * The bundled libraries (package roots) of which a jar with these class names holds fewer than 20 classes: a patch, not a copy of the library.
     * Those classes do not stay in the translated jar.
     */
    public static List<String> partialLibraryCopies(java.util.Collection<String> classNames) {
        List<String> out = new java.util.ArrayList<>();
        for (String lib : List.of("com/typesafe/config/", "akka/")) {
            if (classNames.stream().filter(n -> n.startsWith(lib)).count() < 20) out.add(lib);
        }
        return out;
    }

    /** Libraries that are more than annotations, each with a class every release of it has. */
    private static final Map<String, String> LIBRARY_MARKS = Map.ofEntries(Map.entry("it/unimi/dsi/fastutil/", "it/unimi/dsi/fastutil/Hash"),
            Map.entry("com/google/common/", "com/google/common/base/Preconditions"), Map.entry("com/google/gson/", "com/google/gson/Gson"),
            Map.entry("org/slf4j/", "org/slf4j/Logger"), Map.entry("org/apache/logging/", "org/apache/logging/log4j/Logger"),
            Map.entry("io/netty/", "io/netty/channel/Channel"), Map.entry("org/joml/", "org/joml/Vector3f"),
            Map.entry("org/apache/commons/lang3/", "org/apache/commons/lang3/StringUtils"), Map.entry("org/apache/commons/io/", "org/apache/commons/io/IOUtils"),
            Map.entry("org/apache/commons/codec/", "org/apache/commons/codec/DecoderException"));

    /**
     * The bundled classes of a library the game ships that the game's release of it does not have and the mod's code names, itself or through another such
     * class: on 1.7.10's class path they loaded beside the library, for every mod. A whole bundled library also holds inner parts the game's release did
     * without; nobody asks for those, and one the layer has another class for is that class ({@link LegacyRemapper#standIn}): its calls lead there. A jar with
     * some classes in the library's packages but not the library is where they come from: all of those stay, since another jar may be the one that names
     * them, but for the inner classes of one that is replaced. Empty where the game's copy cannot be looked at.
     */
    private java.util.Set<String> missingFromTheGame(Map<String, byte[]> classes, LegacyRemapper remapper) {
        java.util.Set<String> missing = new java.util.HashSet<>(), named = new java.util.HashSet<>();
        Map<String, Boolean> visible = new java.util.HashMap<>();
        for (String name : classes.keySet()) {
            // the native transports are no provided library: they stay in their own package, where the native library looks for its classes
            if (!isProvidedLibrary(name)) continue;
            if (replaced(name, remapper)) continue;
            for (var mark : LIBRARY_MARKS.entrySet()) {
                if (!name.startsWith(mark.getKey()) || !visible.computeIfAbsent(mark.getValue(), this::gameHas) || gameHas(name)) continue;
                missing.add(name);
                if (!classes.containsKey(mark.getValue()) && !partOfReplaced(name, remapper)) named.add(name);
            }
        }
        if (missing.isEmpty()) return missing;
        java.util.ArrayDeque<String> ask = new java.util.ArrayDeque<>(named);
        for (String name : classes.keySet()) if (!isProvidedLibrary(name)) ask.add(name);
        while (!ask.isEmpty()) {
            for (String text : ConstantPoolTexts.of(classes.get(ask.remove()))) {
                for (String name : ConstantPoolTexts.classesIn(text)) if (missing.contains(name) && named.add(name)) ask.add(name);
            }
        }
        return named;
    }

    /** Whether the layer has another class for this one. */
    private boolean replaced(String name, LegacyRemapper remapper) {
        String other = remapper.standIn(name);
        return other != null && (!isProvidedLibrary(other) || gameHas(other));
    }

    private boolean partOfReplaced(String name, LegacyRemapper remapper) {
        for (int inner = name.lastIndexOf('$'); inner > 0; inner = name.lastIndexOf('$', inner - 1)) if (replaced(name.substring(0, inner), remapper)) return true;
        return false;
    }

    private boolean gameHas(String name) {
        ClassLoader loader = libraries != null ? libraries : LegacyJarTransformer.class.getClassLoader();
        return loader != null && loader.getResource(name + ".class") != null;
    }

    /** A ModLoader API class (or a nested one) in the default package of a 1.4.7 or 1.5.2 jar, which the shim provides. */
    private boolean shippedModLoaderCopy(LegacyVersion version, String name) {
        if (name.indexOf('/') >= 0 || version != LegacyVersion.V1_4_7 && version != LegacyVersion.V1_5_2) return false;
        int inner = name.indexOf('$');
        String outer = inner < 0 ? name : name.substring(0, inner);
        if (!org.kylebeep.legacyconnector.loader.Mc125Jars.MODLOADER_API.contains(outer)) return false;
        String forwarded = org.kylebeep.legacyconnector.loader.mapping.ForwardRenames.map(version, "net/minecraft/src/" + outer);
        return shim.contains(version.linkPrefix() + forwarded) || version.forward() != null && shim.contains(version.shimPrefix() + forwarded);
    }

    private boolean shimHas(LegacyVersion version, String name) {
        String forwarded = org.kylebeep.legacyconnector.loader.mapping.ForwardRenames.map(version, name);
        return shim.contains(version.linkPrefix() + forwarded)
                || version.forward() != null && shim.contains(version.shimPrefix() + forwarded);
    }

    /** The enum whose constant body the class is ({@code Outer$2 extends Outer}, flagged as enum), or null. */
    static String enumConstantBodyOf(String name, byte[] bytes) {
        int at = name.lastIndexOf('$');
        if (bytes == null || at < 0 || at == name.length() - 1 || !name.substring(at + 1).chars().allMatch(Character::isDigit)) return null;
        String owner = name.substring(0, at);
        ClassReader reader = new ClassReader(bytes);
        return owner.equals(reader.getSuperName()) && (reader.getAccess() & org.objectweb.asm.Opcodes.ACC_ENUM) != 0 ? owner : null;
    }

    int relocateBundled(LegacyJar jar, Map<String, byte[]> classes, LegacyRemapper remapper) {
        String privateRoot = "legacyconnector_extra/" + (jar.hasMods() ? jar.mods.get(0).modernId() : LegacyModDecl.toModernId(stripJar(jar.fileName()))) + "/";
        boolean bundlesBetaTwl = jar.version == LegacyVersion.VB1_7_3
                && classes.keySet().stream().anyMatch(name -> name.startsWith("de/matthiasmann/twl/"));
        int dropped = 0;
        // Forge 1.12.2 shipped typesafe config and akka; the runtime bundles them. A mod that overrides a class or two of them (OpenComputers
        // patches one in com.typesafe.config.impl) would split the package with that module: its few classes go, a full shaded copy stays.
        // (Any legacy version: OpenComputers 1.7.10 patches it the same way.) The loader puts the dropped ones into its library copy (BundledLibraries).
        List<String> partial = partialLibraryCopies(classes.keySet());
        java.util.Set<String> missingFromTheGame = missingFromTheGame(classes, remapper);
        for (String name : List.copyOf(classes.keySet())) {
            if (missingFromTheGame.contains(name)) {
                // in a package of the jar's own: the library's packages are the game's module's
                remapper.override(name, privateRoot + name);
                continue;
            }
            if (partial.stream().anyMatch(name::startsWith)) {
                classes.remove(name);
                dropped++;
                continue;
            }
            // Libraries the game already ships: a second copy would split the package between two modules.
            if (PROVIDED_LIBRARIES.stream().anyMatch(name::startsWith) && !isOptionalNativeClass(name)) {
                classes.remove(name);
                dropped++;
                continue;
            }
            if (bundlesBetaTwl && name.startsWith("de/matthiasmann/twl/")) {
                // Beta GuiAPI routes TWL references to the shared synth namespace. Keep that same name for
                // bundled definitions, but mark their packages as supplied by this translated jar so the
                // shared synth jar does not export a second copy of those JPMS packages.
                String synthName = jar.version.synthPrefix()
                        + org.kylebeep.legacyconnector.loader.mapping.ForwardRenames.flat(jar.version, name);
                remapper.provideSynthClass(name, synthName);
                continue;
            }
            if (shippedModLoaderCopy(jar.version, name)) {
                // a mod that ships its own copy of ModLoader (1.4.7 to 1.5.2 zips): ours answers for it, and the copy names game classes by letters
                classes.remove(name);
                dropped++;
                continue;
            }
            if (name.indexOf('/') < 0) {
                // The default package (ModLoader's mod_* classes, reobfuscated helpers): a named module cannot hold classes outside a package.
                remapper.override(name, privateRoot + "root/" + name);
                for (LegacyModDecl mod : jar.mods) if (name.equals(mod.mainClass)) mod.mainClass = privateRoot + "root/" + name;
                continue;
            }
            if (!remapper.relocatedRoot(name) && !remapper.relocatedForVersion(name)) continue;
            String enumOwner = enumConstantBodyOf(name, classes.get(name));
            if (shimHas(jar.version, name) || enumOwner != null && shimHas(jar.version, enumOwner)) {
                // a constant body of a bundled enum goes with its enum: only that enum's initialiser names it, and it cannot extend the shim's
                classes.remove(name);
                dropped++;
            } else {
                remapper.override(name, privateRoot + name);
            }
        }
        // Classes in the default package (ModLoader-style mod_X, MCreator's mcreator_X, a mod compiled without a package): a named module cannot hold
        // them (the class loader never finds them), so they move into a private package of the jar.
        for (String name : List.copyOf(classes.keySet())) {
            if (name.indexOf('/') < 0 && !name.startsWith(privateRoot)) remapper.override(name, privateRoot + "root/" + name);
        }
        for (LegacyModDecl mod : jar.mods) {
            if (mod.mainClass != null && mod.mainClass.indexOf('/') < 0 && classes.containsKey(mod.mainClass)) mod.mainClass = privateRoot + "root/" + mod.mainClass;
        }
        // A mod whose own classes live under a relocated root (Engender: net.minecraft.AgeOfMinecraft.*) moved with them.
        for (LegacyModDecl mod : jar.mods) {
            if (mod.mainClass != null && classes.containsKey(mod.mainClass) && remapper.relocatedRoot(mod.mainClass)) {
                mod.mainClass = privateRoot + mod.mainClass;
            }
        }
        // A mod class in a package that another version's jar or a modern mod also defines moved with the package (CodeChickenLib's codechicken.lib.CodeChickenLib
        // exists in the 1.21.1 CodeChickenLib too): the entrypoint must name the moved copy.
        for (LegacyModDecl mod : jar.mods) {
            if (mod.mainClass == null || !classes.containsKey(mod.mainClass)) continue;
            String moved = crossVersion.map(jar.version, mod.mainClass);
            if (moved != null) mod.mainClass = moved;
        }
        // @SidedProxy owners move the same way: the runtime loads them by name, and an unmoved name finds the same-named class of the
        // native or other-version copy (1.7.10 EnderCore's com.enderio.core.EnderCore beside a 1.21.1 EnderCore), which has no such field.
        for (String[] sp : jar.sidedProxies) {
            String owner = sp[0].replace('.', '/');
            if (owner.startsWith(privateRoot) || !classes.containsKey(owner)) continue;
            String moved;
            if (owner.indexOf('/') < 0) moved = privateRoot + "root/" + owner;
            else if (remapper.relocatedRoot(owner)) moved = privateRoot + owner;
            else moved = crossVersion.map(jar.version, owner);
            if (moved != null) sp[0] = moved.replace('/', '.');
        }
        return dropped;
    }

    /**
     * Structural view (relocated names, members) of a jar's classes, for linking the jars that extend or call
     * into it. Cheap: method bodies are skipped.
     */
    public List<ClassInfo> scan(LegacyJar jar) throws IOException {
        return scan(jar, java.util.Set.of());
    }

    /** Original classes in a jar, before remapping; used to resolve peer-owned API types in signatures. */
    public java.util.Set<String> originalClassNames(LegacyJar jar) throws IOException {
        java.util.Set<String> names = classNames(jar);
        names.removeAll(jar.droppedClasses);
        // Translation drops these bundled copies in favor of the host's libraries. They must
        // not convince another jar's signature scan that a legacy provider is actually present.
        for (String root : partialLibraryCopies(names)) names.removeIf(name -> name.startsWith(root));
        names.removeIf(name -> isProvidedLibrary(name) || isPlatformLibrary(name));
        return names;
    }

    /**
     * The class names {@link #read} would find in the jar, from the zip directory: only bundled library jars and class files kept under
     * {@code assets/} or {@code data/} are inflated (the peer pass of a large pack no longer reads every jar in full a second time).
     */
    private static java.util.Set<String> classNames(LegacyJar jar) throws IOException {
        java.util.Set<String> names = new java.util.HashSet<>();
        try (ZipFile zip = new ZipFile(jar.existing().toFile())) {
            MultiReleaseCopies copies = MultiReleaseCopies.of(zip);
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                if (e.isDirectory()) continue;
                String name = e.getName();
                if (name.matches("(?i)(.*/)?(lib|libs|libraries)/[^/]+\\.jar")) {
                    byte[] library;
                    try (InputStream in = zip.getInputStream(e)) {
                        library = in.readAllBytes();
                    }
                    MultiReleaseCopies its = MultiReleaseCopies.of(library);
                    try (java.util.zip.ZipInputStream nested = new java.util.zip.ZipInputStream(new ByteArrayInputStream(library))) {
                        for (ZipEntry n; (n = nested.getNextEntry()) != null; ) {
                            String nn = its.nameOf(n.getName());
                            if (nn != null && !n.isDirectory() && nn.endsWith(".class") && !nn.startsWith("META-INF/")) names.add(nn.substring(0, nn.length() - 6));
                        }
                    }
                    continue;
                }
                name = copies.nameOf(name);
                if (name == null || !name.endsWith(".class") || name.startsWith("java/")) continue;
                if (name.startsWith("assets/") || name.startsWith("data/")) {
                    byte[] data;
                    try (InputStream in = zip.getInputStream(e)) {
                        data = in.readAllBytes();
                    }
                    if (misfiledClass(name, data)) continue;
                }
                names.add(name.substring(0, name.length() - 6));
            }
        }
        if (jar.version == LegacyVersion.VB1_7_3) return new java.util.HashSet<>(read(jar).classes.keySet());
        return names;
    }

    /** Scan with original names owned by the other accepted jars of the same version. */
    /** The names a 1.20.1 jar's classes have in the peer map ({@link #scan}), read from its file list without parsing the classes. */
    public java.util.Set<String> peerNames1201(LegacyJar jar) throws IOException {
        return new Forge1201Transformer(shim).peerNames(jar);
    }

    /** {@link Forge1201Transformer#runtimeProviderFacts}. */
    public List<String> runtimeProviderFacts1201(LegacyJar jar) throws IOException {
        return new Forge1201Transformer(shim).runtimeProviderFacts(jar);
    }

    /** {@link Forge1201Transformer#mixinFacts}. */
    public List<String> mixinFacts1201(LegacyJar jar) throws IOException {
        return new Forge1201Transformer(shim).mixinFacts(jar);
    }

    /** What {@link #readPatched} gave for each jar of the set when it was read for the others: the classes its translation starts from. */
    private final Map<LegacyJar, String> scanned = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    private static String digest(Contents c) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            for (String name : new java.util.TreeSet<>(c.classes.keySet())) {
                byte[] bytes = c.classes.get(name);
                md.update((name + " " + bytes.length + "\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
                md.update(bytes);
            }
            md.update((c.notes + "|" + c.foreignLetters[0]).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(md.digest(), 0, 12);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** What this launch says about the jar and its set beside the set's classes ({@link SetAnswersHosted}); null for a kind that is not asked here. */
    String answer(LegacyJar jar, LegacyVersion version, String kind, String question) {
        return switch (kind) {
            // a jar that could not be read has no answer that a later launch could give again
            case SetAnswersHosted.SELF -> scanned.containsKey(jar) ? scanned.get(jar) + "/" + TranslationDeps.digest(org.kylebeep.legacyconnector.loader.JarFacts.of(jar)) : "unread " + System.nanoTime();
            case SetAnswersHosted.PRESENT -> String.valueOf(presentMods.getOrDefault(version, java.util.Set.of()).contains(question));
            case SetAnswersHosted.MOD -> modSet(version).answer(question);
            case SetAnswersHosted.ELSEWHERE -> String.valueOf(bundledByOtherVersions.getOrDefault(version, java.util.Set.of()).contains(question));
            case SetAnswersHosted.LIBRARIES -> librariesOf(java.util.Set.of(question.split(",")));
            case SetAnswersHosted.COREMOD_ADDED -> CoremodAdditionMixins.interfaceAdditions(question);
            case SetAnswersHosted.MIXINS -> decisionsOf(mixinDecisions == null ? null : mixinDecisions.apply(jar, modSet(version)));
            default -> crossVersionFit.answer(kind, question);
        };
    }

    private String librariesOf(java.util.Set<String> ids) {
        ModernLibraries of = modernLibraries.restrictedTo(ids);
        return of.isEmpty() ? "-" : TranslationDeps.digest(of.fingerprint());
    }

    private static String decisionsOf(MixinQueue.Decisions d) {
        // no answer and an answer that changes nothing are the same to a translation: the first coremod of a set is what brings the queue
        if (d == null || d.off().isEmpty() && d.refused().isEmpty() && d.notes().isEmpty() && d.listed().isEmpty()) return "none";
        java.util.Map<String, java.util.Set<String>> refused = new java.util.TreeMap<>();
        d.refused().forEach((config, mixins) -> refused.put(config, new java.util.TreeSet<>(mixins)));
        java.util.Map<String, java.util.Set<String>> listed = new java.util.TreeMap<>();
        d.listed().forEach((config, mixins) -> listed.put(config, new java.util.TreeSet<>(mixins)));
        return TranslationDeps.digest(new java.util.TreeSet<>(d.off()) + "|" + refused + "|" + d.notes() + (listed.isEmpty() ? "" : "|" + listed));
    }

    private LegacyModSet modSet(LegacyVersion version) {
        return LegacyModSet.of(id -> presentMods.getOrDefault(version, java.util.Set.of()).contains(id.toLowerCase(java.util.Locale.ROOT)), installedMods, version.id());
    }

    public List<ClassInfo> scan(LegacyJar jar, java.util.Set<String> ownedClasses) throws IOException {
        Scan scan = open(jar, ownedClasses);
        scan.patch();
        return scan.finish();
    }

    /**
     * {@link #scan} in three steps: opening and finishing may run on any thread, {@link Scan#patch} runs the legacy coremods and is called for one jar
     * after the other, in the order of {@link CoremodOrder#jars}.
     */
    public Scan open(LegacyJar jar, java.util.Set<String> ownedClasses) throws IOException {
        if (jar.version == LegacyVersion.V1_20_1) return new Scan(jar, ownedClasses, null, List.of());
        Contents c = readBeforeCoremods(jar, ownedClasses);
        return new Scan(jar, ownedClasses, c, patcher == null ? List.of() : CoremodOrder.classes(c.classes));
    }

    public final class Scan {
        private final LegacyJar jar;
        private final java.util.Set<String> ownedClasses;
        private final Contents contents;
        private final List<String> order;

        private Scan(LegacyJar jar, java.util.Set<String> ownedClasses, Contents contents, List<String> order) {
            this.jar = jar;
            this.ownedClasses = ownedClasses;
            this.contents = contents;
            this.order = order;
        }

        public void patch() {
            patch(() -> {});
        }

        /** @param seen run before each class (a sign of life for the loading window) */
        public void patch(Runnable seen) {
            if (contents != null) LegacyJarTransformer.this.patch(jar, contents, order, seen);
        }

        public List<ClassInfo> finish() throws IOException {
            return contents == null ? new Forge1201Transformer(shim).scan(jar) : scanned(jar, ownedClasses, afterCoremods(jar, contents, Map.of()));
        }
    }

    private List<ClassInfo> scanned(LegacyJar jar, java.util.Set<String> ownedClasses, Contents c) {
        // the added fields are asked for apart: only the translation itself follows a class into the other jars to see whether one is meant
        if (SetAnswersHosted.covers(jar.version)) scanned.put(jar, digest(c) + "/" + TranslationDeps.digest(CoremodAddedFields.mentioned(jar.version, c.classes.values()).toString()));
        LegacyRemapper remapper = remapperFor(jar.version, jar.sourceVersion, null);
        if (c.foreignLetters[0]) remapper.foreignLetters();
        notchLocals(c.classes, remapper);
        relocateBundled(jar, c.classes, remapper);
        // A provider's own classes win over optional versioned compatibility shims. Use the same
        // ownership rule during the peer scan as during translation, or callers see a phantom shim.
        remapper.localClasses(c.classes.keySet(), ownedClasses);
        preventCollisions(c.classes, remapper);
        List<ClassInfo> out = new ArrayList<>();
        for (byte[] data : c.classes.values()) {
            try {
                ClassNode node = new ClassNode();
                ClassReader reader = new ClassReader(data);
                reader.accept(classRemapper(node, remapper), ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                ClassInfo info = ClassInfo.of(node);
                String[] ifaces = reader.getInterfaces();
                info.originalName = reader.getClassName();
                info.originalSupers = new String[1 + ifaces.length];
                info.originalSupers[0] = reader.getSuperName();
                System.arraycopy(ifaces, 0, info.originalSupers, 1, ifaces.length);
                out.add(info);
            } catch (RuntimeException ignored) {
                // reported when the jar itself is translated
            }
        }
        return out;
    }

    /** The class visitor that relocates and renames a legacy class (1.5.2 jars keep the real EntityLiving where they mean the class itself). */
    private static ClassRemapper classRemapper(org.objectweb.asm.ClassVisitor next, LegacyRemapper remapper) {
        return (remapper.version() == LegacyVersion.V1_5_2 || remapper.version() == LegacyVersion.V1_4_7) ? new Living152ClassRemapper(next, remapper) : new ClassRemapper(next, remapper);
    }

    /** 1.6.4 jars that name Minecraft by its obfuscated names need the jar's own class hierarchy to find inherited members (see NotchNames). */
    private static void notchLocals(Map<String, byte[]> classes, LegacyRemapper remapper) {
        notchLocals(classes, remapper, Map.of());
    }

    /**
     * The report line of the bridge methods. A 1.11.2 jar is translated as 1.12.2, whose {@link LegacyVersion#forward()} is null, and bridges its 1.11.2
     * signatures (the tables of its source version) to the 1.12.2 shape: naming the version through {@code forward()} alone threw, and the whole translation
     * of the mod set stopped (every 1.11.2 jar with an old-signature override).
     */
    /**
     * Whether a sounds.json entry without a namespace names a vanilla sound file (1.9 and later) or one of the file's own domain (1.8.9 and before).
     * A 1.8.9 jar is hosted as 1.12.2, so its source version decides.
     */
    static boolean bareSoundsAreVanilla(LegacyVersion version, LegacyVersion source) {
        return source != LegacyVersion.V1_8_9 && (version == LegacyVersion.V1_12_2 || version == LegacyVersion.V1_20_1);
    }

    static String bridgeNote(int count, LegacyVersion version, LegacyVersion source) {
        LegacyVersion from = source != null && source.isSourceOn1122() && version == LegacyVersion.V1_12_2 ? source : version;
        return count + " bridge method(s)/call(s) from " + from.id() + " method signatures to their " + forwardId(from) + " shape";
    }

    private static String forwardId(LegacyVersion version) {
        return version.forward() != null ? version.forward().id() : version.id();
    }

    /**
     * Copies of obfuscated vanilla classes a mod jar carries in its default package (Crafting Dead ships the reobfuscated ModelBiped,
     * RenderPlayer and ThreadDownloadImageData$1 of its build). Its coremod put them in the place of the game's; here the game's renderer draws, so
     * the copies are left out and the mod's references resolve to the vanilla class they name. What the copies did besides runs from
     * {@code v1_6_4.compat.craftingdead.CraftingDeadPlayers}. Recognised by a notch name of the version whose SourceFile is the vanilla class's simple name.
     */
    static int dropBundledVanilla(Map<String, byte[]> classes, LegacyVersion version) {
        if (!version.numericIds()) return 0; // 1.7.10 has a notch table too (CoremodHookScan), but its mods are in SRG names
        org.kylebeep.legacyconnector.loader.mapping.NotchNames notch = org.kylebeep.legacyconnector.loader.mapping.NotchNames.get(version.id());
        if (notch == null || notch.isEmpty()) return 0;
        int dropped = 0;
        for (String name : List.copyOf(classes.keySet())) {
            if (name.indexOf('/') >= 0) continue;
            String mcp = notch.mcpClass(name);
            if (mcp == null) continue;
            // an unreadable class is kept and reported later
            if (vanillaCopy(classes.get(name), mcp)) {
                classes.remove(name);
                dropped++;
            }
        }
        return dropped;
    }

    /** The report line of the game classes a jar carries (base class edits), which are left out: {@code letters} are their names in the jar. */
    static String leftOutNote(java.util.Collection<String> letters, java.util.function.UnaryOperator<String> mcp) {
        return "Left out " + letters.size() + " modified Minecraft class(es), so what the mod changed in them does not happen: "
                + letters.stream().map(n -> String.valueOf(mcp.apply(n)).replace('/', '.')).limit(8).collect(java.util.stream.Collectors.joining(", "))
                + (letters.size() > 8 ? ", ..." : "");
    }

    /** {@code [super, interfaces...]} of the classes of the jar, so a renamed member is found through a mod's own superclass. */
    private static Map<String, String[]> supers(Map<String, byte[]> classes) {
        Map<String, String[]> supers = new java.util.HashMap<>();
        for (byte[] data : classes.values()) {
            try {
                ClassReader r = new ClassReader(data);
                String[] ifaces = r.getInterfaces();
                String[] all = new String[1 + ifaces.length];
                all[0] = r.getSuperName();
                System.arraycopy(ifaces, 0, all, 1, ifaces.length);
                supers.put(r.getClassName(), all);
            } catch (RuntimeException ignored) {
                // reported when the class is translated
            }
        }
        return supers;
    }

    private static void notchLocals(Map<String, byte[]> classes, LegacyRemapper remapper, Map<String, ClassInfo> peers) {
        if (remapper.version() == LegacyVersion.V1_12_2) {
            java.util.Set<String> bare = new java.util.HashSet<>();
            for (String name : classes.keySet()) if (name.indexOf('/') < 0) bare.add(name);
            bare.addAll(SetView.of(peers).bare());
            remapper.bareLocals(bare);
        }
        if (remapper.hasSourceMembers()) remapper.notchLocals(SetView.of(peers).supers(supers(classes)));
        if (!remapper.version().numericIds()) return;
        dropBundledVanilla(classes, remapper.version());
        Map<String, String[]> locals = new java.util.HashMap<>();
        Map<String, java.util.Set<String>> methods = new java.util.HashMap<>();
        // a peer jar that carries vanilla classes under their notch names (a jar mod) must not hide them from this jar; its other default-package classes are
        // named by this jar as its own are (Tropicraft's creatures extend CoroAI's c_EnhAI) and lead on to the game classes they extend
        for (ClassInfo peer : peers.values()) {
            if (peer.originalSupers == null) continue;
            if (peer.name.indexOf('/') > 0) locals.put(peer.name, peer.originalSupers);
            if (peer.originalName != null && peer.originalName.indexOf('/') < 0 && !remapper.gameClass(peer.originalName)) locals.put(peer.originalName, peer.originalSupers);
        }
        for (byte[] data : classes.values()) {
            try {
                ClassReader r = new ClassReader(data);
                String[] ifaces = r.getInterfaces();
                String[] all = new String[1 + ifaces.length];
                all[0] = r.getSuperName();
                System.arraycopy(ifaces, 0, all, 1, ifaces.length);
                locals.put(r.getClassName(), all);
                java.util.Set<String> declared = new java.util.HashSet<>();
                r.accept(new org.objectweb.asm.ClassVisitor(org.objectweb.asm.Opcodes.ASM9) {
                    @Override
                    public org.objectweb.asm.MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] exc) {
                        if ((access & (org.objectweb.asm.Opcodes.ACC_PRIVATE | org.objectweb.asm.Opcodes.ACC_STATIC)) == 0 && !name.startsWith("<")) declared.add(name + desc);
                        return null;
                    }
                }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                if (!declared.isEmpty()) methods.put(r.getClassName(), declared);
            } catch (RuntimeException ignored) {
                // reported when the class is translated
            }
        }
        remapper.notchLocals(locals);
        remapper.localMethods(methods);
    }

    private static byte[] bytes(ClassNode node) {
        ClassWriter writer = MethodMaximums.writer(node);
        node.accept(writer);
        return writer.toByteArray();
    }

    public Result transform(LegacyJar jar, Path output) throws IOException {
        return transform(jar, output, Map.of());
    }

    /** The classes a jar links against, its own not yet among them. */
    private Hierarchy hierarchyFor(LegacyJar jar, Map<String, ClassInfo> peers) {
        Hierarchy hierarchy = new Hierarchy(shim, libraries, peers, jar.version);
        java.util.Set<String> required = new java.util.TreeSet<>(requiredIds(jar));
        if (!required.isEmpty()) TranslationDeps.record(SetAnswersHosted.LIBRARIES, String.join(",", required), () -> librariesOf(required));
        if (!modernLibraries.isEmpty()) hierarchy.requiredLibraries(modernLibraries.restrictedTo(required));
        hierarchy.bundledElsewhere(bundledByOtherVersions.getOrDefault(jar.version, java.util.Set.of()));
        return hierarchy;
    }

    /**
     * Which methods of {@code jars} {@link OptionalStripper#stripAbsentSignatures} will remove, before any of them is translated. Asked once the shared
     * packages, the other versions' classes and the modern libraries are set.
     */
    public StrippedAhead strippedAhead(List<LegacyJar> jars) {
        return new StrippedAhead(this, jars);
    }

    /**
     * Whether a class no jar of the set holds is absent for {@code jar}: the answer its translation gets, asked by the name in the jar. Null when the
     * translation removes no methods for it (1.20.1) or gives the jar's own classes other names first (Beta, 1.2.5).
     */
    java.util.function.Predicate<String> absentIn(LegacyJar jar, CrossFillTable fills) {
        if (jar.version == null || jar.version == LegacyVersion.V1_20_1 || jar.version == LegacyVersion.VB1_7_3
                || jar.sourceVersion != null && jar.sourceVersion.isNotchSource()) return null;
        LegacyRemapper remapper = remapperFor(jar.version, jar.sourceVersion, null);
        remapper.crossFills(fills); // the translation has them from the result that is being computed
        Hierarchy hierarchy = hierarchyFor(jar, Map.of());
        return name -> hierarchy.isAbsent(remapper.map(name));
    }

    /** What the code of {@code jar} calls ({@link OptionalStripper#called}), its bundled library jars included. */
    static java.util.Set<String> calledIn(LegacyJar jar) throws IOException {
        java.util.Set<String> called = new java.util.HashSet<>();
        for (byte[] bytes : read(jar).classes.values()) {
            ClassNode node = new ClassNode();
            try {
                new ClassReader(bytes).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            } catch (RuntimeException e) {
                continue; // the translation leaves the class out
            }
            OptionalStripper.called(node, called);
        }
        return called;
    }

    /** The class names a jar brings, by the names in it ({@link #classNames}). */
    static java.util.Set<String> namesIn(LegacyJar jar) throws IOException {
        return classNames(jar);
    }

    /** @param peers classes of the other legacy jars of the same version (see {@link #scan}), by name */
    public Result transform(LegacyJar jar, Path output, Map<String, ClassInfo> peers) throws IOException {
        if (jar.version == LegacyVersion.V1_20_1) return new Forge1201Transformer(shim).overlayOriginal(overlayOriginal(jar, output)).transform(jar, output, peers);
        // the jar's large assets stay in it until the translated jar is written (DeferredAssets)
        try (var deferred = new org.kylebeep.legacyconnector.loader.DeferredAssets(jar.existing(), org.kylebeep.legacyconnector.loader.DeferredAssets.SHIM)) {
            return transform(jar, output, peers, deferred);
        }
    }

    private Result transform(LegacyJar jar, Path output, Map<String, ClassInfo> peers, org.kylebeep.legacyconnector.loader.DeferredAssets deferred)
            throws IOException {
        Result result = new Result();
        LegacyVersion version = jar.version;
        LegacyRemapper remapper = remapperFor(version, jar.sourceVersion, result.demand);

        SetView set = SetView.of(peers);
        Contents contents = readPatched(jar, set.names(), peers, deferred);
        TranslationDeps.record(SetAnswersHosted.SELF, "");
        if (contents.foreignLetters[0]) remapper.foreignLetters();
        Map<String, byte[]> classes = contents.classes;
        Map<String, byte[]> other = contents.other;
        Manifest manifest = contents.manifest;

        // PeerClasses is indexed by the translated name; the remapper receives original jar names.
        // Both forms count, including when a peer was relocated for a package collision.
        remapper.localClasses(classes.keySet(), set.known());

        result.notes.addAll(contents.notes);
        int platformCopies = dropPlatformLibraries(classes, other);
        if (platformCopies > 0) result.notes.add("Dropped " + platformCopies + " bundled Mixin class(es) and launcher service file(s) (NeoForge provides Mixin)");
        int movedServices = relocateInvalidServices(other, remapper::redirectResource);
        if (movedServices > 0) result.notes.add("Moved " + movedServices + " service file(s) with comma-separated entries (XmlPull style) out of META-INF/services; the JDK's module scanner rejects them");
        java.util.Set<String> beforeLocals = new java.util.TreeSet<>(classes.keySet());
        notchLocals(classes, remapper, peers);
        beforeLocals.removeAll(classes.keySet());
        if (!beforeLocals.isEmpty()) result.notes.add(leftOutNote(beforeLocals, org.kylebeep.legacyconnector.loader.mapping.NotchNames.get(version.id())::mcpClass));
        result.droppedShimDuplicates = relocateBundled(jar, classes, remapper);
        // another jar's default-package classes (ModLoader mods share a base mod: mod_bspkrsCore) moved into a package of theirs, as did those it has in the
        // game's or a library's packages: this jar names them by the old name
        for (String[] peer : set.moved()) if (!classes.containsKey(peer[0])) remapper.peerMoved(peer[0], peer[1]);
        preventCollisions(classes, remapper);
        if (result.droppedShimDuplicates > 0) {
            result.notes.add("Dropped " + result.droppedShimDuplicates + " bundled copies of Minecraft/Forge classes (the shim provides them)");
        }

        // Pass 1: relocate + rename, build the jar-local half of the class hierarchy.
        Hierarchy hierarchy = hierarchyFor(jar, peers);
        CrossVersionFit.Result crossFit = crossVersionFit.recorded();
        Map<String, ClassNode> nodes = new LinkedHashMap<>();
        Map<String, String> originalNames = new java.util.HashMap<>(); // translated -> name in the jar, for classes the renaming moved
        java.util.Set<String> serializable = SerialUids.serializable(classes);
        int optionalCaptures = 0;
        for (var e : classes.entrySet()) {
            ClassNode node = new ClassNode();
            try {
                new ClassReader(e.getValue()).accept(SerialUids.head(serializable, e.getValue(), classRemapper(node, remapper)), 0);
            } catch (RuntimeException ex) {
                result.notes.add("Skipped unreadable class " + e.getKey() + ": " + ex);
                continue;
            }
            if (LegacyMixinConfigs.handles(version)) {
                LegacyMixinConfigs.relocateSelectors(node, remapper);
                LegacyMixinConfigs.redirectRegistration(node);
                optionalCaptures += LegacyMixinConfigs.softenShimLocalCapture(node, hierarchy);
            }
            ScalaSigRelocator.apply(node, remapper::map, remapper::mapScalaPackage);
            KotlinMetadataRelocator.apply(node, remapper::map);
            nodes.put(node.name, node);
            if (!node.name.equals(e.getKey())) originalNames.put(node.name, e.getKey());
            hierarchy.addLocal(ClassInfo.of(node));
        }
        // addons' class patches (loader API LegacyClassPatcher) right after the renaming, before any of the layer's own rewrites: they match
        // the mod's own instructions, the rewrites below apply to what they insert as to the rest, and what they add is in the hierarchy
        if (AddonClassPatchers.any()) {
            String patchVersion = (jar.sourceVersion != null ? jar.sourceVersion : version).id();
            for (ClassNode node : nodes.values()) {
                List<String> patched = AddonClassPatchers.apply(node, originalNames.get(node.name), patchVersion);
                if (patched.isEmpty()) continue;
                result.notes.addAll(patched);
                hierarchy.addLocal(ClassInfo.of(node));
            }
        }

        if (optionalCaptures > 0) result.notes.add(optionalCaptures + " local-capturing mixin callback(s) on shim classes skip the injection if the target locals differ");
        // methods this jar's generated coremod mixins add to Minecraft classes link as present (CoremodAdditionMixins.addTo put the mixins in the jar)
        CoremodAdditionMixins.registerAdded(nodes.values(), hierarchy);

        if (version == LegacyVersion.V1_12_2) {
            int bridgedAccessors = 0;
            for (ClassNode node : nodes.values()) bridgedAccessors += LegacyMixinConfigs.bridgeVirtualAccessors(node, hierarchy);
            if (bridgedAccessors > 0) result.notes.add(bridgedAccessors + " mixin accessor(s) use live shim field bridges");
            int fieldPoints = 0;
            for (ClassNode node : nodes.values()) fieldPoints += LegacyMixinConfigs.bridgeVirtualFieldPoints(node, hierarchy);
            if (fieldPoints > 0) result.notes.add(fieldPoints + " mixin injection point(s) on virtual fields use their accessors");
        }

        if (version == LegacyVersion.V1_12_2) {
            String event = version.linkPrefix() + "net/minecraftforge/fml/common/eventhandler/Event";
            for (ClassNode node : nodes.values()) ForgeEventConstructors.apply(node, hierarchy, event);
        } else if (version == LegacyVersion.V1_7_10) {
            eventClasses1710(nodes.values(), hierarchy);
        }

        // Old pictures of screens the game has laid out anew are the jar's own, not the game's (#934).
        Map<String, String> oldScreens = org.kylebeep.legacyconnector.loader.resource.OldGuiLayouts.plan(other,
                (jar.sourceVersion != null ? jar.sourceVersion : version).id(),
                jar.hasMods() ? jar.mods.get(0).modernId() : LegacyModDecl.toModernId(stripJar(jar.fileName())));
        if (!oldScreens.isEmpty()) {
            for (ClassNode node : nodes.values()) org.kylebeep.legacyconnector.loader.resource.OldGuiLayouts.rewrite(node, oldScreens);
            result.notes.add("Has pictures of screens the game has since laid out differently; they are used by its own screens only: "
                    + oldScreens.keySet().stream().map(n -> n.substring(n.lastIndexOf('/') + 1)).collect(java.util.stream.Collectors.joining(", ")));
        }

        // Pass 2: call-site fixes and link checking, then serialize.
        Map<String, byte[]> outClasses = new LinkedHashMap<>();
        if (side != null) {
            int sided = 0;
            for (ClassNode node : nodes.values()) {
                int n = SideOnlyStripper.apply(node, version.linkPrefix(), side);
                if (n > 0) hierarchy.addLocal(ClassInfo.of(node));
                sided += n;
            }
            if (sided > 0) result.notes.add("Removed " + sided + " @SideOnly member(s) for the other side");
            int guards = 0;
            for (ClassNode node : nodes.values()) guards += ClientClassGuard.apply(node, version.linkPrefix(), side);
            if (guards > 0) result.notes.add(guards + " client class probe(s) (catch NoClassDefFoundError) now see the class as absent on this dedicated server");
        }
        if (version.linkPrefix().contains("v1_7_10")) {
            int potionGuards = 0;
            for (ClassNode node : nodes.values()) potionGuards += PotionIdCeiling.apply(node, version.linkPrefix());
            if (potionGuards > 0) result.notes.add(potionGuards + " potion id guard(s) at 128 raised to the layer's 256");
        }
        if (version == LegacyVersion.VB1_7_3) {
            int counters = 0;
            for (ClassNode node : nodes.values()) counters += ByteLoopCounter.apply(node);
            if (counters > 0) result.notes.add(counters + " byte loop counter(s) kept as int (a Beta height loop bounded by 127 would wrap forever in the taller world)");
        }
        int clientGuards = 0;
        java.util.function.UnaryOperator<String> superOf = name -> {
            ClassNode local = nodes.get(name);
            if (local != null) return local.superName;
            ClassInfo info = hierarchy.find(name);
            return info == null ? null : info.superName;
        };
        for (ClassNode node : nodes.values()) clientGuards += ClientOnlyMethodGuard.apply(node, version.linkPrefix(), superOf);
        if (clientGuards > 0) result.notes.add(clientGuards + " method(s) that always reach client classes return at once on a dedicated server (single player runs them)");
        int downloaders = 0;
        for (ClassNode node : nodes.values()) downloaders += DependencyLoaderStubs.apply(node);
        if (downloaders > 0) result.notes.add(downloaders + " runtime dependency downloader entry point(s) turned off (Minecraft 1.21.1 ships the libraries)");
        int optionalStripped = 0;
        for (ClassNode node : nodes.values()) {
            int n = OptionalStripper.apply(node, version.linkPrefix(), TranslationDeps.asked(SetAnswersHosted.PRESENT, presentMods.getOrDefault(version, java.util.Set.of())), hierarchy, result.links.optionalRemoved, crossFit.owners()::containsKey);
            if (n > 0) hierarchy.addLocal(ClassInfo.of(node));
            optionalStripped += n;
        }
        if (optionalStripped > 0) result.notes.add("Stripped " + optionalStripped + " @Optional interface(s)/method(s) for absent mods");
        int absentSignatures = OptionalStripper.stripAbsentSignatures(nodes.values(), hierarchy);
        if (absentSignatures > 0) {
            for (ClassNode node : nodes.values()) hierarchy.addLocal(ClassInfo.of(node));
            result.notes.add("Stripped " + absentSignatures + " uncalled method(s) whose signature names an absent mod's class");
        }
        for (ClassNode node : nodes.values()) {
            if (ForwardRedirects.minecartIsInventory(node, version) | ChunkProviders189.apply(node, jar.sourceVersion)) hierarchy.addLocal(ClassInfo.of(node));
        }
        if (org.kylebeep.legacyconnector.loader.transform.compat.ArchitectureChunkUpdate1122.eligible(jar)) {
            for (ClassNode node : nodes.values()) if (org.kylebeep.legacyconnector.loader.transform.compat.ArchitectureChunkUpdate1122.apply(node))
                result.notes.add("ArchitectureCraft updates use native chunk packets without the unavailable legacy section filter");
        }
        if (org.kylebeep.legacyconnector.loader.transform.compat.DimDoorsSchematicSections1122.eligible(jar)) {
            for (ClassNode node : nodes.values()) {
                if (org.kylebeep.legacyconnector.loader.transform.compat.DimDoorsSchematicSections1122.apply(node))
                    result.notes.add("Dimensional Doors schematic uses live section views");
            }
        }
        if (version == LegacyVersion.V1_12_2) {
            if (org.kylebeep.legacyconnector.loader.transform.compat.SledgehammerBootstrap1122.eligible(jar))
                for (ClassNode node : nodes.values()) org.kylebeep.legacyconnector.loader.transform.compat.SledgehammerBootstrap1122.apply(node);
            if (org.kylebeep.legacyconnector.loader.transform.compat.Nae2Bootstrap1122.eligible(jar))
                for (ClassNode node : nodes.values()) if (org.kylebeep.legacyconnector.loader.transform.compat.Nae2Bootstrap1122.apply(node))
                    result.notes.add("Original feature configuration initializes before constructing definitions");
            for (ClassNode node : nodes.values()) if (org.kylebeep.legacyconnector.loader.transform.compat.StellarCoreStringPoolFallback.apply(node))
                result.notes.add("Optional string pool unavailable: string canonicalization keeps values unchanged instead of failing");
            for (ClassNode node : nodes.values()) if (org.kylebeep.legacyconnector.loader.transform.compat.KeyBindingPatch1122.apply(node))
                result.notes.add("Key-binding overwrite falls back to native polling for unpatched bindings");
            for (ClassNode node : nodes.values()) if (org.kylebeep.legacyconnector.loader.transform.compat.ThaumicAdditionsJei1122.apply(node))
                result.notes.add("Thaumic Additions JEI subtype treats an empty essentia container as having no aspects");
        }
        if (org.kylebeep.legacyconnector.loader.transform.compat.ThaumcraftFixProviderGate1122.eligible(jar)) {
            for (ClassNode node : nodes.values()) {
                if (org.kylebeep.legacyconnector.loader.transform.compat.ThaumcraftFixProviderGate1122.apply(node)) {
                    hierarchy.addLocal(ClassInfo.of(node));
                    result.notes.add("ThaumcraftFix checks native mixin preparation and original core transformer evidence");
                }
            }
        }
        if (version == LegacyVersion.V1_12_2) {
            for (ClassNode node : nodes.values()) org.kylebeep.legacyconnector.loader.transform.compat.CraftTweakerSidecar1122.apply(node);
        }
        for (ClassNode node : nodes.values()) CustomMainMenuVersionFix.apply(node);
        if (LegacyMixinConfigs.handles(version)) for (ClassNode node : nodes.values()) LegacyMixinConfigs.relaxInjectors(node);
        for (ClassNode node : nodes.values()) {
            // the fix renames a method: refresh the member index the link check reads
            if (org.kylebeep.legacyconnector.loader.transform.compat.UpdateCheckFix.apply(node) > 0) hierarchy.addLocal(ClassInfo.of(node));
        }
        for (ClassNode node : nodes.values()) org.kylebeep.legacyconnector.loader.transform.compat.RedPowerIds.apply(node);
        for (ClassNode node : nodes.values()) org.kylebeep.legacyconnector.loader.transform.compat.RedPowerAlloys.apply(node);
        for (ClassNode node : nodes.values()) CofhWorldProxyFix.apply(node);
        for (ClassNode node : nodes.values()) org.kylebeep.legacyconnector.loader.transform.compat.FatalErrorScreenFix.apply(node);
        for (ClassNode node : nodes.values()) Am2SpellIconFix.apply(node);
        for (ClassNode node : nodes.values()) Am2SpellEffectsFix.apply(node);
        for (ClassNode node : nodes.values()) Am2CompendiumFix.apply(node);
        for (ClassNode node : nodes.values()) Am2BuffCleanupFix.apply(node);
        for (ClassNode node : nodes.values()) Am2GravityFix.apply(node);
        for (ClassNode node : nodes.values()) Am2SpellBookFix.apply(node);
        for (ClassNode node : nodes.values()) Am2LecternFix.apply(node);
        if (version == LegacyVersion.V1_7_10) for (ClassNode node : nodes.values()) org.kylebeep.legacyconnector.loader.transform.compat.PoolCatalystFix.apply(node);
        int downgraded = 0;
        for (ClassNode node : nodes.values()) downgraded += JvmDowngraderStubs.apply(node);
        if (downgraded > 0) result.notes.add(downgraded + " JVM Downgrader stub call(s) turned back into the Java 21 methods they replace");
        if (version == LegacyVersion.V1_7_10 || version == LegacyVersion.V1_12_2) {
            var drawn = FrameCounters.drawn(nodes, hierarchy);
            java.util.Set<String> counters = FrameCounters.apply(nodes, drawn), fractions = FrameFractions.apply(nodes, drawn);
            if (!counters.isEmpty()) result.notes.add(counters.size() + " time(s) counted in drawn frames get at most 60 steps a second: " + String.join(", ", counters));
            if (!fractions.isEmpty()) result.notes.add(fractions.size() + " value(s) moved in drawn frames move by the time that passed: " + String.join(", ", fractions));
        }
        // calls into classes only another legacy version's mods hold link through the cross-version bridge (game objects converted)
        int crossCalls = 0, crossBridges = 0, crossSupers = 0, crossSkipped = 0, crossChecks = 0;
        for (ClassNode node : nodes.values()) {
            CrossVersionCalls.Result r = CrossVersionCalls.apply(node, version, crossFit, hierarchy, shim, this::foreignDesc);
            // bridges, and the static helpers that stand for cross calls in class files older than Java 7, are members of the class from here on
            if (r.bridges() > 0 || r.calls() > 0) hierarchy.addLocal(ClassInfo.of(node));
            crossCalls += r.calls();
            crossBridges += r.bridges();
            crossSupers += r.superConstructors();
            crossSkipped += r.skipped();
            crossChecks += r.checks();
        }
        if (crossCalls + crossBridges + crossSupers > 0) result.notes.add(crossCalls + " call(s) into other legacy versions' classes linked through the cross-version bridge, "
                + crossBridges + " bridge method(s) for overrides of their classes, " + crossSupers + " super constructor call(s) converted");
        if (crossChecks > 0) result.notes.add(crossChecks + " type check(s) and cast(s) see through other legacy versions' views of items, blocks and entities");
        if (crossSkipped > 0) result.notes.add(crossSkipped + " call(s) into other legacy versions' classes could not be bridged (class file too old or unusual shape)");
        if (org.kylebeep.legacyconnector.loader.tools.BytecodeCheck.probeMissingAssign) {
            try {
                result.links.missingClassAssign.addAll(org.kylebeep.legacyconnector.loader.tools.BytecodeCheck.probeMissingAssign(nodes.values(), hierarchy));
            } catch (RuntimeException | LinkageError ignored) {
                // a warning only
            }
        }
        int absent = 0;
        for (ClassNode node : nodes.values()) absent += AbsentDependencyStubber.apply(node, hierarchy, result.links);
        if (absent > 0) result.notes.add(absent + " method(s) use mods that are not installed; they throw NoClassDefFoundError if called");
        BetaCombatProvenance.apply(nodes,hierarchy,version,result.notes);
        // enum lookups by name that must also reach the shim's class-backed enums (EnumLookups)
        result.compatRedirects += EnumLookups.apply(nodes);
        int buildHeightChecks = 0;
        int dropsMeta = 0;
        int slotless = 0;
        int intPools = 0;
        int floorClamps = 0;
        int floorReads = 0;
        int forwardCalls = 0;
        int bridgeMethods = 0;
        int emptyStackConversions = 0;
        int slotWrites = 0, versionQuestions = 0, numberTables = 0;
        int livingCasts = 0;
        GapMarksShim gapMarks = new GapMarksShim(hierarchy,
                jar.hasMods() ? jar.mods.get(0).modernId() : LegacyModDecl.toModernId(stripJar(jar.fileName())),
                BridgeMethods.formsOfOtherVersions(jar.sourceVersion != null && jar.sourceVersion.isSourceOn1122() && version == LegacyVersion.V1_12_2
                        ? jar.sourceVersion : version, hierarchy));
        for (ClassNode node : nodes.values()) {
            if (LegacyAsmVisitorApi.upgrade(node)) {
                result.compatRedirects++;
                // an ASM4 method visitor may have gained methods (its super helper and the 5-argument override): the link check must see them
                hierarchy.addLocal(ClassInfo.of(node));
            }
            result.compatRedirects += JavaCompatRedirects.apply(node);
            result.compatRedirects += FastutilConsumers.apply(node);
            if (ModsFolderListing.handles(version)) result.compatRedirects += ModsFolderListing.apply(node, (jar.sourceVersion != null ? jar.sourceVersion : version).id());
            int superWrappers = SuperWrappers.apply(node);
            if (superWrappers > 0) result.notes.add(superWrappers + " SuperWrapper placeholder(s) in " + node.name.replace('/', '.') + " call the target class's own method");
            if (jar.sourceVersion != null && jar.sourceVersion.isPre13()) result.compatRedirects += SingleWorldRemote.apply(node) + Pre13Drops.apply(node, hierarchy);
            // a 1.11.2 jar reads the tables of its own source version on top of the 1.12.2 pipeline
            LegacyVersion tables = jar.sourceVersion != null && jar.sourceVersion.isSourceOn1122() && version == LegacyVersion.V1_12_2 ? jar.sourceVersion : version;
            if (jar.sourceVersion == LegacyVersion.V1_7_2) result.compatRedirects += Mc172Calls.apply(node);
            result.compatRedirects += ForwardRedirects.apply(node, tables, hierarchy);
            result.compatRedirects += Horses1102.apply(node, hierarchy, tables);
            if (MergedTypes.apply(node) > 0) hierarchy.addLocal(ClassInfo.of(node));
            InterfaceFlags.apply(node, hierarchy);
            int bridged = BridgeMethods.apply(node, hierarchy, tables) + Forward1112.apply(node, hierarchy, tables);
            if (bridged > 0) {
                hierarchy.addLocal(ClassInfo.of(node));
                bridgeMethods += bridged;
            }
            forwardCalls += ForwardCalls.apply(node, hierarchy, tables);
            emptyStackConversions += Forward1102.apply(node, hierarchy, tables);
            livingCasts += LivingCasts152.apply(node, hierarchy, version);
            ClassLoaderCasts.apply(node, hierarchy, version);
            intPools += IntArrayPools.apply(node);
            int entityLookups = EntityInstanceRegistry1122.apply(node, version);
            if (entityLookups > 0) result.notes.add(entityLookups + " instance-aware entity registry lookup(s)");
            result.compatRedirects += StackCopies.apply(node) + StackCopies.drops(node, owner -> hierarchy.isSubclassOf(owner, StackCopies.BLOCK));
            result.compatRedirects += AskedDrops.apply(node, hierarchy);
            result.virtualFieldRedirects += ShimLinker.apply(node, hierarchy, result.links, shim.size() == 0 ? null : result.demand);
            result.compatRedirects += Wildcard147.apply(node, version);
            result.compatRedirects += SheetIndices147.apply(node, version);
            if (jar.sourceVersion == LegacyVersion.V1_2_5 || jar.sourceVersion == LegacyVersion.V1_3_2) result.compatRedirects += Torches125Pass.apply(node);
            // after ForwardCalls: the tick handlers' registration is one of its calls
            if (jar.sourceVersion != null && jar.sourceVersion.isPre13()) result.compatRedirects += Client125.apply(node, jar.notchSide != 's');
            if (jar.sourceVersion != null && jar.sourceVersion.isNotchSource()) result.compatRedirects += DrawnBounds132.apply(node, hierarchy, version);
            buildHeightChecks += BuildHeightRewriter.apply(node, hierarchy, version);
            buildHeightChecks += PosHeightChecks.apply1122(node, version);
            floorReads += WorldFloorReadRewriter.apply(node, hierarchy, version);
            dropsMeta += DropsMetaParameter.apply(node, version);
            slotless += SlotlessInventories.apply(node, hierarchy, version);
            org.kylebeep.legacyconnector.loader.transform.compat.BuildCraftChestPairing.apply(node, version);
            if (jar.sourceVersion == LegacyVersion.V1_2_5) org.kylebeep.legacyconnector.loader.transform.compat.BuildCraftWorlds125.apply(node, version);
            if (org.kylebeep.legacyconnector.loader.transform.compat.InventoryPetsFoodList1710.apply(node, version) > 0) result.notes.add("The custom pet's food list has room for every item");
            if (org.kylebeep.legacyconnector.loader.transform.compat.Ic2MinerDepth.apply(node, version) > 0) result.notes.add("The mining machine digs down to the bottom of the world, not only to y=0");
            if (org.kylebeep.legacyconnector.loader.transform.compat.Ic2UuNullRecipes.apply(node, version) > 0) result.notes.add("Unknown recipe outputs are left out of the UU values");
            org.kylebeep.legacyconnector.loader.transform.compat.AtumKilnRecipeIds.apply(node, version);
            org.kylebeep.legacyconnector.loader.transform.compat.HeeEndReset1710.apply(node, version);
            org.kylebeep.legacyconnector.loader.transform.compat.GtnhlibMainThread1710.apply(node, version);
            org.kylebeep.legacyconnector.loader.transform.compat.ArtificeClusterQueue1710.apply(node, version);
            org.kylebeep.legacyconnector.loader.transform.compat.MultipartUnknownMaterials.apply(node, version);
            org.kylebeep.legacyconnector.loader.transform.compat.TinkersTraitHooks1710.apply(node, version);
            org.kylebeep.legacyconnector.loader.transform.compat.TinkersStationHooks1710.apply(node, version);
            org.kylebeep.legacyconnector.loader.transform.compat.TinkersProjectileHooks1710.apply(node, version);
            org.kylebeep.legacyconnector.loader.transform.compat.TinkersOverlayHooks1710.apply(node, version);
            org.kylebeep.legacyconnector.loader.transform.compat.MagicBeesRailcraftRemaps1122.apply(node);
            org.kylebeep.legacyconnector.loader.transform.compat.RailcraftOriginalCertificate.apply(node, version);
            org.kylebeep.legacyconnector.loader.transform.compat.AoaParticleAtlas1122.apply(node, version);
            floorClamps += WorldFloorClampRewriter.apply(node, hierarchy, version);
            EntityHeightAbsRewriter.apply(node, version);
            int placeSearches = PlaceSearchFloor.apply(node, hierarchy, version);
            if (placeSearches > 0) result.notes.add(placeSearches + " search(es) for a place above 1.7.10's ground now count from the world's bottom");
            // 1.7.10 first: it reaches the sections below 0 and above 255 too; the bounds-safe read then covers what is left (1.12.2)
            SectionArrayRewriter.apply(node, version);
            ChunkSectionIndexRewriter.apply(node, version);
            slotWrites += SlotArrayWrites.apply(node);
            LegacyVersion builtFor = jar.sourceVersion != null ? jar.sourceVersion : version;
            if (builtFor.forward() == LegacyVersion.V1_7_10 || builtFor.forward() == LegacyVersion.V1_12_2) versionQuestions += AskedGameVersion.apply(node, builtFor.id());
            if (version == LegacyVersion.V1_7_10 || version == LegacyVersion.V1_12_2) numberTables += NumberTableReads.apply(node, version.linkPrefix());
            // a baked model's own quad caches: chunk meshing threads fill them at once
            if (version == LegacyVersion.V1_12_2) ModelCaches.apply(node, name -> hierarchy.isSubclassOf(name, version.linkPrefix() + ModelCaches.BAKED_MODEL_1122));
            int boundedScans = WorldGenHeightScan1122.apply(node, hierarchy, version);
            if (boundedScans > 0) result.notes.add(boundedScans + " legacy feature air scan(s) bounded to the live world height");
            BetaActorTargets.apply(node,hierarchy,version);
            BetaMenuConstructors.apply(node,hierarchy,version);
            BetaClassForName.apply(node,version);
            BetaMLPropEarly.apply(node,version);
            // after every pass that reads a method's code: where one structure's building begins and ends
            BuildingMarks.apply(node, hierarchy, version);
            // last: every pass before this one knows the game's classes by their relocated names
            result.compatRedirects += GameClassNames.apply(node, version, shim);
            gapMarks.apply(node);
            dropFramesOfOldClasses(node);
            outClasses.put(node.name + ".class", bytes(node));
            result.classes++;
        }

        if (bridgeMethods > 0) result.notes.add(bridgeNote(bridgeMethods, version, jar.sourceVersion));
        if (emptyStackConversions > 0) result.notes.add(emptyStackConversions + " null/EMPTY conversion(s) of item stacks at the boundary to the 1.12.2 API (1.10.2: an empty stack is null)");
        if (versionQuestions > 0) result.notes.add(versionQuestions + " question(s) for the game's version are answered with the version the mod was built for");
        if (numberTables > 0) result.notes.add(numberTables + " read(s) of a table by a block's or item's number now allow for modern numbers");
        if (slotWrites > 0) result.notes.add(slotWrites + " assignment(s) to an element of a player's slot arrays now reach the inventory");
        if (forwardCalls > 0) result.notes.add(forwardCalls + " call(s) of " + version.id() + " API now call their " + forwardId(version) + " equivalent");
        if (livingCasts > 0) result.notes.add(livingCasts + " use(s) of members only EntityLiving has (1.5.2 has no EntityLivingBase) now cast to it");
        if (intPools > 0) result.notes.add(intPools + " shared int array pool(s) (copies of IntCache) hand out new arrays, as world generation uses several threads");
        if (slotless > 0) result.notes.add(slotless + " tile entity class(es) that call themselves an inventory but can hold nothing now have no slots");
        if (dropsMeta > 0) result.notes.add(dropsMeta + " getDrops metadata read(s) of the already removed block use the metadata parameter");
        if (buildHeightChecks > 0) result.notes.add(buildHeightChecks + " hard-coded 0..256 height check(s) on a y coordinate now use the world's build range");
        if (floorReads > 0) result.notes.add(floorReads + " read(s) of 1.7.10's bedrock layer at y=0 now read the world's bottom layer");
        if (floorClamps > 0) result.notes.add(floorClamps + " tile entity height clamp(s) to 1.7.10's bedrock floor now count from the world's bottom");

        // Resources.
        LegacyResourceConverter resources = new LegacyResourceConverter().bareSoundsAreVanilla(bareSoundsAreVanilla(version, jar.sourceVersion))
                .squareAnimationFrames(version != LegacyVersion.V1_20_1).textAnimations(version == LegacyVersion.V1_5_2);
        if (version == LegacyVersion.V1_7_10 || version.forward() == LegacyVersion.V1_7_10) resources.keepLaterVanilla(true);
        else if (version == LegacyVersion.V1_12_2) resources.keepLaterVanilla(false);
        Map<String, byte[]> outResources = new LinkedHashMap<>();
        if (gapMarks.manifest() != null) outResources.put(GapHooks1201.MANIFEST, gapMarks.manifest().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        for (var e : other.entrySet()) {
            String name = oldScreens.getOrDefault(e.getKey(), e.getKey());
            if (isSignatureFile(name)) continue;
            // JS coremods are Forge 1.13+'s: a legacy jar carries them for its modern half (one jar for several versions), and NeoForge would run them
            // against 1.21 classes. The legacy half's coremods are FML plugins, handled apart.
            if (name.equals("META-INF/coremods.json") && version != LegacyVersion.V1_20_1) continue;
            if (name.startsWith(SERVICES)) {
                writeServiceDescriptor(outResources, name, e.getValue(), remapper::map);
                continue;
            }
            // Forge 1.5.2 kept a mod's files under /mods/<id>/ (textures, lang, sounds); they are the mod's assets/<id>/ for the modern resource system.
            // The original stays too: mods also read them as class path files.
            if (version.numericIds() && name.startsWith("mods/") && name.indexOf('/', 5) > 5 && !name.endsWith("/")) {
                String rest = name.substring(5);
                // A domain with a slash (Immibis' "immibis/redlogic": /mods/immibis/redlogic/textures/...) is the resource domain "immibis/redlogic",
                // which the runtime turns into the namespace immibis_redlogic (Ids.namespace): the folder before textures/ or lang/ is the whole domain.
                int dirAt = Math.min(idxOrMax(rest, "/textures/"), idxOrMax(rest, "/lang/"));
                if (dirAt != Integer.MAX_VALUE && rest.substring(0, dirAt).indexOf('/') >= 0) {
                    rest = rest.substring(0, dirAt).replace('/', '_').replace('.', '_') + rest.substring(dirAt);
                }
                resources.accept("assets/" + rest, e.getValue());
            }
            if (version == LegacyVersion.V1_5_2) resources.acceptRootTexture(name, e.getValue());
            if (version == LegacyVersion.V1_12_2) {
                String structure = org.kylebeep.legacyconnector.loader.resource.StructureFiles1122.modernPath(name);
                if (structure != null && !other.containsKey(structure)) outResources.put(structure, e.getValue());
                String ownName = org.kylebeep.legacyconnector.loader.resource.StructureFiles1122.ownName(name);
                if (ownName != null) outResources.put(ownName, e.getValue());
            }
            if (resources.accept(name, e.getValue())) continue;
            outResources.put(name, e.getValue());
        }
        if (version.flatNames()) {
            // 1.4.7: sprite sheets named by the code are cut into one texture per tile, which the atlas stitches (see SheetCutter)
            org.kylebeep.legacyconnector.loader.resource.SheetCutter cutter = new org.kylebeep.legacyconnector.loader.resource.SheetCutter();
            cutter.scan(nodes.values());
            if (cutter.found()) {
                Map<String, byte[]> tiles = cutter.cut(other);
                if (!tiles.isEmpty()) {
                    outResources.putAll(tiles);
                    resources.addsTextures();
                    // counted by their folders: numbered sheets are named by no literal
                    long cut = tiles.keySet().stream().map(k -> k.substring(0, k.lastIndexOf('/'))).filter(k -> !k.endsWith("/override") && !k.endsWith("/whole")).distinct().count();
                    result.notes.add("Cut " + cut + " sprite sheet(s) into " + tiles.size() + " texture(s)");
                }
            }
        }
        outResources.putAll(resources.finish());
        if ((version == LegacyVersion.V1_5_2 || version == LegacyVersion.VB1_7_3 || version.flatNames()) && org.kylebeep.legacyconnector.loader.resource.OldGameTextures.enabled()) {
            // a jar of 1.5.2 or older replaced the game's textures with its own files of the same names
            java.util.List<String> replaced = new java.util.ArrayList<>();
            org.kylebeep.legacyconnector.loader.resource.OldGameTextures.replacements(other, replaced).forEach(outResources::putIfAbsent);
            if (!replaced.isEmpty()) {
                result.notes.add("Replaces " + replaced.size() + " texture file(s) of the game, as its files did in Minecraft " + version.id() + " and older ("
                        + org.kylebeep.legacyconnector.loader.resource.OldGameTextures.CONFIG_KEY + "=false turns it off): "
                        + String.join(", ", replaced.subList(0, Math.min(12, replaced.size()))) + (replaced.size() > 12 ? ", ..." : ""));
            }
        }
        if (LegacyMixinConfigs.handles(version) && jar.hasMods()) {
            jar.mixinConfigResources.clear();
            java.util.Set<String> droppedMixins = new java.util.HashSet<>(), reducedMixins = new java.util.HashSet<>();
            LegacyModSet mods = modSet(version).recorded();
            // 1.12.2: the booter's conditions and plugins; 1.7.10: the lists its early and late mixin loaders give in code
            boolean asked = mixinDecisions != null && (version == LegacyVersion.V1_12_2 || version == LegacyVersion.V1_7_10 && nodes.values().stream().anyMatch(LateMixinLists1710::isLoader));
            MixinsInPlace1710.Result inPlace = new MixinsInPlace1710.Result();
            MixinQueue.Decisions own = asked ? mixinDecisions.apply(jar, mods) : null;
            if (asked) TranslationDeps.record(SetAnswersHosted.MIXINS, "", () -> decisionsOf(own));
            result.notes.addAll(LegacyMixinConfigs.apply(jar, outResources, nodes, hierarchy, droppedMixins, remapper::map, mods, own, reducedMixins, inPlace));
            result.mixinsInPlace.addAll(inPlace.table());
            for (String name : reducedMixins) outClasses.put(name + ".class", bytes(nodes.get(name)));
            java.util.Set<String> withoutHandlers = new java.util.HashSet<>(droppedMixins);
            withoutHandlers.addAll(reducedMixins);
            result.notes.addAll(VanillaMixinHooks.finish(jar.mixinHooks, outResources, withoutHandlers, remapper::map, result.links,
                    version == LegacyVersion.V1_7_10 ? shim.places() : java.util.Set.of(), inPlace, own == null ? Map.of() : own.listed()));
            // a mixin that is not applied is never loaded: what it references of the legacy API is not a placeholder in use
            result.links.forgetReferencesFrom(droppedMixins);
        }
        byte[] additions = CoremodAdditionMixins.config(jar, nodes);
        if (additions != null) {
            String config = CoremodAdditionMixins.configName(jar);
            outResources.put(config, additions);
            if (!jar.mixinConfigResources.contains(config)) jar.mixinConfigResources.add(config);
            result.notes.add("Interfaces and accessors this jar's coremod added to Minecraft classes are applied to the legacy API classes as mixins (" + config + ")");
        }

        if (jar.coreModClass != null) {
            // The runtime constructs the coremod's plugin (without applying its transformers), as FML did.
            // second line: the Minecraft version of the plugin's jar (plugins check FMLInjectionData.data()[4])
            // under the name the class has in the translated jar: a relocated package moves the plugin too (Rival Rebels beside a modern mod, #338)
            String plugin = remapper.map(jar.coreModClass.trim().replace('.', '/')).replace('/', '.');
            outResources.put(COREMOD_RESOURCE, (plugin + "\n" + version.id()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        if (jar.ownTweaker() != null) {
            String tweaker = remapper.map(jar.ownTweaker().replace('.', '/')).replace('/', '.');
            outResources.put(TWEAKER_RESOURCE, (tweaker + "\n" + jar.tweakOrder).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        if (!jar.hasMods() && jar.containerMod != null) {
            // a coremod's mod container listed as a mod (CoreModContainers): a mod file, so NeoForge registers its mixin configs; no legacy lifecycle
            outResources.put("META-INF/neoforge.mods.toml", ModMetadataGenerator.modsToml(jar));
            outClasses.put(ModMetadataGenerator.entrypointName(jar.containerMod) + ".class", ModMetadataGenerator.entrypointClass(jar, jar.containerMod));
        }
        if (jar.hasMods()) {
            outResources.put("META-INF/neoforge.mods.toml", ModMetadataGenerator.modsToml(jar));
            outResources.put(ModMetadataGenerator.LEGACY_JSON, ModMetadataGenerator.legacyJson(jar));
            for (LegacyModDecl mod : jar.mods) {
                outClasses.put(ModMetadataGenerator.entrypointName(mod) + ".class", ModMetadataGenerator.entrypointClass(jar, mod));
            }
        }

        // A synthesized class can only be generated with its legacy supertypes, which may be synthesized too.
        for (String c : List.copyOf(result.demand.classes)) closeSupertypes(c, hierarchy, result.demand);
        result.links.synthesizedClasses.addAll(result.demand.classes);
        if (!modernLibraries.isEmpty()) result.links.checkBridgedLibraries(hierarchy);

        if (version == LegacyVersion.V1_12_2) {
            int moved = org.kylebeep.legacyconnector.loader.transform.compat.CellsMixinPackages.apply(jar, outResources, outClasses);
            if (moved > 0) result.notes.add("Moved " + moved + " mixin class(es) to keep ordinary classes in their original package loadable");
        }
        if (version == LegacyVersion.V1_12_2) {
            int moved = org.kylebeep.legacyconnector.loader.resource.UnitNamespaces1122.apply(outResources, org.kylebeep.legacyconnector.loader.resource.UnitNamespaces1122.current());
            if (moved > 0) result.notes.add(moved + " file(s) named after a mod that runs next to its newer copy are under its unit id");
        }
        outClasses = sanitizePackages(outClasses);
        Manifest outManifest = cleanManifest(manifest, jar);
        // Provenance watermark (docs/wiki/Cache-and-Redistribution.md): hashing the original costs a few ms per translated jar only.
        String originalSha = org.kylebeep.legacyconnector.loader.Provenance.sha256Hex(jar.existing());
        org.kylebeep.legacyconnector.loader.Provenance.addManifest(outManifest.getMainAttributes(), jar, originalSha);
        outResources.put(org.kylebeep.legacyconnector.loader.Provenance.RESOURCE,
                org.kylebeep.legacyconnector.loader.Provenance.json(jar, originalSha, TRANSFORMER_VERSION));
        ServiceFiles.dropDangling(outResources, outClasses.keySet(), result.notes);
        write(output, outManifest, outClasses, outResources, overlayOriginal(jar, output));
        return result;
    }

    /**
     * What FML's transformer gave every event class of 1.7.10 (a public constructor without arguments: mods make an instance to reach its listener list), and
     * public static handlers: FML's own bus took no static ones, so a mod that finds them itself opened them with its class transformer when the class loaded.
     */
    static void eventClasses1710(java.util.Collection<ClassNode> nodes, Hierarchy hierarchy) {
        String events = LegacyVersion.V1_7_10.linkPrefix() + "cpw/mods/fml/common/eventhandler/";
        for (ClassNode node : nodes) {
            ForgeEventConstructors.apply(node, hierarchy, events + "Event");
            for (var m : node.methods) {
                if ((m.access & org.objectweb.asm.Opcodes.ACC_STATIC) == 0 || (m.access & org.objectweb.asm.Opcodes.ACC_PUBLIC) != 0 || m.visibleAnnotations == null
                        || m.visibleAnnotations.stream().noneMatch(a -> a.desc.equals("L" + events + "SubscribeEvent;"))) continue;
                m.access = m.access & ~(org.objectweb.asm.Opcodes.ACC_PRIVATE | org.objectweb.asm.Opcodes.ACC_PROTECTED) | org.objectweb.asm.Opcodes.ACC_PUBLIC;
            }
        }
    }

    /**
     * A class in a directory that is no Java identifier (a mod that shaded a library under its project name, e.g. NTM-CE)
     * makes the module system reject the jar ("Invalid package name") and the whole game fails to start. The invalid
     * segments are renamed (every other character becomes '_') across all classes; string references stay unchanged.
     */
    static Map<String, byte[]> sanitizePackages(Map<String, byte[]> classes) {
        Map<String, String> prefixes = new java.util.HashMap<>();
        for (String name : classes.keySet()) {
            int slash = name.lastIndexOf('/');
            if (slash < 0 || name.startsWith("META-INF/")) continue;
            String[] segs = name.substring(0, slash).split("/");
            StringBuilder from = new StringBuilder(), to = new StringBuilder();
            for (String seg : segs) {
                String fixed = fixSegment(seg);
                from.append(seg).append('/');
                to.append(fixed).append('/');
                if (!fixed.equals(seg)) prefixes.put(from.toString(), to.toString());
            }
        }
        if (prefixes.isEmpty()) return classes;
        org.objectweb.asm.commons.Remapper remapper = new org.objectweb.asm.commons.Remapper() {
            @Override
            public String map(String internalName) {
                int i = internalName.lastIndexOf('/');
                if (i < 0) return internalName;
                String dir = internalName.substring(0, i + 1);
                // longest invalid prefix wins: rebuild segment by segment
                StringBuilder from = new StringBuilder(), to = new StringBuilder();
                String[] segs = dir.split("/");
                boolean changed = false;
                for (String seg : segs) {
                    String fixed = fixSegment(seg);
                    changed |= !fixed.equals(seg);
                    to.append(fixed).append('/');
                }
                return changed ? to + internalName.substring(i + 1) : internalName;
            }
        };
        Map<String, byte[]> out = new LinkedHashMap<>();
        for (var e : classes.entrySet()) {
            String name = e.getKey();
            if (!name.endsWith(".class") || name.startsWith("META-INF/")) {
                out.put(name, e.getValue());
                continue;
            }
            ClassWriter cw = new ClassWriter(0);
            new ClassReader(e.getValue()).accept(new ClassRemapper(cw, remapper), 0);
            out.put(remapper.map(name.substring(0, name.length() - 6)) + ".class", cw.toByteArray());
        }
        return out;
    }

    private static String fixSegment(String seg) {
        if (seg.isEmpty()) return seg;
        StringBuilder sb = new StringBuilder(seg.length());
        for (int i = 0; i < seg.length(); i++) {
            char c = seg.charAt(i);
            boolean ok = i == 0 ? Character.isJavaIdentifierStart(c) : Character.isJavaIdentifierPart(c);
            sb.append(ok ? c : '_');
        }
        return sb.toString();
    }

    /** Libraries the platform ships as modules: a bundled copy would split their packages and JPMS refuses to boot. */
    private static final List<String> PLATFORM_LIBRARIES = List.of("org/spongepowered/asm/", "org/spongepowered/tools/",
            "com/llamalad7/mixinextras/",
            // the client ships JOrbis/JOgg (sound); mods that bundle them for their own sound code (MTS) would split the package
            "com/jcraft/jorbis/", "com/jcraft/jogg/");

    static boolean isPlatformLibrary(String className) {
        for (String prefix : PLATFORM_LIBRARIES) {
            if (className.startsWith(prefix)) return true;
        }
        return false;
    }

    /**
     * Drops bundled copies of {@link #PLATFORM_LIBRARIES} (1.12.2 mods shaded Mixin for their own mixins, which target 1.12
     * classes and cannot apply here) and the service registrations that would load them as launcher or Mixin services.
     * References to the dropped classes link to NeoForge's Mixin.
     */
    /**
     * A service file whose entries are not one valid class name per line (xpp3's {@code META-INF/services/org.xmlpull.v1.XmlPullParserFactory} holds
     * {@code org.xmlpull.mxp1.MXParser,org.xmlpull...}, read by the library itself, not by ServiceLoader) stops the module layer with
     * "Invalid service provider name". It moves to {@code META-INF/legacy-services/} and string literals naming the old path follow.
     */
    static int relocateInvalidServices(Map<String, byte[]> other, java.util.function.BiConsumer<String, String> redirect) {
        int moved = 0;
        for (var name : new ArrayList<>(other.keySet())) {
            if (!name.startsWith("META-INF/services/") || name.length() == "META-INF/services/".length()) continue;
            String text = new String(other.get(name), java.nio.charset.StandardCharsets.UTF_8);
            boolean bad = false;
            for (String line : text.split("\\R")) {
                int hash = line.indexOf('#');
                String l = (hash >= 0 ? line.substring(0, hash) : line).trim();
                if (!l.isEmpty() && !l.matches("[\\p{L}\\p{N}_$.]+")) { bad = true; break; }
            }
            if (!bad) continue;
            String to = "META-INF/legacy-services/" + name.substring("META-INF/services/".length());
            other.put(to, other.remove(name));
            redirect.accept(name, to);
            moved++;
        }
        return moved;
    }

    static int dropPlatformLibraries(Map<String, byte[]> classes, Map<String, byte[]> other) {
        int dropped = 0;
        for (var it = classes.keySet().iterator(); it.hasNext(); ) {
            if (isPlatformLibrary(it.next())) {
                it.remove();
                dropped++;
            }
        }
        for (var it = other.keySet().iterator(); it.hasNext(); ) {
            String name = it.next();
            if (!name.startsWith("META-INF/services/")) continue;
            String service = name.substring("META-INF/services/".length());
            if (service.startsWith("cpw.mods.modlauncher.") || service.startsWith("org.spongepowered.") || service.equals("javax.annotation.processing.Processor")) {
                it.remove();
                dropped++;
            }
        }
        return dropped;
    }

    private static void closeSupertypes(String name, Hierarchy hierarchy, SynthDemand demand) {
        ClassInfo info = hierarchy.find(name);
        if (info == null) return;
        for (String parent : info.superName == null ? info.interfaces : concat(info.superName, info.interfaces)) {
            if (hierarchy.isSynth(parent) && demand.classes.add(parent)) closeSupertypes(parent, hierarchy, demand);
        }
    }

    private static List<String> concat(String first, List<String> rest) {
        List<String> out = new ArrayList<>(rest.size() + 1);
        out.add(first);
        out.addAll(rest);
        return out;
    }

    static Manifest cleanManifest(Manifest in, LegacyJar jar) {
        Manifest out = new Manifest();
        Attributes attrs = out.getMainAttributes();
        attrs.put(Attributes.Name.MANIFEST_VERSION, "1.0");
        if (in != null) {
            for (var e : in.getMainAttributes().entrySet()) {
                String key = e.getKey().toString();
                // Legacy loader hooks are meaningless (and some actively harmful) on modern FML. Multi-Release: the copy for this Java already is the
                // class (MultiReleaseCopies); with the line the game would take the untranslated file over it.
                if (key.startsWith("FML") || key.equals("TweakClass") || key.equals("TweakOrder") || key.equals("MixinConfigs")
                        || key.equals("Main-Class") || key.equals("Class-Path") || key.equals("ContainedDeps")
                        || key.equals("Automatic-Module-Name") || key.equals("Multi-Release")) {
                    continue;
                }
                attrs.put(e.getKey(), e.getValue());
            }
            // Per-entry attributes hold signature digests that no longer match; drop them all.
        }
        attrs.putValue("LegacyConnector-Legacy-Version", jar.version.id());
        attrs.putValue("LegacyConnector-Source", jar.fileName());
        if (!jar.hasMods() && jar.containerMod == null) attrs.putValue("FMLModType", "GAMELIBRARY");
        return out;
    }

    static void write(Path output, Manifest manifest, Map<String, byte[]> classes, Map<String, byte[]> resources) throws IOException {
        write(output, manifest, classes, resources, null);
    }

    /**
     * {@code original}: the user's jar, which then serves the resources it holds unchanged ({@link org.kylebeep.legacyconnector.loader.OverlayJars}):
     * they are left out of {@code output} and listed in its index; null writes every entry.
     */
    static void write(Path output, Manifest manifest, Map<String, byte[]> classes, Map<String, byte[]> resources, Path original) throws IOException {
        // Mixin generates org.spongepowered.asm.synthetic.* itself (module mixin_synthetic); a mod jar that ships a stray Dummy there (Blueprint)
        // exports the same package from a second module and the module layer fails to resolve with any other mod that has synthetic classes.
        classes = withoutMixinSynthetic(classes);
        resources = withoutMixinSynthetic(resources);
        Files.createDirectories(output.getParent());
        Map<String, org.kylebeep.legacyconnector.loader.OverlayJars.Served> served = original == null ? Map.of()
                : org.kylebeep.legacyconnector.loader.OverlayJars.servedByOriginal(original, classes, resources);
        Path tmp = output.resolveSibling(output.getFileName() + ".tmp");
        try (OutputStream os = Files.newOutputStream(tmp); JarOutputStream jos = new JarOutputStream(os, manifest)) {
            // directory entries too: a mod that mounts a folder of its own jar (ComputerCraft's ROM) looks it up with ZipFile.getEntry("lua/rom")
            var dirs = new java.util.TreeSet<String>();
            for (String n : resources.keySet()) addParents(dirs, n);
            for (String n : classes.keySet()) addParents(dirs, n);
            for (String d : dirs) {
                if (resources.containsKey(d) || classes.containsKey(d)) continue;
                ZipEntry entry = new ZipEntry(d);
                entry.setTime(0);
                jos.putNextEntry(entry);
                jos.closeEntry();
            }
            for (var e : resources.entrySet()) if (!served.containsKey(e.getKey())) put(jos, e.getKey(), e.getValue());
            for (var e : classes.entrySet()) put(jos, e.getKey(), e.getValue());
            if (!served.isEmpty()) put(jos, org.kylebeep.legacyconnector.loader.OverlayJars.INDEX, org.kylebeep.legacyconnector.loader.OverlayJars.index(served, resources));
        }
        moveIntoPlace(tmp, output);
    }

    private static Map<String, byte[]> withoutMixinSynthetic(Map<String, byte[]> in) {
        boolean any = false;
        for (String n : in.keySet()) if (n.startsWith("org/spongepowered/asm/synthetic/")) { any = true; break; }
        if (!any) return in;
        Map<String, byte[]> out = new LinkedHashMap<>(in);
        out.keySet().removeIf(n -> n.startsWith("org/spongepowered/asm/synthetic/"));
        return out;
    }

    private static boolean misfiledClass(String path, byte[] data) {
        if (!path.startsWith("assets/") && !path.startsWith("data/")) return false;
        try {
            return !new ClassReader(data).getClassName().equals(path.substring(0, path.length() - 6));
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static void addParents(java.util.Set<String> dirs, String name) {
        if (name.startsWith("META-INF/")) return; // the manifest's folder is written by JarOutputStream
        for (int i = name.indexOf('/'); i >= 0; i = name.indexOf('/', i + 1)) dirs.add(name.substring(0, i + 1));
    }

    /**
     * Windows refuses the rename while another process holds the target or the new file (an antivirus scanning the fresh
     * jar, a second game instance writing the same cache entry): retry for a few seconds; if another writer already put
     * the same jar in place, keep theirs. The name does not say for which mod set a jar was translated, so its entries are compared.
     */
    static void moveIntoPlace(Path tmp, Path output) throws IOException {
        IOException last = null;
        for (int attempt = 0; attempt < 20; attempt++) {
            try {
                org.kylebeep.legacyconnector.loader.FileReplace.replace(tmp, output);
                return;
            } catch (java.nio.file.FileSystemException e) {
                last = e;
                try {
                    Thread.sleep(250);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        if (sameEntries(tmp, output)) {
            Files.deleteIfExists(tmp);
            return;
        }
        throw last;
    }

    /** Whether two jars hold the same entries with the same contents (their manifests' times differ). */
    static boolean sameEntries(Path a, Path b) {
        try (var one = new java.util.zip.ZipFile(a.toFile()); var two = new java.util.zip.ZipFile(b.toFile())) {
            if (one.size() != two.size()) return false;
            for (var it = one.entries().asIterator(); it.hasNext();) {
                ZipEntry x = it.next(), y = two.getEntry(x.getName());
                if (y == null || x.getCrc() != y.getCrc() || x.getSize() != y.getSize()) return false;
            }
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    private static void put(JarOutputStream jos, String name, byte[] data) throws IOException {
        ZipEntry entry = new ZipEntry(name);
        entry.setTime(0); // reproducible output
        jos.putNextEntry(entry);
        org.kylebeep.legacyconnector.loader.DeferredAssets.writeTo(data, jos);
        jos.closeEntry();
    }

    /** ServiceLoader looks up the binary interface name and instantiates the listed binary provider names. */
    static void writeServiceDescriptor(Map<String, byte[]> out, String path, byte[] data, java.util.function.UnaryOperator<String> map) {
        String service = path.substring(SERVICES.length());
        String mappedPath = SERVICES + map.apply(service.replace('.', '/')).replace('/', '.');
        String input = new String(data, java.nio.charset.StandardCharsets.UTF_8);
        String mapped = PROVIDER_LINE.matcher(input).replaceAll(match -> {
            String provider = map.apply(match.group(2).replace('.', '/')).replace('/', '.');
            return java.util.regex.Matcher.quoteReplacement(match.group(1) + provider);
        });
        out.merge(mappedPath, mapped.equals(input) ? data : mapped.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                LegacyJarTransformer::joinProviders);
    }

    private static byte[] joinProviders(byte[] first, byte[] second) {
        byte[] combined = java.util.Arrays.copyOf(first, first.length + 1 + second.length);
        combined[first.length] = '\n';
        System.arraycopy(second, 0, combined, first.length + 1, second.length);
        return combined;
    }

    private static int idxOrMax(String s, String part) {
        int i = s.indexOf(part);
        return i < 0 ? Integer.MAX_VALUE : i;
    }

    static boolean isSignatureFile(String name) {
        if (!name.startsWith("META-INF/") || name.indexOf('/', 9) >= 0) return false;
        String upper = name.toUpperCase();
        return upper.endsWith(".SF") || upper.endsWith(".RSA") || upper.endsWith(".DSA") || upper.endsWith(".EC")
                || upper.startsWith("META-INF/SIG-");
    }

    private static String stripJar(String fileName) {
        return fileName.endsWith(".jar") ? fileName.substring(0, fileName.length() - 4) : fileName;
    }
}
