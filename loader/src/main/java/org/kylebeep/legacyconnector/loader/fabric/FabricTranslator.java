package org.kylebeep.legacyconnector.loader.fabric;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.Attributes;
import java.util.jar.Manifest;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.kylebeep.legacyconnector.loader.ArchiveBudget;
import org.kylebeep.legacyconnector.loader.ArchivePaths;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyModDecl;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.NativeLibraries1201;
import org.kylebeep.legacyconnector.loader.fabric.compat.FabricAsmEnums;
import org.kylebeep.legacyconnector.loader.fabric.compat.FabricGeckoArmorMixin;
import org.kylebeep.legacyconnector.loader.fabric.compat.FabricHandMadeAtlas;
import org.kylebeep.legacyconnector.loader.fabric.compat.FabricPluginMarks;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.kylebeep.legacyconnector.loader.transform.Forge1201Transformer;
import org.kylebeep.legacyconnector.loader.transform.LegacyJarTransformer;
import org.kylebeep.legacyconnector.loader.transform.Mc1201Tables;
import org.kylebeep.legacyconnector.loader.transform.SideOnlyStripper;
import org.kylebeep.legacyconnector.loader.transform.NativeClasses1201;
import org.kylebeep.legacyconnector.loader.transform.TranslationDeps;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;

/**
 * Translates Fabric mods of Minecraft 1.20.1 or an older version ({@link FabricSource}) into Fabric mods of 1.21.1 that Sinytra Connector loads (docs/wiki/Fabric-1.20.1.md): the name step
 * ({@link FabricNames}), the Minecraft part of the forward stages, each with its Fabric API rows in front ({@code ForwardStage.F_1201}), and the metadata
 * for the host version. The result keeps Mojang names: Connector renames intermediary names only, so everything else in it passes untouched.
 * <p>
 * The jars given to {@link #add} are one set, translated against each other. Nested jars are units of their own and go back to their place.
 */
public final class FabricTranslator {
    /** The empty refmap every mixin config names: Connector resolves the annotation strings itself for a config without one. */
    static final String REFMAP = "legacyconnector-empty.refmap.json";
    private static final String AT = "META-INF/accesstransformer.cfg";
    /** Jars in jars in jars, as deep as the 1.20.1 lane looks. */
    private static final int MAX_DEPTH = 3;
    /** One entry and one jar with all that is nested in it, unpacked: held in memory here, so less than the loader allows for unpacking to disk. */
    private static final long MAX_ENTRY = 256L << 20, MAX_JAR = 1L << 30;

    /** One jar (or nested jar) of the set. */
    private static final class Unit {
        String file;
        FabricSource source;
        Path named;
        FabricMetadata meta;
        /** Bytes of a nested jar that has nothing of Minecraft in it and stays as it is; null otherwise. */
        byte[] unchanged;
        boolean usesMinecraft;
        final Map<String, Unit> nested = new LinkedHashMap<>();
        final Set<String> classes = new LinkedHashSet<>();
        /** Set by {@link #scan}. */
        List<ClassInfo> scan;
        /** Lines for the report, from reading the jar. */
        final List<String> report = new ArrayList<>();
    }

    public static final class Result {
        public final String file;
        public final Path output;
        public final List<LegacyJarTransformer.Result> units = new ArrayList<>();
        /** Why the jar was not translated ({@link #output} does not exist then); null when it was. */
        public Exception failure;
        /** What the player should know: injections taken out, nested jars left out. */
        public final List<String> report = new ArrayList<>();

        Result(String file, Path output) {
            this.file = file;
            this.output = output;
        }
    }

    private static final String ENVIRONMENT = "Lnet/fabricmc/api/Environment;";
    private final ShimIndex shim;
    private final Path work;
    private final FabricNameTable table;
    private final List<Unit> units = new ArrayList<>();
    private final Map<Path, Unit> tops = new LinkedHashMap<>();
    private Map<String, ClassInfo> platform = Map.of();
    private GameCode game = GameCode.NONE;
    private String side;
    private Map<String, String> installed = Map.of();
    private int counter;

    /** @param work an empty folder for intermediate jars, the caller's to delete */
    public FabricTranslator(ShimIndex shim, Path work) {
        this(shim, work, null);
    }

    /** @param table the name table for every version instead of the packed ones (tests); null for those */
    FabricTranslator(ShimIndex shim, Path work, FabricNameTable table) {
        this.table = table;
        this.shim = shim;
        this.work = work;
    }

    /** Classes of the installed Fabric API and other native mods whose mixins add members to Minecraft classes. */
    public FabricTranslator platform(Map<String, ClassInfo> classes) {
        this.platform = classes;
        return this;
    }

    /** The installed game's code, to find injections that have no place in it. */
    public FabricTranslator game(GameCode code) {
        this.game = code;
        return this;
    }

    /** The side the mods run on, {@code CLIENT} or {@code SERVER}: members of the other one ({@code @Environment}) are taken out. Null keeps them all. */
    public FabricTranslator side(String side) {
        this.side = side;
        return this;
    }

    /** Mod ids whose copy nested in a jar is left out, and why. */
    public FabricTranslator installed(Map<String, String> ids) {
        this.installed = ids;
        return this;
    }

    /** Reads a jar into the set and runs the name step on it. A jar that cannot be read (or is larger than the limits) leaves nothing in the set. */
    public void add(Path jar) throws IOException {
        add(jar, FabricSource.MC_1_20_1);
    }

    public void add(Path jar, FabricSource source) throws IOException {
        add(jar, source, new ArchiveBudget(MAX_ENTRY, MAX_JAR));
    }

    void add(Path jar, FabricSource source, ArchiveBudget budget) throws IOException {
        int before = units.size();
        try {
            byte[] data;
            try (InputStream in = Files.newInputStream(jar)) {
                data = budget.read(in);
            }
            tops.put(jar, unit(jar.getFileName().toString(), source, data, read(data, budget), 0, budget));
        } catch (IOException | RuntimeException e) {
            units.subList(before, units.size()).clear();
            throw e;
        }
    }

    private static final java.util.Set<String> LOADER_LIBRARIES = java.util.Set.of("mm", "mm_shedaniel");

    /** @param file a plain file name */
    private Unit unit(String file, FabricSource source, byte[] data, Map<String, byte[]> entries, int depth, ArchiveBudget budget) throws IOException {
        Unit u = new Unit();
        u.file = file;
        u.source = source;
        byte[] json = entries.remove(FabricMetadata.FILE);
        u.meta = json == null ? null : FabricMetadata.parse(json);
        FabricNameTable t = table != null ? table : FabricNameTable.get(source.mc);
        if (!t.available()) throw new IllegalStateException("This build has no intermediary names of Minecraft " + source.mc + " (" + FabricNameTable.resource(source.mc) + ")");
        FabricNames names = new FabricNames(t);
        List<String> access = new ArrayList<>();
        Map<String, byte[]> out = new LinkedHashMap<>();
        if (u.meta != null) {
            for (String path : u.meta.nested()) {
                byte[] inner = entries.remove(path);
                String name = ArchivePaths.plainArchiveName(path);
                String why = name == null ? "not a usable file name" : inner == null ? "not in the jar" : depth == MAX_DEPTH ? "nested too deep" : null;
                if (why != null) {
                    u.meta.removeNested(path);
                    u.report.add("the nested jar " + path.replaceAll("\\p{Cntrl}", "?") + " is left out: " + why);
                    continue;
                }
                Map<String, byte[]> content = read(inner, budget);
                if (fabricApiModule(content.keySet())) {
                    u.meta.removeNested(path); // the installed Forgified Fabric API is the API
                    continue;
                }
                byte[] innerJson = content.get(FabricMetadata.FILE);
                FabricMetadata innerMeta = innerJson == null ? null : FabricMetadata.parse(innerJson);
                String instead = innerMeta == null ? null : installed.get(innerMeta.id());
                if (instead != null) {
                    u.meta.removeNested(path);
                    u.report.add("the nested " + innerMeta.id().replaceAll("\\p{Cntrl}", "?") + " for " + source.mc + " is left out: " + instead);
                    continue;
                }
                u.nested.put(path, unit(name, source, inner, content, depth + 1, budget));
            }
            java.util.Set<String> refmaps = new java.util.LinkedHashSet<>();
            for (String config : u.meta.mixins()) {
                JsonObject c = json(entries.get(config));
                if (c != null && c.has("refmap") && c.get("refmap").isJsonPrimitive()) refmaps.add(c.get("refmap").getAsString());
            }
            for (String refmapFile : refmaps) {
                JsonObject refmap = json(entries.get(refmapFile));
                if (refmap == null) continue;
                names.addRefmap(refmap);
                // its answers are in the annotations now; left in the jar, the transformer asked it again and wrote the intermediary name over the Mojang
                // one (an @Invoker of a method 1.21.1 lacks: addMix became method_8074, which no row knows)
                entries.remove(refmapFile);
            }
            String widener = u.meta.accessWidener();
            if (widener != null && entries.get(widener) != null) access = names.accessWidener(new String(entries.remove(widener), StandardCharsets.UTF_8));
        }
        entries = FabricTags.data(entries);
        for (var e : entries.entrySet()) {
            String name = e.getKey();
            byte[] value = e.getValue();
            if (signature(name)) continue;
            if (name.endsWith(".class") && !name.startsWith("META-INF/")) {
                u.classes.add(name.substring(0, name.length() - 6));
                if (!u.usesMinecraft && new String(value, StandardCharsets.ISO_8859_1).contains("net/minecraft/")) u.usesMinecraft = true;
                try {
                    value = FabricTags.keys(names.renameClass(value));
                } catch (RuntimeException broken) {
                    // left as it is: the transformer reports a class it cannot read
                }
            }
            out.put(name, value);
        }
        if (!access.isEmpty()) out.put(AT, (String.join("\n", access) + "\n").getBytes(StandardCharsets.UTF_8));
        // a jar of data or assets only (a compatibility pack) still has the folders and formats of its version
        boolean resources = out.keySet().stream().anyMatch(n -> n.startsWith("data/") || n.startsWith("assets/"));
        if (!u.usesMinecraft && !resources && u.nested.isEmpty() && access.isEmpty()) u.unchanged = data;
        // a library that works on Fabric Loader's and Mixin's own insides (Fabric-ASM): Connector hosts it as it is, and the translation's reflection
        // helpers and weakened mixin configs have no place in it
        if (u.meta != null && LOADER_LIBRARIES.contains(u.meta.id()) && u.nested.isEmpty()) u.unchanged = data;
        // a folder of its own: the file name goes into the translation's provenance, and nested jars of two mods may share one
        u.named = ArchivePaths.child(Files.createDirectories(work.resolve("unit" + counter++)), u.file);
        if (u.named == null) throw new IOException("not a usable file name: " + u.file);
        Files.write(u.named, zip(out));
        units.add(u);
        return u;
    }

    /** Translates the set; one output jar per added jar, under its own file name. */
    public List<Result> translate(Path outputDir) throws IOException {
        List<Result> out = new ArrayList<>();
        for (Path jar : tops.keySet()) out.add(translate(jar, outputDir, null, null));
        return out;
    }

    /**
     * Translates one jar of the set.
     *
     * @param deps    records what the translation asks about the rest of the set (null: nothing does)
     * @param answers what the records say about the other jars' classes ({@link FabricFacts#answer})
     */
    Result translate(Path jar, Path outputDir, TranslationDeps deps, TranslationDeps.Answers answers) throws IOException {
        Files.createDirectories(outputDir);
        scan();
        Unit top = tops.get(jar);
        Result r = new Result(top.file, outputDir.resolve(top.file));
        Set<String> before = useOwnLibraries();
        try {
            byte[] data = deps == null ? translate(top, r, null) : deps.during(() -> translate(top, r, answers));
            Path tmp = r.output.resolveSibling(r.output.getFileName() + ".tmp");
            Files.write(tmp, data);
            Files.move(tmp, r.output, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            r.failure = e;
        } finally {
            Mc1201Tables.setFallbackRoots(before);
        }
        return r;
    }

    /**
     * A library the set brings itself (Create for Fabric) is the API its callers link against, as a Forge pack's own 1.20.1 library jar is: the rows that
     * reshape calls to the native 1.21.1 build of it stay off, or the library and its addons reference classes only that build has.
     *
     * @return the roots to put back
     */
    private Set<String> useOwnLibraries() {
        Set<String> before = Mc1201Tables.fallbackRoots();
        Set<String> roots = new java.util.TreeSet<>(before);
        for (Unit u : units) {
            if (u.meta != null && NativeLibraries1201.table().containsKey(u.meta.id())) roots.addAll(NativeLibraries1201.rootsOf(u.classes));
            // an older Cardinal Components, usually nested: the rows for its successor (6, for 1.21.1) would send calls to methods it does not have
            if (u.classes.stream().anyMatch(OLD_COMPONENTS::contains)) roots.addAll(COMPONENT_ROOTS);
        }
        Mc1201Tables.setFallbackRoots(roots);
        return before;
    }

    /** The component interface of Cardinal Components before 6, under its three packages over the years; and those packages. */
    private static final Set<String> OLD_COMPONENTS = Set.of("org/ladysnake/cca/api/v3/component/Component",
            "dev/onyxstudios/cca/api/v3/component/Component", "nerdhub/cardinal/components/api/component/Component");
    private static final Set<String> COMPONENT_ROOTS = Set.of("org/ladysnake/cca/", "dev/onyxstudios/cca/", "nerdhub/cardinal/");

    /** A class in Forge's packages: on Fabric only a library has one (Forge Config API Port is Forge's config classes under their names). */
    private static boolean forgeNamed(String name) {
        return name.startsWith("net/minecraftforge/");
    }

    /**
     * The classes of a jar and of its nested jars that change how every jar of the set is translated: the {@link #forgeNamed} ones, which keep their
     * names, and an {@link #OLD_COMPONENTS old component interface}, which turns its successor's rows off. Part of the cache key.
     */
    static Set<String> setWide(Path jar) throws IOException {
        Set<String> out = new java.util.TreeSet<>();
        ArchiveBudget budget = new ArchiveBudget(MAX_ENTRY, MAX_JAR);
        setWide(read(Files.readAllBytes(jar), budget), 0, budget, out);
        return out;
    }

    private static void setWide(Map<String, byte[]> entries, int depth, ArchiveBudget budget, Set<String> out) throws IOException {
        for (var e : entries.entrySet()) {
            String n = e.getKey();
            String c = n.endsWith(".class") ? n.substring(0, n.length() - 6) : null;
            if (c != null && (forgeNamed(c) || OLD_COMPONENTS.contains(c))) out.add(c);
            else if (depth < MAX_DEPTH && n.startsWith("META-INF/jars/") && n.endsWith(".jar")) setWide(read(e.getValue(), budget), depth + 1, budget, out);
        }
    }

    /** What the other jars' translations may ask about this one. */
    FabricFacts facts(Path jar, String stamp) throws IOException {
        scan();
        List<ClassInfo> all = new ArrayList<>();
        collect(tops.get(jar), all);
        return FabricFacts.of(all, stamp);
    }

    private static void collect(Unit u, List<ClassInfo> into) {
        into.addAll(u.scan);
        for (Unit n : u.nested.values()) collect(n, into);
    }

    private void scan() throws IOException {
        Set<String> before = useOwnLibraries(); // what a jar declares is read with the rows its own translation has
        try {
            for (Unit u : units) if (u.scan == null) u.scan = u.classes.isEmpty() ? List.of() : transformer(u).scan(legacyJar(u)); // a library without Minecraft code (Kotlin's) too: its classes are there
        } finally {
            Mc1201Tables.setFallbackRoots(before);
        }
    }

    private Forge1201Transformer transformer(Unit u) {
        Set<String> forge = new java.util.HashSet<>();
        for (Unit other : units) for (String c : other.classes) if (forgeNamed(c)) forge.add(c);
        return new Forge1201Transformer(shim).source(u.source.folder).keepNames(forge);
    }

    private byte[] translate(Unit u, Result result, TranslationDeps.Answers answers) throws IOException {
        result.report.addAll(u.report);
        Map<String, byte[]> out;
        if (u.unchanged != null) out = read(u.unchanged);
        else {
            Map<String, ClassInfo> peers = new HashMap<>(platform);
            for (Unit other : units) if (other != u) for (ClassInfo c : other.scan) if (!u.classes.contains(c.name)) peers.putIfAbsent(c.name, c);
            // Fabric Loader takes them out before anything reads a class: a method the translation adds beside an override must not call one that goes afterwards
            dropOtherSide(u.named, side);
            Path translated = Files.createDirectories(u.named.resolveSibling("out")).resolve("translated.jar");
            FabricFacts.Peers set = new FabricFacts.Peers(peers, answers);
            LegacyJarTransformer.Result unit = transformer(u).transform(legacyJar(u), translated, set);
            result.units.add(unit);
            out = read(Files.readAllBytes(translated));
            Files.delete(translated);
            out.remove("META-INF/neoforge.mods.toml"); // Connector writes it from fabric.mod.json, and skips a jar that has one
            out.remove("META-INF/mods.toml");
            List<String> dropped = new ArrayList<>();
            Set<String> clientOnly = clientMixins(u.meta, out);
            for (var e : out.entrySet()) {
                if (!e.getKey().endsWith(".class")) continue;
                byte[] c = e.getValue();
                if ("SERVER".equals(side) && !clientOnly.contains(e.getKey())) c = ConnectorMixins.withoutClientCode(c, dropped);
                e.setValue(ConnectorMixins.fit(c, u.classes, game, dropped));
            }
            withoutSuper(out, u.classes, set, dropped);
            FabricHandMadeAtlas.leaveOut(out, dropped);
            if (FabricAsmEnums.addsConstants(out)) FabricAsmEnums.detach(read(Files.readAllBytes(u.named)), out);
            unit.notes.addAll(dropped);
            result.report.addAll(dropped);
            if (u.meta != null) mixinConfigs(u.meta, out);
            if (u.meta != null) FabricPluginMarks.apply(u.meta.json, out);
            manifest(out);
        }
        for (var e : out.entrySet()) if (e.getKey().endsWith(".class")) e.setValue(ConnectorCode.fit(
                FabricGeckoArmorMixin.fit(e.getKey(), FabricAsmEnums.fit(e.getKey(), e.getValue()))));
        for (var n : u.nested.entrySet()) out.put(n.getKey(), translate(n.getValue(), result, answers));
        if (u.meta != null) out.put(FabricMetadata.FILE, u.meta.hosted());
        return zip(out);
    }

    /**
     * Names the classes that cannot load because an installed mod for 1.21.1 no longer has the class or interface they extend. Nothing can stand in for it here, and
     * without the line the game only shows a NoClassDefFoundError without saying which mod changed.
     */
    private static void withoutSuper(Map<String, byte[]> out, Set<String> own, Map<String, ClassInfo> set, List<String> report) {
        for (var e : new java.util.TreeMap<>(out).entrySet()) {
            if (!e.getKey().endsWith(".class")) continue;
            org.objectweb.asm.ClassReader c = new org.objectweb.asm.ClassReader(e.getValue());
            List<String> supers = new ArrayList<>(List.of(c.getInterfaces()));
            if (c.getSuperName() != null) supers.add(0, c.getSuperName());
            for (String s : supers) {
                if (s.startsWith("java/") || own.contains(s) || out.containsKey(s + ".class") || !Boolean.FALSE.equals(NativeClasses1201.presence(s)) || set.containsKey(s)) continue;
                report.add("Loss: " + c.getClassName().replace('/', '.') + " cannot load: it extends " + s.replace('/', '.')
                        + ", which the installed library for Minecraft 1.21.1 no longer has");
                break;
            }
        }
    }

    /**
     * Fabric Loader takes the {@code @Environment} members of the other side out of a class before anything reads it. Connector does so in its own
     * transformer, but the member must be gone earlier here: Mixin loads the class of every call in a mixin, and one that names a client class stops a
     * dedicated server when the target loads.
     */
    static byte[] withoutOtherSide(byte[] data, String side) {
        if (side == null || !new String(data, StandardCharsets.ISO_8859_1).contains(ENVIRONMENT)) return data;
        ClassNode node = new ClassNode();
        new ClassReader(data).accept(node, 0);
        if (SideOnlyStripper.removeOtherSide(node, Set.of(ENVIRONMENT), side) == 0) return data;
        ClassWriter out = new ClassWriter(0);
        node.accept(out);
        return out.toByteArray();
    }

    /** {@link #withoutOtherSide} for every class of a jar, in place. */
    private static void dropOtherSide(Path jar, String side) throws IOException {
        if (side == null) return;
        Map<String, byte[]> entries = read(Files.readAllBytes(jar));
        boolean changed = false;
        for (var e : entries.entrySet()) {
            if (!e.getKey().endsWith(".class")) continue;
            byte[] c = withoutOtherSide(e.getValue(), side);
            if (c == e.getValue()) continue;
            e.setValue(c);
            changed = true;
        }
        if (changed) Files.write(jar, zip(entries));
    }

    /** The mixin classes (as entries) that the jar's configs list for the client alone. */
    private static Set<String> clientMixins(FabricMetadata meta, Map<String, byte[]> out) {
        Set<String> found = new HashSet<>();
        if (meta != null) for (String config : meta.mixins()) {
            JsonObject c = json(out.get(config));
            if (c == null || !c.has("package") || !c.has("client") || !c.get("client").isJsonArray()) continue;
            for (var name : c.getAsJsonArray("client")) if (name.isJsonPrimitive()) found.add((c.get("package").getAsString() + "." + name.getAsString()).replace('.', '/') + ".class");
        }
        return found;
    }

    private static void mixinConfigs(FabricMetadata meta, Map<String, byte[]> out) {
        boolean any = false;
        for (String config : meta.mixins()) {
            JsonObject c = json(out.get(config));
            if (c == null) continue;
            c.addProperty("refmap", REFMAP);
            // a null in a list (a comma too many when the config was written) is no mixin: Mixin skips it, the tools that read the config after us may not
            for (String list : new String[] {"mixins", "client", "server"}) {
                if (c.has(list) && c.get(list).isJsonArray()) for (var i = c.getAsJsonArray(list).iterator(); i.hasNext(); ) if (i.next().isJsonNull()) i.remove();
            }
            out.put(config, c.toString().getBytes(StandardCharsets.UTF_8));
            any = true;
        }
        if (any) out.put(REFMAP, "{\"mappings\":{},\"data\":{}}".getBytes(StandardCharsets.UTF_8));
    }

    /** Connector's own marks must not be in the jar, nor FML's module type; the rest of the manifest (provenance included) stays. */
    private static void manifest(Map<String, byte[]> out) throws IOException {
        byte[] data = out.get("META-INF/MANIFEST.MF");
        Manifest m = data == null ? new Manifest() : org.kylebeep.legacyconnector.loader.LenientManifest.read(data);
        Attributes a = m.getMainAttributes();
        a.putIfAbsent(Attributes.Name.MANIFEST_VERSION, "1.0");
        for (String key : new String[] {"FMLModType", "Fabric-Mapping-Namespace", "MixinConfigs"}) a.remove(new Attributes.Name(key));
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        m.write(b);
        out.put("META-INF/MANIFEST.MF", b.toByteArray());
    }

    private static LegacyJar legacyJar(Unit u) {
        LegacyJar jar = new LegacyJar(u.named);
        jar.version = LegacyVersion.V1_20_1;
        jar.fabric = true;
        if (u.source.version != LegacyVersion.V1_20_1) jar.sourceVersion = u.source.version;
        LegacyModDecl mod = new LegacyModDecl();
        mod.legacyId = u.meta == null ? u.file.replaceAll("[^A-Za-z0-9]+", "_").toLowerCase(java.util.Locale.ROOT) : u.meta.id().replace('-', '_');
        mod.name = u.meta == null ? u.file : u.meta.name();
        mod.version = u.meta == null ? "" : u.meta.version();
        jar.mods.add(mod);
        return jar;
    }

    /** A module of Fabric API itself nested in a mod: its classes sit in Fabric API's packages (a library that only calls itself fabric-... does not). */
    private static boolean fabricApiModule(Set<String> entries) {
        List<String> classes = entries.stream().filter(n -> n.endsWith(".class") && !n.startsWith("META-INF/")).toList();
        return !classes.isEmpty() && classes.stream().allMatch(n -> n.startsWith("net/fabricmc/fabric/"));
    }

    private static boolean signature(String name) {
        return name.startsWith("META-INF/") && (name.endsWith(".SF") || name.endsWith(".RSA") || name.endsWith(".DSA") || name.endsWith(".EC"));
    }

    private static JsonObject json(byte[] data) {
        if (data == null) return null;
        try {
            return JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (RuntimeException e) {
            return null;
        }
    }

    static Map<String, byte[]> read(byte[] jar) throws IOException {
        return read(jar, new ArchiveBudget(MAX_ENTRY, MAX_JAR));
    }

    /** The files of a jar; an entry whose name leads out of it is left out. */
    private static Map<String, byte[]> read(byte[] jar, ArchiveBudget budget) throws IOException {
        Map<String, byte[]> out = new LinkedHashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(jar))) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                if (!e.isDirectory() && ArchivePaths.staysInside(e.getName())) out.put(e.getName(), budget.read(in));
            }
        }
        return out;
    }

    static byte[] zip(Map<String, byte[]> entries) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream out = new ZipOutputStream(bytes)) {
            // the manifest first, where JarInputStream looks for it
            byte[] manifest = entries.get("META-INF/MANIFEST.MF");
            if (manifest != null) put(out, "META-INF/MANIFEST.MF", manifest);
            for (var e : entries.entrySet()) if (!e.getKey().equals("META-INF/MANIFEST.MF")) put(out, e.getKey(), e.getValue());
        }
        return bytes.toByteArray();
    }

    private static void put(ZipOutputStream out, String name, byte[] data) throws IOException {
        ZipEntry e = new ZipEntry(name);
        e.setTime(0);
        out.putNextEntry(e);
        out.write(data);
        out.closeEntry();
    }
}
