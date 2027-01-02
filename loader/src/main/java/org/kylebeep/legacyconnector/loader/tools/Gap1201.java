package org.kylebeep.legacyconnector.loader.tools;

import org.kylebeep.legacyconnector.loader.LoaderFlags;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.MultiANewArrayInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * Milestone 0 of 1.20.1 support: the gap report. Takes Forge 1.20.1 mod jars (SRG-named), renames what the layer would rename
 * (SRG ids to Mojang names, Forge packages to NeoForge) and checks every class, method and field reference against the real
 * Minecraft 1.21.1 + NeoForge jars, the JDK, the other jars of the set and the libraries on the loader's class path. What is left is the
 * work list: symbols that exist in 1.20.1 and not in 1.21.1 (moved, renamed, removed or changed in signature).
 *
 * <p>usage: Gap1201 &lt;srg-table.tsv&gt; &lt;rename-tsv,rename-tsv&gt; &lt;target.jar[,target.jar]&gt; &lt;report.txt&gt; &lt;mod.jar&gt;...
 */
public final class Gap1201 {
    /** Structure of one class, from a target jar or a mod. */
    private static final class Cls {
        String name;
        String superName;
        String[] interfaces;
        final Set<String> methods = new HashSet<>();
        final Set<String> fields = new HashSet<>();
        /** The class's access flags (ACC_FINAL: no class may extend it). */
        int access;
        /** Its final methods a subclass could override ({@code name+desc}, with their access flags): overriding one fails to load. */
        final Map<String, Integer> finalMethods = new HashMap<>();

        /** Whether a link check sees no difference between the two copies. */
        boolean sameShape(Cls o) {
            return methods.equals(o.methods) && fields.equals(o.fields) && java.util.Objects.equals(superName, o.superName)
                    && java.util.Arrays.equals(interfaces, o.interfaces) && access == o.access && finalMethods.equals(o.finalMethods);
        }

        /** Access flags and final methods of a class read from bytes. */
        void finals(ClassNode n) {
            access = n.access;
            for (MethodNode m : n.methods) {
                if ((m.access & (org.objectweb.asm.Opcodes.ACC_FINAL | org.objectweb.asm.Opcodes.ACC_PRIVATE | org.objectweb.asm.Opcodes.ACC_STATIC))
                        == org.objectweb.asm.Opcodes.ACC_FINAL && !m.name.startsWith("<")) finalMethods.put(m.name + m.desc, m.access);
            }
        }
    }

    private final Map<String, Cls> target = new HashMap<>();
    private final Map<String, String> srg = new HashMap<>();
    private final Map<String, String> classRenames = new HashMap<>();
    private final Set<String> callRewrites = new HashSet<>();

    public static void main(String[] args) throws Exception {
        Gap1201 gap = new Gap1201();
        gap.loadSrg(Path.of(args[0]));
        // EXPERIMENTAL 1.19.2 scoping: a second table whose names win (SRG ids are stable across versions: an id still present in 1.20.1 gets its 1.20.1 name)
        if (LoaderFlags.GAP_SRG_OVERLAY.get() != null) gap.loadSrg(Path.of(LoaderFlags.GAP_SRG_OVERLAY.get()));
        for (String f : args[1].split(",")) gap.loadRenames(Path.of(f));
        // "@file": a list file (comma or line separated), for target lists longer than the Windows command line
        // (build.gradle appends the shim class directories after a comma: "@file,dir,dir")
        String targets = args[2];
        if (targets.startsWith("@")) {
            int comma = targets.indexOf(',');
            String rest = comma < 0 ? "" : "," + targets.substring(comma + 1);
            targets = Files.readString(Path.of(targets.substring(1, comma < 0 ? targets.length() : comma))).replace("\r", "").replace('\n', ',') + rest;
        }
        List<Path> mods = new ArrayList<>();
        for (int i = 4; i < args.length; i++) {
            if (args[i].startsWith("@")) { // "@file": one jar path per line (a pack of hundreds of jars does not fit the Windows command line)
                for (String l : Files.readAllLines(Path.of(args[i].substring(1)))) if (!l.isBlank()) mods.add(Path.of(l.trim()));
            } else mods.add(Path.of(args[i]));
        }
        surveyedMods = List.copyOf(mods);
        gap.loadTargets(targets);
        gap.run(mods, Path.of(args[3]));
    }

    /** Indexes what the jars are checked against: the comma separated {@code targets} and what the game has besides them. */
    void loadTargets(String targets) throws IOException {
        // what the game has besides the targets, found by itself: its runtime libraries (FML, mergetool's Dist, NeoForge's libraries: -Dgap.runtimeClasspath,
        // a list file the build writes) and the native mods installed beside the set (JEI, Jade...: their API is what the mods call)
        // the jars beside the set come first: of a library both provide, the pack's copy is the one the game loads (the bundled legacy libraries, such
        // as Forge 1.7.10's Scala 2.11, are handed to FML only when nothing in the pack provides the library: ScalableCatsForce's Scala 2.13 wins)
        List<String> present = new ArrayList<>();
        for (Path n : nativeJarsBesideTheSet()) present.add(n.toString());
        int nativeJars = present.size();
        String runtime = LoaderFlags.GAP_RUNTIME_CLASSPATH.get();
        if (runtime != null && Files.isRegularFile(Path.of(runtime))) {
            for (String l : Files.readAllLines(Path.of(runtime))) if (!l.isBlank() && l.trim().endsWith(".jar")) present.add(l.trim());
        }
        // a library the target list names in another version than the game's runtime classpath (the newest one in a shared Gradle cache, a
        // 6.0 alpha of jopt-simple where 1.21.1 ships 5.0.4) is left out: indexed first, it would win over the version the game loads
        targets = withoutOtherVersions(targets, present);
        if (!present.isEmpty()) {
            targets = targets + "," + String.join(",", present);
            System.out.println("indexed as present: " + (present.size() - nativeJars) + " runtime librar(ies), " + nativeJars + " native mod jar(s) beside the set");
        }
        nestedMode = 1;
        for (String j : targets.split(",")) if (!j.isBlank()) index(Path.of(j.trim()), target);
        // jar-in-jar libraries last: a mod carrying an old copy of a library must not shadow the library jar the pack installs
        nestedMode = 2;
        for (String j : targets.split(",")) if (!j.isBlank()) index(Path.of(j.trim()), target);
        nestedMode = 0;
        // FML among the targets (its loader jar): its package is indexed, so a reference to an FML class it lacks (a Forge 36 class renamed there) is a gap
        fmlIndexed = target.containsKey("net/neoforged/fml/ModList");
        // the layer's own classes, for the audit: a reflected field of a class the layer stands in for is a real field of the stand-in
        Map<String, Set<String>> layerFields = new HashMap<>();
        for (Cls c : target.values()) {
            if (!c.name.startsWith("org/kylebeep/legacyconnector/")) continue;
            Set<String> names = new HashSet<>();
            for (String f : c.fields) names.add(f.substring(0, f.indexOf(':')));
            layerFields.put(c.name, names);
        }
        org.kylebeep.legacyconnector.loader.transform.Audit1201.layerFields(layerFields);
        // the native mod jars among the targets are what the game's NativeClasses1201 reads for hierarchy-dependent rewrites (a mod class extending a library class)
        {
            List<Path> nativeMods = new ArrayList<>(), plain = new ArrayList<>();
            for (String j : targets.split(",")) {
                if (j.isBlank() || !j.trim().endsWith(".jar") || Path.of(j.trim()).getFileName().toString().startsWith("neoforge-")) continue;
                (isNeoForgeJar(Path.of(j.trim())) || isLanguageProvider(Path.of(j.trim())) ? nativeMods : plain).add(Path.of(j.trim()));
            }
            org.kylebeep.legacyconnector.loader.transform.NativeClasses1201.setJars(nativeMods);
            org.kylebeep.legacyconnector.loader.transform.NativeClasses1201.setPlainJars(plain);
            targetNativeMods = List.copyOf(nativeMods);
        }
    }

    private void loadSrg(Path p) throws IOException {
        try (Stream<String> lines = Files.lines(p)) {
            lines.forEach(l -> {
                int t = l.indexOf('\t');
                if (t > 0) srg.put(l.substring(0, t), l.substring(t + 1));
            });
        }
    }

    private void loadRenames(Path p) throws IOException {
        try (Stream<String> lines = Files.lines(p)) {
            lines.filter(l -> !l.startsWith("#")).forEach(l -> {
                String[] a = l.strip().split("\t");
                if (a.length != 2) return;
                // call rewrites (owner.name(desc): helper) are redirected by the translator: not a gap
                if (a[0].indexOf('(') > 0) callRewrites.add(a[0]);
                else classRenames.put(a[0], a[1]);
            });
        }
    }

    /**
     * The comma-separated {@code targets} without the Maven artifacts (a Gradle cache path {@code .../files-2.1/group/name/version/hash/file.jar})
     * that {@code present} holds in another version.
     */
    static String withoutOtherVersions(String targets, List<String> present) {
        Map<String, String> versions = new HashMap<>();
        for (String p : present) {
            String[] c = mavenCoordinates(p);
            if (c != null) versions.put(c[0], c[1]);
        }
        if (versions.isEmpty()) return targets;
        List<String> kept = new ArrayList<>();
        for (String t : targets.split(",")) {
            String[] c = mavenCoordinates(t.trim());
            if (c != null && versions.containsKey(c[0]) && !versions.get(c[0]).equals(c[1])) {
                System.out.println("target library left out for the game's version " + versions.get(c[0]) + ": " + c[0] + " " + c[1]);
                continue;
            }
            kept.add(t);
        }
        return String.join(",", kept);
    }

    /** {"group:name", version} of a jar in a Gradle module cache, else null. */
    static String[] mavenCoordinates(String path) {
        String[] parts = path.replace('\\', '/').split("/");
        for (int i = 0; i + 4 < parts.length; i++) {
            if (parts[i].equals("files-2.1")) return new String[] {parts[i + 1] + ":" + parts[i + 2], parts[i + 3]};
        }
        return null;
    }

    /** The target jars are indexed twice: first without, then only their jar-in-jar libraries. */
    private static int nestedMode;   // 0 everything, 1 without jar-in-jar, 2 only jar-in-jar
    /** Indexing the surveyed set (not the targets): a nested library its installed native build replaces is left out, as the game does. */
    private static boolean indexingSet;

    private static void index(Path jar, Map<String, Cls> into) throws IOException {
        if (Files.isDirectory(jar)) {
            if (nestedMode == 2) return;
            // compiled facade classes (legacyconnector/v1_20_1/...): the Forge API the layer provides itself
            try (Stream<Path> files = Files.walk(jar)) {
                for (Path f : files.filter(x -> x.toString().endsWith(".class")).toList()) {
                    String rel = jar.relativize(f).toString().replace((char) 92, '/');
                    // the facades, and every layer class the translated jars may call: all of org/kylebeep/legacyconnector ships in the runtime
                    // (v1_20_1, every forward stage's version package, and the version-independent helpers such as compat/jdk/JdkCompat)
                    if (!rel.startsWith("legacyconnector/v1_20_1/") && !rel.startsWith("org/kylebeep/legacyconnector/") && !inStagePackage(rel)) continue;
                    ClassNode n = new ClassNode();
                    new ClassReader(Files.readAllBytes(f)).accept(n, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                    Cls c = new Cls();
                    c.name = n.name;
                    c.superName = n.superName;
                    c.interfaces = n.interfaces.toArray(new String[0]);
                    n.methods.forEach(m -> c.methods.add(m.name + m.desc));
                    n.fields.forEach(fl -> c.fields.add(fl.name + ":" + fl.desc));
                    c.finals(n);
                    into.putIfAbsent(n.name, c);
                    recordMixin(n);
                }
            }
            return;
        }
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (var en = zip.entries(); en.hasMoreElements(); ) {
                ZipEntry e = en.nextElement();
                // jar-in-jar libraries (Create 1.21.1 carries Registrate, Flywheel, Ponder; mods carry Mixin extras...) are part of the mod at run time
                boolean nestedJar = org.kylebeep.legacyconnector.loader.transform.NestedCopies1201.nestedJarPath(e.getName());
                if (nestedMode == 1 && nestedJar) continue;
                if (nestedMode == 2 && !nestedJar) continue;
                if (nestedJar) {
                    byte[] nestedBytes = zip.getInputStream(e).readAllBytes();
                    // a library with a native 1.21.1 build that a mod carries as jar-in-jar (Ars Nouveau's GeckoLib 4.4.4): the game takes the native, newer one
                    // (the 1.21.1 target jars keep theirs: Create 6 carries Ponder and Catnip, which is the native build)
                    if (indexingSet && !LoaderFlags.GAP_KEEP_NATIVE_LIBS.on() && nestedIsNativeLibrary(nestedBytes)) continue;
                    // several mods carry one library in different versions: jar-in-jar loads only the newest (META-INF/jarjar/metadata.json)
                    if (indexingSet && nestedListed.contains(jar + "!" + e.getName()) && !nestedChosen.contains(jar + "!" + e.getName())) continue;
                    try (java.util.zip.ZipInputStream nested = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(nestedBytes))) {
                        for (ZipEntry ne; (ne = nested.getNextEntry()) != null; ) {
                            if (!ne.getName().endsWith(".class") || ne.getName().startsWith("META-INF/versions/")) continue;
                            try {
                                ClassNode n = new ClassNode();
                                new ClassReader(nested.readAllBytes()).accept(n, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                                Cls c = new Cls();
                                c.name = n.name;
                                c.superName = n.superName;
                                c.interfaces = n.interfaces.toArray(new String[0]);
                                n.methods.forEach(m -> c.methods.add(m.name + m.desc));
                                n.fields.forEach(f -> c.fields.add(f.name + ":" + f.desc));
                                c.finals(n);
                                into.putIfAbsent(n.name, c);
                                recordMixin(n);
                            } catch (RuntimeException ignored) {
                                // unreadable entry
                            }
                        }
                    } catch (IOException ignored) {
                        // unreadable nested jar
                    }
                    continue;
                }
                if (!e.getName().endsWith(".class") || e.getName().startsWith("META-INF/versions/")) continue;
                try {
                    ClassNode n = new ClassNode();
                    new ClassReader(zip.getInputStream(e).readAllBytes()).accept(n, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                    Cls c = new Cls();
                    c.name = n.name;
                    c.superName = n.superName;
                    c.interfaces = n.interfaces.toArray(new String[0]);
                    n.methods.forEach(m -> c.methods.add(m.name + m.desc));
                    n.fields.forEach(f -> c.fields.add(f.name + ":" + f.desc));
                    c.finals(n);
                    into.putIfAbsent(n.name, c);
                    recordMixin(n);
                } catch (RuntimeException | IOException ignored) {
                    // unreadable entry
                }
            }
        }
    }

    private Cls jdk(String name) {
        if (!(name.startsWith("java/") || name.startsWith("javax/") || name.startsWith("org/w3c/") || name.startsWith("org/xml/") || name.startsWith("jdk/") || name.startsWith("sun/") || name.startsWith("com/sun/"))) return null;
        try {
            Class<?> k = Class.forName(name.replace('/', '.'), false, ClassLoader.getPlatformClassLoader());
            Cls c = new Cls();
            c.name = name;
            c.superName = k.getSuperclass() == null ? null : k.getSuperclass().getName().replace('.', '/');
            c.interfaces = java.util.Arrays.stream(k.getInterfaces()).map(i -> i.getName().replace('.', '/')).toArray(String[]::new);
            for (var m : k.getDeclaredMethods()) c.methods.add(m.getName() + Type.getMethodDescriptor(m));
            for (var m : k.getDeclaredConstructors()) c.methods.add("<init>" + Type.getConstructorDescriptor(m));
            for (var f : k.getDeclaredFields()) c.fields.add(f.getName() + ":" + Type.getDescriptor(f.getType()));
            c.access = k.getModifiers() & java.lang.reflect.Modifier.FINAL;
            for (var m : k.getDeclaredMethods()) {
                int mod = m.getModifiers();
                if (java.lang.reflect.Modifier.isFinal(mod) && !java.lang.reflect.Modifier.isPrivate(mod) && !java.lang.reflect.Modifier.isStatic(mod))
                    c.finalMethods.put(m.getName() + Type.getMethodDescriptor(m), mod);
            }
            return c;
        } catch (ClassNotFoundException | LinkageError e) {
            return null;
        }
    }

    // ---- renaming -------------------------------------------------------------------------------------------------------------

    private static final boolean TRANSLATED = LoaderFlags.GAP_TRANSLATE.on();

    private String cls(String name) {
        if (name == null) return null;
        if (name.startsWith("[")) return desc(name);
        if (name.startsWith("net/minecraftforge/") || name.startsWith("cpw/")) {
            String facade = "legacyconnector/v1_20_1/" + name;
            if (target.containsKey(facade)) return facade;
        }
        // a translated jar already carries the final names: a class that exists in 1.21.1 under this very name is that class, not a legacy name to rename
        // (the layer's own migration helpers take the real ModelResourceLocation although the mod-facing name is the LegacyModelResourceLocation stand-in)
        if (TRANSLATED && target.containsKey(name)) return name;
        String r = classRenames.get(name);
        if (r != null) return r;
        int dollar = name.indexOf('$');
        if (dollar > 0) {
            String outer = classRenames.get(name.substring(0, dollar));
            if (outer != null) return outer + name.substring(dollar);
        }
        // the Forge to NeoForge package move for what the tables do not list
        for (String[] move : new String[][] {{"net/minecraftforge/fml/", "net/neoforged/fml/"}, {"net/minecraftforge/eventbus/", "net/neoforged/bus/"},
                {"net/minecraftforge/api/", "net/neoforged/api/"}, {"net/minecraftforge/forgespi/", "net/neoforged/neoforgespi/"},
                {"net/minecraftforge/", "net/neoforged/neoforge/"}}) {
            if (!name.startsWith(move[0])) continue;
            String moved = move[1] + name.substring(move[0].length());
            if (target.containsKey(moved)) return moved;
            break;
        }
        return name;
    }

    private String desc(String d) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < d.length(); i++) {
            char ch = d.charAt(i);
            if (ch == 'L') {
                int end = d.indexOf(';', i);
                sb.append('L').append(cls(d.substring(i + 1, end))).append(';');
                i = end;
            } else sb.append(ch);
        }
        return sb.toString();
    }

    private String member(String name) {
        String m = srg.get(name);
        return m == null ? name : m;
    }

    // ---- checking -------------------------------------------------------------------------------------------------------------

    /**
     * The game's libraries and Java itself: the game loads its own copy whatever a jar of the set ships under that name (a shaded old Gson in one mod
     * made every other mod's JsonParser.parseString look missing; one class written as java/lang/Object took Object's methods from 72 mods).
     */
    private static final List<String> GAME_FIRST = List.of("com/google/gson/", "org/slf4j/");

    private Cls find(String name, Map<String, Cls> own) {
        Cls c = name.startsWith("java/") ? jdk(name) : GAME_FIRST.stream().anyMatch(name::startsWith) ? target.get(name) : null;
        if (c == null) c = own.get(name);
        if (c == null) c = target.get(name);
        return c != null ? c : jdk(name);
    }

    private boolean hasMember(String owner, String key, boolean method, Map<String, Cls> own, Set<String> seen) {
        if (owner == null || !seen.add(owner)) return false;
        Cls c = find(owner, own);
        if (c == null) return false;
        if ((method ? c.methods : c.fields).contains(key)) return true;
        if (hasMember(c.superName, key, method, own, seen)) return true;
        if (c.interfaces != null) for (String i : c.interfaces) if (hasMember(i, key, method, own, seen)) return true;
        return method && owner.equals(c.name) && c.superName == null && hasMember("java/lang/Object", key, true, own, seen);
    }

    private long totalForge;
    private long mixinTotal;

    /** A symbol of the Forge/NeoForge API (not of Minecraft or a third-party mod). */
    private static boolean forgeSymbol(String s) {
        return s.startsWith("net/minecraftforge/") || s.startsWith("net/neoforged/") || s.startsWith("cpw/") || s.startsWith("legacyconnector/v1_20_1/")
                || s.contains("Lnet/minecraftforge/") || s.contains("Lcpw/");
    }

    /** Offline report of a translated run: the symbols the soft link replaced by stand-ins, per original jar (still unresolved references of the mod: kind "soft" in the detail file). */
    private static final Map<String, Set<String>> SOFT = java.util.Collections.synchronizedMap(new TreeMap<>());
    /** The part of {@link #SOFT} inside mixin handler bodies (soft-linked since issue 302) and the references still unresolved inside mixin classes, per original jar. */
    /** Per translated jar: the methods ({@code class.name(desc)}, {@code class.<class>}) that refer to each soft-linked symbol (SoftLink1201's sites). */
    private static final Map<String, Map<String, Set<String>>> SOFT_SITES = java.util.Collections.synchronizedMap(new TreeMap<>());
    /** Offline report of a translated run: the game members each jar uses that are not open to it ({@link AccessCheck}). */
    private static final Map<String, Set<String>> ACCESS = java.util.Collections.synchronizedMap(new TreeMap<>());

    /** A translated jar waiting for its access check: the access transformers of the whole set have to be written first. */
    private static final java.util.Queue<Path[]> ACCESS_PENDING = new java.util.concurrent.ConcurrentLinkedQueue<>();

    /**
     * The game applies every jar's access transformer to the game, not only to the jar that carries it: a member a dependency opens is open to
     * its users. So each jar is judged with the transformers of all the jars translated with it.
     */
    private static void accessChecks(List<Path> translatedSet, Map<String, org.kylebeep.legacyconnector.loader.shim.ClassInfo> peers) {
        for (Path[] pair; (pair = ACCESS_PENDING.poll()) != null; ) accessCheck(pair[0], pair[1], translatedSet, peers);
    }

    static void accessCheck(Path original, Path translated, List<Path> translatedSet, Map<String, org.kylebeep.legacyconnector.loader.shim.ClassInfo> peers) {
        try {
            var access = new AccessCheck(AccessCheck.classpath(Gap1201.class.getClassLoader()), peers);
            Path layer = Path.of("src/main/resources/META-INF/accesstransformer.cfg");
            if (Files.isRegularFile(layer)) access.transformer(Files.readString(layer));
            access.transformersOf(translatedSet);
            var found = access.check(translated);
            if (!found.isEmpty()) ACCESS.put(original.getFileName().toString(), new java.util.TreeSet<>(found.keySet()));
        } catch (IOException | RuntimeException e) {
            System.out.println("access check failed for " + original.getFileName() + ": " + e);
        }
    }

    private static final Map<String, Set<String>> SOFT_MIXIN = java.util.Collections.synchronizedMap(new TreeMap<>());
    /** A mixin class's targets and the members it adds to them: its methods and fields that are not {@code @Shadow}, and its interfaces. */
    record MixinAdds(List<String> targets, List<String> methods, List<String> fields, List<String> interfaces) {}

    /** Mixins of every indexed jar (the set, the natives): what they merge into their targets at run time. */
    static final Map<String, MixinAdds> MIXIN_ADDS = new java.util.concurrent.ConcurrentHashMap<>();

    static void recordMixin(ClassNode n) {
        List<String> targets = mixinTargets(n);
        if (targets.isEmpty()) return;
        List<String> methods = new ArrayList<>(), fields = new ArrayList<>();
        for (var m : n.methods) if (!m.name.startsWith("<") && !annotated(m.visibleAnnotations, m.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/Shadow;")) methods.add(m.name + m.desc);
        for (var f : n.fields) if (!annotated(f.visibleAnnotations, f.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/Shadow;")) fields.add(f.name + ":" + f.desc);
        MIXIN_ADDS.putIfAbsent(n.name, new MixinAdds(targets, methods, fields, List.copyOf(n.interfaces)));
    }

    /** The classes a mixin targets: {@code @Mixin(value = X.class)} and {@code @Mixin(targets = "x.Y")}; empty for a class that is no mixin. */
    static List<String> mixinTargets(ClassNode n) {
        List<String> out = new ArrayList<>();
        for (var list : java.util.Arrays.asList(n.invisibleAnnotations, n.visibleAnnotations)) {
            if (list == null) continue;
            for (var a : list) {
                if (!"Lorg/spongepowered/asm/mixin/Mixin;".equals(a.desc) || a.values == null) continue;
                for (int i = 0; i + 1 < a.values.size(); i += 2) {
                    Object v = a.values.get(i + 1);
                    if (!(v instanceof List<?> l)) continue;
                    for (Object o : l) {
                        if (o instanceof Type t) out.add(t.getInternalName());
                        else if (o instanceof String str && "targets".equals(a.values.get(i))) out.add(str.replace('.', '/'));
                    }
                }
            }
        }
        return out;
    }

    /** A mixin whose every target is a data generator ({@code isGenerator}): it applies only in data generation. False for a class that is no mixin. */
    static boolean datagenMixin(ClassNode n, java.util.function.Predicate<String> isGenerator) {
        List<String> targets = mixinTargets(n);
        return !targets.isEmpty() && targets.stream().allMatch(isGenerator);
    }

    private static boolean annotated(List<org.objectweb.asm.tree.AnnotationNode> a, List<org.objectweb.asm.tree.AnnotationNode> b, String desc) {
        for (var list : java.util.Arrays.asList(a, b)) if (list != null) for (var x : list) if (desc.equals(x.desc)) return true;
        return false;
    }

    /** Merges what the indexed mixins add into their targets, as the game does when it applies them (KubeJS's kjs$ methods on Block...). */
    private int applyMixinAdds(Map<String, Cls> own) {
        int merged = 0;
        for (MixinAdds m : MIXIN_ADDS.values()) {
            for (String t : m.targets()) {
                Cls c = find(cls(t), own);
                if (c == null || c.name == null) continue;
                for (String x : m.methods()) c.methods.add(x);
                for (String x : m.fields()) c.fields.add(x);
                if (!m.interfaces().isEmpty()) {
                    Set<String> all = new java.util.LinkedHashSet<>(c.interfaces == null ? List.of() : List.of(c.interfaces));
                    for (String i : m.interfaces()) all.add(cls(i));
                    c.interfaces = all.toArray(new String[0]);
                }
                merged++;
            }
        }
        return merged;
    }

    private static boolean isMixin(ClassNode n) {
        for (var list : java.util.List.of(n.invisibleAnnotations == null ? java.util.List.<org.objectweb.asm.tree.AnnotationNode>of() : n.invisibleAnnotations,
                n.visibleAnnotations == null ? java.util.List.<org.objectweb.asm.tree.AnnotationNode>of() : n.visibleAnnotations))
            for (var a : list) if ("Lorg/spongepowered/asm/mixin/Mixin;".equals(a.desc)) return true;
        return false;
    }

    private final Map<String, Set<String>> missingClasses = new TreeMap<>();
    private final Map<String, Set<String>> missingMethods = new TreeMap<>();
    /** Unresolved references made from data generators ("kind symbol" -> jars): code that never runs in a pack, listed apart. */
    private final Map<String, Set<String>> datagenOnly = new TreeMap<>();
    private final Map<String, Set<String>> missingFields = new TreeMap<>();


    static boolean nestedIsNativeLibrary(byte[] jar) {
        try (java.util.zip.ZipInputStream in = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(jar))) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                if (!e.getName().equals("META-INF/mods.toml") && !e.getName().equals("META-INF/neoforge.mods.toml")) continue;
                Set<String> declared = declaredModIds(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
                // replaced only when the game would replace it: a library of the table whose native build is installed beside the set (as nativeReplaced);
                // a nested Ponder or Flywheel with no native beside it is loaded from the jar, so its classes are present
                Set<String> installed = nativeModIds();
                boolean any = false;
                for (String id : declared) {
                    if (id.equals("forge") || id.equals("minecraft") || id.equals("neoforge")) continue;
                    any = true;
                    if (!org.kylebeep.legacyconnector.loader.NativeLibraries1201.table().containsKey(id)) return false;
                    if (installed != null && !installed.contains(id)) return false;
                }
                return any;
            }
        } catch (IOException | RuntimeException ignored) {
            // unreadable: a normal library
        }
        return false;
    }

    private static boolean isNativeLibrary(Path jar) {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (String name : new String[] {"META-INF/mods.toml", "META-INF/neoforge.mods.toml"}) {
                ZipEntry e = zip.getEntry(name);
                if (e == null) continue;
                String toml = new String(zip.getInputStream(e).readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                boolean any = false;
                for (String id : declaredModIds(toml)) {
                    if (id.equals("forge") || id.equals("minecraft") || id.equals("neoforge")) continue;
                    any = true;
                    if (!org.kylebeep.legacyconnector.loader.NativeLibraries1201.table().containsKey(id)) return false;
                }
                return any;
            }
        } catch (IOException | RuntimeException e) {
            // unreadable: treated as a normal mod
        }
        return false;
    }

    /** The native mod jars among the targets (what the game has installed beside the legacy set), and the surveyed jars: set by {@link #main}. */
    static List<Path> targetNativeMods = List.of();
    static List<Path> surveyedMods = List.of();

    private static Set<String> nativeModIds;
    private static String nativeModsSpec;

    private static final java.util.regex.Pattern VERSION_FOLDER = java.util.regex.Pattern.compile("b?\\d+\\.\\d+(\\.\\d+)?");

    /**
     * Mod ids of the native 1.21.1 mods installed beside the set, or null when nothing says (every library of the table is then assumed replaced, the
     * old default). {@code -Dgap.nativeMods} (jars or folders) names them; without it they are found as the game finds them: the native mod jars among
     * the targets, the jars of the parent folder when the surveyed jars sit in a version folder ({@code mods/1.20.1/}: natives are in {@code mods/}),
     * and native jars ({@code neoforge.mods.toml}) among the surveyed jars.
     */
    static Set<String> nativeModIds() {
        String spec = LoaderFlags.GAP_NATIVE_MODS.get();
        String key = spec != null ? spec : "auto:" + targetNativeMods + surveyedMods.size();
        if (nativeModIds != null && key.equals(nativeModsSpec)) return nativeModIds.isEmpty() && spec == null ? null : nativeModIds;
        List<Path> jars = new ArrayList<>(targetNativeMods);
        jars.addAll(nativeJarsBesideTheSet());
        Set<String> ids = new TreeSet<>();
        for (Path j : jars) if (isNeoForgeJar(j)) ids.addAll(tomlModIds(j));
        ids.removeAll(Set.of("forge", "minecraft", "neoforge"));
        nativeModIds = Set.copyOf(ids);
        nativeModsSpec = key;
        System.out.println("native 1.21.1 mods beside the set: " + ids.size() + (spec != null ? " (gap.nativeMods)" : ids.isEmpty() ? " (none found: every library of the table is assumed replaced)" : " (found beside the set)"));
        return ids.isEmpty() && spec == null ? null : nativeModIds;
    }

    /**
     * The folder the natives sit in for a folder of legacy jars laid out like a game's mods folder: {@code mods/1.20.1/} -> {@code mods/};
     * {@code X/mods-1.19.2/} -> {@code X/mods/} when it exists, else {@code X/}. Null for any other folder.
     */
    static Path nativeFolderOf(Path dir) {
        if (dir == null || dir.getFileName() == null || dir.getParent() == null) return null;
        String name = dir.getFileName().toString();
        if (VERSION_FOLDER.matcher(name).matches()) return dir.getParent();
        if (name.startsWith("mods-") && VERSION_FOLDER.matcher(name.substring(5)).matches()) {
            Path mods = dir.getParent().resolve("mods");
            return Files.isDirectory(mods) ? mods : dir.getParent();
        }
        return null;
    }

    /**
     * The native 1.21.1 mod jars beside the surveyed set: {@code -Dgap.nativeMods} when given, otherwise the jars of the parent folder when the surveyed jars
     * sit in a version folder ({@code mods/1.20.1/}, or {@code mods-1.19.2/} beside {@code mods/}: {@link #nativeFolderOf}) and native jars among the surveyed
     * ones. Only jars with {@code neoforge.mods.toml}.
     */
    static List<Path> nativeJarsBesideTheSet() {
        List<Path> jars = new ArrayList<>();
        String spec = LoaderFlags.GAP_NATIVE_MODS.get();
        if (spec != null) {
            for (String part : spec.split(",")) if (!part.isBlank()) addJars(Path.of(part.trim()), jars);
        } else {
            Set<Path> parents = new java.util.LinkedHashSet<>();
            for (Path m : surveyedMods) {
                Path dir = m.toAbsolutePath().getParent();
                Path natives = nativeFolderOf(dir);
                if (natives != null) parents.add(natives);
                if (isNeoForgeJar(m)) jars.add(m);
            }
            for (Path p : parents) addJars(p, jars);
        }
        jars.removeIf(j -> !isNativeJar(j));
        // a jar that only wraps its mod: the mod's classes are in the jar it carries
        return org.kylebeep.legacyconnector.loader.CarriedMods.real(jars, Path.of("build", "carried-mods"));
    }

    private static void addJars(Path p, List<Path> jars) {
        if (Files.isDirectory(p)) {
            try (var s = Files.list(p)) {
                s.filter(f -> f.getFileName().toString().endsWith(".jar")).sorted().forEach(jars::add);
            } catch (IOException e) {
                System.out.println("cannot list " + p + ": " + e);
            }
        } else jars.add(p);
    }

    /** A native NeoForge mod jar ({@code META-INF/neoforge.mods.toml}). */
    /**
     * A 1.21.1 jar the game loads beside the set: a NeoForge mod ({@code neoforge.mods.toml}), or a library jar that declares an {@code FMLModType} in its
     * manifest and carries no Forge {@code mods.toml} (ScalableCatsForce's Scala, Kotlin for Forge's runtime: no mod, yet their classes are there).
     */
    static boolean isNativeJar(Path jar) {
        if (isNeoForgeJar(jar)) return true;
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            if (zip.getEntry("META-INF/mods.toml") != null) return false;
            ZipEntry manifest = zip.getEntry("META-INF/MANIFEST.MF");
            if (manifest == null) return false;
            return new java.util.jar.Manifest(zip.getInputStream(manifest)).getMainAttributes().getValue("FMLModType") != null;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /** A NeoForge language provider that is a plain library jar (Scalable Cats Force: the Scala library itself): the game reads its classes like a native mod's. */
    private static boolean isLanguageProvider(Path jar) {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            return zip.getEntry("META-INF/services/net.neoforged.neoforgespi.language.IModLanguageLoader") != null;
        } catch (IOException e) {
            return false;
        }
    }

    static boolean isNeoForgeJar(Path jar) {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            return zip.getEntry("META-INF/neoforge.mods.toml") != null;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /**
     * The mod ids a mods.toml declares: the {@code modId} keys of its {@code [[mods]]} tables, not those of its {@code [[dependencies.x]]} tables. Read by the
     * loader's own reader ({@code ModsToml}), so the survey and the game agree ({@code [[mods]] #mandatory}: ModernFix's 1.18 build was missed here).
     */
    static Set<String> declaredModIds(String toml) {
        Set<String> ids = new TreeSet<>();
        for (String id : org.kylebeep.legacyconnector.loader.ModsToml.modIds(toml)) ids.add(id.toLowerCase(java.util.Locale.ROOT));
        return ids;
    }

    static Set<String> tomlModIds(Path jar) {
        Set<String> ids = new TreeSet<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (String name : new String[] {"META-INF/neoforge.mods.toml", "META-INF/mods.toml"}) {
                ZipEntry e = zip.getEntry(name);
                if (e == null) continue;
                ids.addAll(declaredModIds(new String(zip.getInputStream(e).readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)));
                break;
            }
        } catch (IOException | RuntimeException e) {
            // unreadable: declares nothing
        }
        return ids;
    }

    /** Nested jars named in their mod's {@code META-INF/jarjar/metadata.json} ("jar!entry"), and the ones jar-in-jar would load (newest per library). */
    static final Set<String> nestedListed = new HashSet<>(), nestedChosen = new HashSet<>();

    /** Picks, for each library several mods of the set carry as jar-in-jar, the newest version, as NeoForge's jar-in-jar does. */
    static void chooseNested(List<Path> mods) {
        nestedListed.clear();
        nestedChosen.clear();
        Map<String, String[]> best = new HashMap<>();   // group:artifact -> {version, jar!entry}
        for (Path m : mods) {
            if (nativeReplaced(m)) continue; // left out of the index with everything it nests: its copy must not be the one chosen for the other mods
            try (ZipFile zip = new ZipFile(m.toFile())) {
                ZipEntry meta = zip.getEntry("META-INF/jarjar/metadata.json");
                if (meta == null) continue;
                var root = com.google.gson.JsonParser.parseString(new String(zip.getInputStream(meta).readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                if (!root.has("jars")) continue;
                for (var el : root.getAsJsonArray("jars")) {
                    var o = el.getAsJsonObject();
                    if (!o.has("identifier") || !o.has("path")) continue;
                    var id = o.getAsJsonObject("identifier");
                    String key = (id.has("group") ? id.get("group").getAsString() : "") + ":" + (id.has("artifact") ? id.get("artifact").getAsString() : "");
                    String version = o.has("version") && o.getAsJsonObject("version").has("artifactVersion") ? o.getAsJsonObject("version").get("artifactVersion").getAsString() : "";
                    String where = m + "!" + o.get("path").getAsString();
                    nestedListed.add(where);
                    String[] prev = best.get(key);
                    if (prev == null || compareVersions(version, prev[0]) > 0) best.put(key, new String[] {version, where});
                }
            } catch (IOException | RuntimeException e) {
                // no readable metadata: its nested jars are all indexed
            }
        }
        for (String[] b : best.values()) nestedChosen.add(b[1]);
    }

    private static final java.util.regex.Pattern TOML_VERSION = java.util.regex.Pattern.compile("version\\s*=\\s*\"([^\"]+)\"");

    /**
     * Two jars of the set holding one mod id: the game loads only the one with the highest declared version (LegacyModLocator's duplicate rule), so the
     * survey leaves the older out too (two CC: Tweaked downloads: the older copy's classes would make the newer one's calls look missing).
     */
    static List<Path> dropOlderDuplicates(List<Path> mods) {
        Map<String, Path> best = new HashMap<>();
        Map<Path, String> version = new HashMap<>();
        for (Path m : mods) {
            String v = declaredVersion(m);
            version.put(m, v);
            for (String id : tomlModIds(m)) {
                if (id.equals("forge") || id.equals("minecraft") || id.equals("neoforge")) continue;
                Path prev = best.get(id);
                if (prev == null || compareVersions(v, version.get(prev)) > 0) best.put(id, m);
            }
        }
        List<Path> out = new ArrayList<>();
        for (Path m : mods) {
            Set<String> ids = tomlModIds(m);
            ids.removeAll(Set.of("forge", "minecraft", "neoforge"));
            String lost = ids.stream().filter(id -> best.get(id) != m).findFirst().orElse(null);
            // a jar is left out only when every mod it holds has a newer copy (a jar that alone holds a mod stays, as in the game)
            if (lost != null && ids.stream().allMatch(id -> best.get(id) != m)) {
                leftOut(m, "an older copy of the mod " + lost + " (" + best.get(lost).getFileName() + " is used)");
                System.out.println("left out (older copy of the mod " + lost + "): " + m.getFileName() + ", kept " + best.get(lost).getFileName());
                continue;
            }
            out.add(m);
        }
        return out;
    }

    /**
     * Engine and performance mods the layer never loads ({@code engine-mods.tsv}, matched by mod id as the loader matches them): a jar whose mods are all
     * such mods is left out and listed, so its references do not count as gaps.
     */
    /**
     * A jar the loader does not take as a legacy mod ({@code LegacyJarInspector.inspect} answers null: a modern build, or a language provider such as
     * Kotlin for Forge 4 beside its native 5) is not loaded from the legacy folder, as {@code CheckJar} reports ("not a legacy Forge mod"). Translated with
     * the set, its classes were peers the library tables then left alone (callers of Kotlin for Forge 4's delegate kept the old calls). An unreadable jar
     * stays: the survey reports it as it is.
     */
    static List<Path> dropNotLegacy(List<Path> mods) {
        List<Path> out = new ArrayList<>();
        for (Path m : mods) {
            try {
                if (org.kylebeep.legacyconnector.loader.LegacyJarInspector.inspect(m) == null) {
                    leftOut(m, "not a legacy Forge mod, the layer does not load it");
                    System.out.println("left out (not a legacy Forge mod, the game does not load it): " + m.getFileName());
                    continue;
                }
                if (org.kylebeep.legacyconnector.loader.ForgeLanguageProviders.isProvider(m)) {
                    // the locator claims a Forge language provider and loads none (NeoForge 1.21.1 has no such type); its native build serves the mods
                    leftOut(m, "a Forge language provider, whose 1.21.1 build serves the mods");
                    System.out.println("left out (Forge language provider, the game does not load it): " + m.getFileName());
                    continue;
                }
            } catch (IOException | RuntimeException e) {
                // unreadable: kept, the survey reports what it can
            }
            out.add(m);
        }
        return out;
    }

    private static final String LANGUAGE_SERVICE = "META-INF/services/net.minecraftforge.forgespi.language.IModLanguageProvider";

    /**
     * A left-out language provider jar (Scalable Cats Force) carries the language's library (scala/..., cats/...), which its native build brings for the
     * mods written in it: those classes count as present. The provider's own API does not (the top two folders of its service class: the native build may
     * have changed it), and a class something loaded already has stays that one. A provider that nests its parts (Kotlin for Forge) is not read.
     */
    private static void indexProviderLibraries(Path provider, Map<String, Cls> own, Set<String> host) {
        Set<String> providerRoots = new HashSet<>();
        Map<String, Cls> all = new HashMap<>();
        try (ZipFile zip = new ZipFile(provider.toFile())) {
            ZipEntry service = zip.getEntry(LANGUAGE_SERVICE);
            if (service == null) return;
            for (String line : new String(zip.getInputStream(service).readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\\R")) {
                String[] parts = line.replaceFirst("#.*", "").strip().split("\\.");
                if (parts.length > 2) providerRoots.add(parts[0] + "/" + parts[1] + "/");
            }
            if (providerRoots.isEmpty()) return;
            index(provider, all);
        } catch (IOException | RuntimeException e) {
            return; // unreadable: nothing known to be provided
        }
        all.forEach((name, c) -> {
            if (!host.contains(name) && providerRoots.stream().noneMatch(name::startsWith)) own.putIfAbsent(name, c);
        });
    }

    /** The class names {@link #indexProviderLibraries} counts as present beside the classes the game has: the tool's own test. */
    static Set<String> providerLibraryClasses(Path provider, Set<String> host) {
        Map<String, Cls> own = new HashMap<>();
        indexProviderLibraries(provider, own, host);
        return new TreeSet<>(own.keySet());
    }

    static List<Path> dropEngineMods(List<Path> mods) {
        var engine = org.kylebeep.legacyconnector.loader.LibraryBridges.engineMods();
        List<Path> out = new ArrayList<>();
        for (Path m : mods) {
            Set<String> ids = tomlModIds(m);
            ids.removeAll(Set.of("forge", "minecraft", "neoforge"));
            if (!ids.isEmpty() && engine.keySet().containsAll(ids)) {
                leftOut(m, "an engine mod the layer never loads");
                System.out.println("left out (engine mod, never loaded): " + m.getFileName() + " " + ids);
                continue;
            }
            out.add(m);
        }
        return out;
    }

    /**
     * A 1.20.1 jar whose every mod has a native 1.21.1 build in the game (beside the set, or a mod the layer itself requires, on the runtime class path:
     * TerraBlender) is left out by the loader (a mod: SideBySidePlanner.nativeWins; a library of the table: NativeLibraries1201, unless it is marked to run
     * side by side): the native build runs and the other mods link against it. The survey leaves it out too, so its own references to its 1.20.1 members do not count as gaps (TerraBlender's calls
     * of its own config methods, which the translator resolves against the native build). The mods that call it are still checked against the native build.
     */
    static List<Path> dropNativeWins(List<Path> mods) {
        Set<String> natives = new TreeSet<>();
        Set<String> beside = nativeModIds();
        if (beside != null) natives.addAll(beside);
        String runtime = LoaderFlags.GAP_RUNTIME_CLASSPATH.get();
        if (runtime != null && Files.isRegularFile(Path.of(runtime))) {
            try {
                for (String l : Files.readAllLines(Path.of(runtime))) {
                    Path j = Path.of(l.trim());
                    if (!l.isBlank() && l.trim().endsWith(".jar") && Files.isRegularFile(j) && isNeoForgeJar(j)) natives.addAll(tomlModIds(j));
                }
            } catch (IOException e) {
                // unreadable list: nothing more is known to be installed
            }
        }
        natives.removeAll(Set.of("forge", "minecraft", "neoforge"));
        if (natives.isEmpty()) return mods;
        List<Path> out = new ArrayList<>();
        for (Path m : mods) {
            Set<String> ids = tomlModIds(m);
            ids.removeAll(Set.of("forge", "minecraft", "neoforge"));
            // a library of the table is replaced by its native build too (NativeLibraries1201), unless it is marked to run beside it
            if (!isNeoForgeJar(m) && !ids.isEmpty() && natives.containsAll(ids) && ids.stream().noneMatch(id -> {
                var lib = org.kylebeep.legacyconnector.loader.NativeLibraries1201.table().get(id);
                return lib != null && lib.preferSideBySide();
            })) {
                leftOut(m, "its native 1.21.1 build is installed and runs instead");
                System.out.println("left out (its native 1.21.1 build is installed and runs instead): " + m.getFileName() + " " + ids);
                continue;
            }
            out.add(m);
        }
        return out;
    }

    /** The jar's declared version: the literal version of its mods.toml, else the version in its file name. */
    static String declaredVersion(Path jar) {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (String name : new String[] {"META-INF/neoforge.mods.toml", "META-INF/mods.toml"}) {
                ZipEntry e = zip.getEntry(name);
                if (e == null) continue;
                String text = new String(zip.getInputStream(e).readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                int mods = text.indexOf("[[mods]]");
                java.util.regex.Matcher m = TOML_VERSION.matcher(text);
                if (mods >= 0 && m.find(mods) && !m.group(1).contains("${")) return m.group(1);
                break;
            }
        } catch (IOException | RuntimeException e) {
            // unreadable: the file name decides
        }
        String file = jar.getFileName().toString().replaceFirst("\\.jar$", "");
        java.util.regex.Matcher last = java.util.regex.Pattern.compile("\\d+(\\.\\d+)+").matcher(file);
        String v = "";
        while (last.find()) v = last.group();   // the last version-like run (mod version after the Minecraft version)
        return v;
    }

    /** Compares two versions by their numeric parts (1.116.1 > 1.113.1, 1.3.10 > 1.3.9); a version with more parts wins a tie. */
    static int compareVersions(String a, String b) {
        String[] x = a.split("[^0-9]+"), y = b.split("[^0-9]+");
        for (int i = 0; i < Math.min(x.length, y.length); i++) {
            if (x[i].isEmpty() || y[i].isEmpty()) continue;
            int c = new java.math.BigInteger(x[i]).compareTo(new java.math.BigInteger(y[i]));
            if (c != 0) return c;
        }
        return Integer.compare(x.length, y.length);
    }

    /**
     * Whether a 1.20.1 library jar of the set is replaced by its native 1.21.1 build at run time (and so left out): only when that build is among the native
     * mods beside the set ({@link #nativeModIds}), as the game decides; when none are known every library of the table is assumed replaced (the old default);
     * {@code -Dgap.keepNativeLibs} keeps them all.
     */
    public static boolean nativeReplaced(Path m) {
        if (LoaderFlags.GAP_KEEP_NATIVE_LIBS.on() || !isNativeLibrary(m)) return false;
        Set<String> installed = nativeModIds();
        if (installed == null) return true;
        Set<String> ids = tomlModIds(m);
        ids.removeAll(Set.of("forge", "minecraft", "neoforge"));
        return !ids.isEmpty() && installed.containsAll(ids);
    }

    /** Package roots of the library jars the survey translates as the fallback ({@link org.kylebeep.legacyconnector.loader.NativeLibraries1201#fallbackRoots}). */
    static Set<String> fallbackRoots(List<Path> mods) {
        List<org.kylebeep.legacyconnector.loader.LegacyJar> kept = new ArrayList<>();
        for (Path m : mods) {
            if (nativeReplaced(m)) continue;
            try {
                var j = org.kylebeep.legacyconnector.loader.LegacyJarInspector.inspect(m);
                if (j != null) kept.add(j);
            } catch (IOException | RuntimeException e) {
                // not a legacy jar: no roots
            }
        }
        Set<String> installed = nativeModIds();
        return org.kylebeep.legacyconnector.loader.NativeLibraries1201.fallbackRoots(kept, installed == null ? Set.of() : installed);
    }

    /**
     * The conflicts a pack holding two of the jars would have in the packages both ship ({@code SplitPackageResolver.conflicts}): jar TAB other jar TAB
     * member, beside the report ({@code .conflicts.tsv}, read by tools/compat/probe.py). They do not change a jar's rating.
     */
    private static void sharedConflicts(List<Path> translated, List<Path> asWritten, Path file) throws IOException {
        Map<String, Set<String>> ids = new HashMap<>();
        for (Path m : asWritten) ids.put(m.getFileName().toString(), tomlModIds(m));
        Map<Path, Set<String>> idsOf = new HashMap<>();
        for (Path m : translated) idsOf.put(m, ids.getOrDefault(m.getFileName().toString(), Set.of()));
        try (PrintStream out = new PrintStream(Files.newOutputStream(file))) {
            for (var c : org.kylebeep.legacyconnector.loader.SplitPackageResolver.conflicts(translated.stream().filter(m -> !nativeReplaced(m)).toList(), idsOf)) {
                String jar = c.jar().getFileName().toString(), with = c.servedBy().getFileName().toString();
                System.out.println(CheckJar.conflictLine(jar, with, c.members()));
                c.members().forEach(x -> out.println(jar + "\t" + with + "\t" + x));
            }
        } catch (IOException | RuntimeException e) {
            System.out.println("Shared package check failed: " + e);
        }
    }

    /** One jar's classes over those of the whole set: a class two jars ship in two versions is read as the jar's own copy ({@link #indexSet}). */
    private static final class OwnFirst extends java.util.AbstractMap<String, Cls> {
        private final Map<String, Cls> mine, set;

        OwnFirst(Map<String, Cls> mine, Map<String, Cls> set) {
            this.mine = mine;
            this.set = set;
        }

        @Override
        public Cls get(Object name) {
            Cls c = mine.get(name);
            return c != null ? c : set.get(name);
        }

        @Override
        public boolean containsKey(Object name) {
            return mine.containsKey(name) || set.containsKey(name);
        }

        @Override
        public Set<Entry<String, Cls>> entrySet() {
            Map<String, Cls> all = new HashMap<>(set);
            all.putAll(mine);
            return all.entrySet();
        }
    }

    private static Map<String, Cls> ownFirst(Map<String, Cls> mine, Map<String, Cls> set) {
        return mine == null || mine.isEmpty() ? set : new OwnFirst(mine, set);
    }

    /**
     * Indexes the classes of one jar of the set into {@code set} (the first jar's copy serves the others) and returns those of its classes another jar
     * gave in another version: a jar links against its own copy, whichever jar of the download is read first (an older Jackson in one mod hid the
     * members another mod's newer copy has: 206 false gaps; a fork's classes were read as the original mod's).
     */
    private static Map<String, Cls> indexSet(Path jar, Map<String, Cls> set) throws IOException {
        Map<String, Cls> mine = new HashMap<>();
        index(jar, mine);
        Map<String, Cls> other = new HashMap<>();
        for (var e : mine.entrySet()) {
            Cls first = set.putIfAbsent(e.getKey(), e.getValue());
            if (first != null && !first.sameShape(e.getValue())) other.put(e.getKey(), e.getValue());
        }
        return other;
    }

    /** Test access: the members jar {@code of} sees on a class of a set (names with descriptors), as {@link #run} looks them up. */
    static boolean linksInSet(List<Path> jars, Path of, String owner, String method) throws IOException {
        Map<String, Cls> set = new HashMap<>();
        Map<String, Cls> own = null;
        for (Path j : jars) {
            Map<String, Cls> mine = indexSet(j, set);
            if (j.equals(of)) own = mine;
        }
        return new Gap1201().hasMember(owner, method, true, ownFirst(own, set), new HashSet<>());
    }

    private void run(List<Path> mods, Path report) throws IOException {
        mods = dropEngineMods(mods);
        mods = dropOlderDuplicates(mods);
        mods = dropNativeWins(mods);
        List<Path> providers = mods.stream().filter(org.kylebeep.legacyconnector.loader.ForgeLanguageProviders::isProvider).toList();
        mods = dropNotLegacy(mods);
        // the class headers of the jars as written: the translator empties data generators and drops their interfaces, so whether a class is one is read here
        originalSupers = classHeaders(mods);
        // who refers to the classes of the jars' data generation packages, read as written (the translator empties the generators that refer to them)
        DatagenReferrers referrers = datagenReferrers(mods);
        List<Path> asWritten = List.copyOf(mods);
        Path conflicts = report.resolveSibling(report.getFileName() + ".conflicts.tsv");
        if (LoaderFlags.GAP_TRANSLATE.on()) {
            mods = translated(mods);
            // the game merges translated jars, which all use the host's names whatever version they were written for
            sharedConflicts(mods, asWritten, conflicts);
        } else {
            // raw jars of two versions name the same member differently (func_/m_ ids): every shared package would read as a conflict no launch has
            Files.deleteIfExists(conflicts);
        }
        writeStatus(report);
        check(mods, asWritten, referrers, providers, Map.of(), Set.of(), report, "Gap report: Forge " + LoaderFlags.GAP_MC.get("1.20.1")
                + " jars against Minecraft 1.21.1 + NeoForge (SRG renamed, Forge packages renamed)\n");
    }

    /** Jars of the set without a link result, and why ({@code .status.tsv}, read by tools/compat/probe.py): without it a jar nobody checked looks like one that links. */
    private static final Map<String, String> STATUS = java.util.Collections.synchronizedMap(new TreeMap<>());

    private static void leftOut(Path jar, String why) {
        STATUS.put(jar.getFileName().toString(), "refused\t" + why);
    }

    private static void writeStatus(Path report) throws IOException {
        List<String> lines = new ArrayList<>();
        STATUS.forEach((jar, line) -> lines.add(jar + "\t" + line.replaceAll("[\r\n]+", " ")));
        Files.write(report.resolveSibling(report.getFileName() + ".status.tsv"), lines);
    }

    /**
     * Checks translated Fabric jars ({@link GapFabric}). {@code named}: the same code before the translation, in Mojang's names, which says what is data
     * generation. {@code nested}: per jar the jars inside it, whose code counts as the jar's, except that of
     * the {@code libraries} among them.
     */
    void checkFabric(List<Path> translated, List<Path> named, Map<Path, List<Path>> nested, Set<Path> libraries, Map<String, org.kylebeep.legacyconnector.loader.fabric.FabricSurvey.Stubs> stubs,
            Path report, String title) throws IOException {
        stubs.forEach((jar, s) -> {
            SOFT.put(jar, s.symbols());
            SOFT_SITES.put(jar, s.sites());
            SOFT_MIXIN.put(jar, s.mixinSymbols());
        });
        originalSupers = classHeaders(named);
        gamePackages = gamePackages(target.keySet());
        Files.deleteIfExists(report.resolveSibling(report.getFileName() + ".conflicts.tsv"));
        check(translated, named, datagenReferrers(named), List.of(), nested, libraries, report, title);
    }

    /**
     * Fabric jars only: the packages the game's modules and libraries hold. Sinytra Connector leaves a mod's classes in them out (split packages), so
     * a library a mod carries under its own name (Gson, Guava, SLF4J, Commons) is the game's at run time and the mod's copy is not read.
     */
    private Set<String> gamePackages = Set.of();

    static Set<String> gamePackages(Set<String> targetClasses) {
        Set<String> packages = new HashSet<>();
        for (String c : targetClasses) {
            if (c.startsWith("org/kylebeep/legacyconnector/") || c.startsWith("legacyconnector/")) continue;
            packages.add(packageOf(c));
        }
        return packages;
    }

    private void check(List<Path> mods, List<Path> asWritten, DatagenReferrers referrers, List<Path> providers, Map<Path, List<Path>> nested, Set<Path> libraries, Path report, String title)
            throws IOException {
        chooseNested(mods);
        Map<String, Cls> own = new HashMap<>();
        // per jar: its own versions of classes another jar of the set gave first
        Map<Path, Map<String, Cls>> versions = new HashMap<>();
        // the set's own jars first, their jar-in-jar copies after: a nested older copy of a library must not shadow the library jar of the set
        // (the game loads the top-level jar, or the newest nested copy, never an older nested one over it)
        indexingSet = true;
        for (int mode : new int[] {1, 2}) {
            nestedMode = mode;
            for (Path m : mods) {
                // a library with a native 1.21.1 build (libraries.tsv) is replaced by that build at run time: its 1.20.1 classes must not shadow the 1.21.1 ones
                if (nativeReplaced(m)) continue;
                if (mode == 2) index(m, own);
                else versions.put(m, indexSet(m, own));
            }
        }
        // jars inside a jar at any depth, given apart: they are the jar's own code, so their versions of a class are the jar's too
        nestedMode = 0;   // these are read whole: in mode 2 only what is nested inside them would be
        for (var e : nested.entrySet()) {
            for (Path inner : e.getValue()) for (var c : indexSet(inner, own).entrySet()) versions.computeIfAbsent(e.getKey(), k -> new HashMap<>()).putIfAbsent(c.getKey(), c.getValue());
        }
        indexingSet = false;
        own.keySet().removeIf(c -> gamePackages.contains(packageOf(c)));
        versions.values().forEach(v -> v.keySet().removeIf(c -> gamePackages.contains(packageOf(c))));
        for (Path p : providers) indexProviderLibraries(p, own, target.keySet());
        // the mods' own members must be renamed like the references to them (descriptors with moved classes, SRG names of overrides)
        List<Cls> indexed = new ArrayList<>(own.values());
        versions.values().forEach(v -> indexed.addAll(v.values()));
        for (Cls c : indexed) {
            Set<String> ms = new HashSet<>(), fs = new HashSet<>();
            for (String k : c.methods) {
                int at = k.lastIndexOf('(');
                try {
                    ms.add(member(k.substring(0, at)) + desc(k.substring(at)));
                } catch (RuntimeException ex) {
                    ms.add(k);
                }
            }
            for (String k : c.fields) {
                int at = k.indexOf(':');
                fs.add(member(k.substring(0, at)) + ":" + desc(k.substring(at + 1)));
            }
            c.methods.clear();
            c.methods.addAll(ms);
            c.fields.clear();
            c.fields.addAll(fs);
            if (c.superName != null) c.superName = cls(c.superName);
            if (c.interfaces != null) for (int i = 0; i < c.interfaces.length; i++) c.interfaces[i] = cls(c.interfaces[i]);
        }
        // package roots something present provides (Minecraft and NeoForge, the runtime libraries, native mods, the layer, the set's own jars): a reference
        // into a root nothing provides calls a mod or library that is not in this set; in the game that code runs only when the mod is installed
        Set<String> provided = new HashSet<>();
        for (String c : target.keySet()) provided.add(root(c));
        for (String c : own.keySet()) provided.add(root(c));
        Map<String, Set<String>> absent = new TreeMap<>();
        System.out.println("mixin members merged into " + applyMixinAdds(own) + " target class(es)");
        for (Map<String, Cls> v : versions.values()) if (!v.isEmpty()) applyMixinAdds(v);
        PrintStream out = new PrintStream(Files.newOutputStream(report));
        // per jar detail (jar TAB kind TAB symbol), input of tools/compat/gap1201_rank.py
        PrintStream detail = new PrintStream(Files.newOutputStream(report.resolveSibling(report.getFileName() + ".detail.tsv")));
        // jars that look like engine/performance mods (EngineSignature; jar TAB reason), read by tools/compat/probe.py: a flag, the jars are still checked
        try (PrintStream engine = new PrintStream(Files.newOutputStream(report.resolveSibling(report.getFileName() + ".engine.tsv")))) {
            for (Path mod : mods) {
                String note = org.kylebeep.legacyconnector.loader.EngineSignature.note(mod);
                if (note != null) engine.println(mod.getFileName() + "\t" + note);
            }
        }
        out.println(title);
        // the jars are checked in parallel (the index is only read from here on); the results are reported in the jars' order
        int threads = Math.max(1, LoaderFlags.GAP_THREADS.getInt() != null && LoaderFlags.GAP_THREADS.getInt() > 0 ? LoaderFlags.GAP_THREADS.getInt()
                : Runtime.getRuntime().availableProcessors() / 2);
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(threads, r -> {
            Thread th = new Thread(r, "gap-check");
            th.setDaemon(true);
            return th;
        });
        onlyFromDatagen = onlyFromDatagen(referrers.byFamily(), referrers.excluded(), c -> dataProvider(c, own));
        if (!onlyFromDatagen.isEmpty()) System.out.println("data generation by its callers alone: " + onlyFromDatagen.size() + " class famil(ies) of data generation packages");
        List<java.util.concurrent.Future<Checked>> checks = new ArrayList<>();
        for (Path mod : mods) checks.add(pool.submit(() -> {
            Map<String, Cls> seen = ownFirst(versions.get(mod), own);
            Checked c = checkJar(mod, seen);
            for (Path inner : nested.getOrDefault(mod, List.of())) if (!libraries.contains(inner)) c = c.with(checkJar(inner, seen));
            return c;
        }));
        pool.shutdown();
        List<Checked> checkedJars = new ArrayList<>();
        for (var future : checks) {
            try {
                checkedJars.add(future.get());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("interrupted", e);
            } catch (java.util.concurrent.ExecutionException e) {
                if (e.getCause() instanceof IOException io) throw io;
                throw new IOException(e.getCause());
            }
        }
        // the methods holding a stand-in that no rule above puts in data generation: those only data generation code calls are data generation too
        Set<String> walkTargets = new TreeSet<>();
        for (Checked c : checkedJars) {
            Map<String, Set<String>> sites = SOFT_SITES.getOrDefault(c.jar(), Map.of());
            for (String x : SOFT.getOrDefault(c.jar(), Set.of())) {
                Set<String> at = sites.get(x);
                if (at == null || onlyDatagenSites(at, c.datagenClasses(), c.datagenMethods())) continue;
                for (String site : at) if (!c.datagenMethods().contains(site)) walkTargets.add(site);
            }
        }
        Set<String> calledOnlyFromDatagen = walkTargets.isEmpty() ? Set.of() : calledOnlyFromDatagen(walkTargets, asWritten, own);
        if (!calledOnlyFromDatagen.isEmpty()) System.out.println("data generation by its callers alone: " + calledOnlyFromDatagen.size() + " method(s) holding stand-ins");
        for (Checked checked : checkedJars) {
            Set<String> mc = checked.mc(), mm = checked.mm(), mf = checked.mf(), mixinSyms = checked.mixinSyms();
            for (String x : checked.datagen()) datagenOnly.computeIfAbsent(x, k -> new TreeSet<>()).add(checked.jar());
            int refs = checked.refs();
            String jar = checked.jar();
            Map<String, Set<String>> softSites = SOFT_SITES.getOrDefault(jar, Map.of());
            for (String x : SOFT.getOrDefault(jar, Set.of())) {
                // a stand-in referred to only from data generation code (a data generator, a method taking one) is listed with the generators' references,
                // as the same reference would be if it had linked; one run-time site, or a site the translation did not name, keeps it counted
                if (onlyDatagenSites(softSites.get(x), checked.datagenClasses(), union(checked.datagenMethods(), calledOnlyFromDatagen))) {
                    datagenOnly.computeIfAbsent(x, k -> new TreeSet<>()).add(jar);
                    continue;
                }
                int sp = x.indexOf(' ');
                String sym = x.substring(sp + 1);
                switch (sp < 0 ? "method" : x.substring(0, sp)) {
                    case "class" -> mc.add(sym);
                    case "method" -> mm.add(sym);
                    default -> mf.add(sym);
                }
            }
            final String absentJar = jar;
            for (Set<String> set : List.of(mc, mm, mf)) {
                set.removeIf(sym -> {
                    String r = absentRoot(sym, provided);
                    if (r == null && set != mc) r = absentSuperRoot(ownerOf(sym), own, provided);
                    if (r == null) return false;
                    absent.computeIfAbsent(r, k -> new TreeSet<>()).add(absentJar);
                    return true;
                });
            }
            mixinSyms.removeIf(x -> {
                String sym = x.substring(x.indexOf(' ') + 1);
                int end = sym.indexOf("  ");   // "  <- mixin" or "  (stood in by the soft link)"
                return absentRoot(end < 0 ? sym : sym.substring(0, end), provided) != null;
            });
            long forgeApi = java.util.stream.Stream.of(mc, mm, mf).flatMap(Set::stream).filter(Gap1201::forgeSymbol).count();
            out.printf("%s: %d references, %d missing classes, %d missing methods, %d missing fields, %d unresolved Forge-API symbols%n", jar, refs, mc.size(), mm.size(), mf.size(), forgeApi);
            totalForge += forgeApi;
            mixinSyms.addAll(SOFT_MIXIN.getOrDefault(jar, Set.of()).stream().map(x -> x + "  (stood in by the soft link)").toList());
            if (!mixinSyms.isEmpty()) {
                out.println("  inside mixin classes (" + mixinSyms.size() + "):");
                mixinSyms.forEach(x -> out.println("    " + x));
                System.out.println("mixin-body unresolved in " + jar + ": " + mixinSyms.size());
                mixinTotal += mixinSyms.size();
            }
            final String jarName = jar;
            mc.forEach(x -> detail.println(jarName + "	class	" + x));
            mm.forEach(x -> detail.println(jarName + "	method	" + x));
            mf.forEach(x -> detail.println(jarName + "	field	" + x));
            detail.println(jarName + "	refs	" + refs);
            mc.forEach(s -> missingClasses.computeIfAbsent(s, k -> new TreeSet<>()).add(jarName));
            mm.forEach(s -> missingMethods.computeIfAbsent(s, k -> new TreeSet<>()).add(jarName));
            mf.forEach(s -> missingFields.computeIfAbsent(s, k -> new TreeSet<>()).add(jarName));
        }
        if (!ACCESS.isEmpty()) {
            out.printf("%nNot accessible (the member or class is not open to a mod), %d jar(s):%n", ACCESS.size());
            ACCESS.forEach((jar, what) -> {
                out.println(jar + ": " + what.size());
                what.forEach(x -> out.println("    " + x));
            });
        }
        out.printf("%nTOTAL unresolved Forge-API symbols: %d%nTOTAL unresolved symbols inside mixin classes: %d%n", totalForge, mixinTotal);
        System.out.println("TOTAL mixin-body unresolved: " + mixinTotal);
        out.printf("%nNot counted: references into %d package root(s) of mods or libraries that are not in this set (the code runs only when they are installed)%n", absent.size());
        ranked(out, "Optional, not in this set (package root, by number of jars)", absent);
        out.printf("%nNot counted: %d unresolved reference(s) made from data generators (DataProvider subclasses): they run only in a mod's own data generation, never in a pack%n", datagenOnly.size());
        ranked(out, "Data generation only", datagenOnly);
        // the classes taken as data generation by their callers alone (no DataProvider super class): listed, so a run-time class taken by mistake shows
        out.printf("%nData generation by its callers alone (classes of data generation packages only data generators refer to): %d famil(ies)%n", onlyFromDatagen.size());
        new TreeSet<>(onlyFromDatagen).forEach(f -> out.println("  " + f));
        System.out.println("not counted (data generators, never run in a pack): " + datagenOnly.size() + " symbol(s); listed in the report");
        System.out.println("not counted (mods or libraries not in this set): " + absent.size() + " package root(s), "
                + absent.values().stream().mapToInt(Set::size).sum() + " jar x root reference(s); listed in the report");
        ranked(out, "Missing classes (by number of jars)", missingClasses);
        ranked(out, "Missing methods", missingMethods);
        ranked(out, "Missing fields", missingFields);
        out.close();
        detail.close();
        System.out.println(mcSummary());
        System.out.println("report: " + report + " (" + missingClasses.size() + " classes, " + missingMethods.size() + " methods, " + missingFields.size() + " fields)");
    }

    /** -Dgap.shimIndex=<file>: the real shim index, so the facade classes get the names they have in the game (descriptors of the library tables match). */
    /** Whether a class file lies in the version package of a forward stage's helpers ({@code org/kylebeep/legacyconnector/v1_18_2/...} for stage B). */
    static boolean inStagePackage(String rel) {
        for (var stage : org.kylebeep.legacyconnector.loader.transform.ForwardStage.ALL) {
            String helpers = stage.helperPackage();
            int version = helpers.indexOf('/', "org/kylebeep/legacyconnector/".length());
            if (version > 0 && rel.startsWith(helpers.substring(0, version + 1))) return true;
        }
        return false;
    }

    private static org.kylebeep.legacyconnector.loader.shim.ShimIndex shimIndex() throws IOException {
        String file = LoaderFlags.GAP_SHIM_INDEX.get();
        if (file == null || !Files.isRegularFile(Path.of(file))) return org.kylebeep.legacyconnector.loader.shim.ShimIndex.empty();
        try (java.io.InputStream in = Files.newInputStream(Path.of(file))) {
            return org.kylebeep.legacyconnector.loader.shim.ShimIndex.read(in);
        }
    }

    /**
     * -Dgap.translate=true: the jars go through the real Forge1201Transformer first (names, Minecraft migration), so the report shows what is left
     * after the layer. The facade classes of the Forge API (legacyconnector/v1_20_1) are not indexed here and count as present.
     */
    private static final Map<Path, org.kylebeep.legacyconnector.loader.LegacyVersion> SOURCES = new java.util.concurrent.ConcurrentHashMap<>();

    /** The {@code LegacyJar.release} of a jar with a stage of its own (1.19.3, 1.19.4), filled with {@link #SOURCES}. */
    private static final Map<Path, String> RELEASES = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The source version the game would give the jar (the inspector's {@code sourceVersion}: 1.19.2 for a Forge 43 jar), so a mixed set is translated as in
     * the game; null for a 1.20.1 jar. An explicit {@code -Dgap.source} wins (every jar is then translated from that version).
     */
    private static org.kylebeep.legacyconnector.loader.LegacyVersion detectedSource(Path m) {
        if (System.getProperty(LoaderFlags.GAP_SOURCE.property()) != null) return null;
        return SOURCES.computeIfAbsent(m, p -> {
            try {
                var j = org.kylebeep.legacyconnector.loader.LegacyJarInspector.inspect(p);
                if (j == null || j.version != org.kylebeep.legacyconnector.loader.LegacyVersion.V1_20_1) return null;
                if (j.release != null) RELEASES.put(p, j.release);
                return j.sourceVersion;
            } catch (IOException | RuntimeException e) {
                return null;
            }
        });
    }

    private static List<Path> translated(List<Path> mods) throws IOException {
        return translated(mods, null);
    }

    /** The jars through the real translator as one mod set, as {@code -Dgap.translate} does; {@code each} gets every jar's result (on the translating thread). */
    public static List<Path> translated(List<Path> mods, java.util.function.BiConsumer<Path, org.kylebeep.legacyconnector.loader.transform.LegacyJarTransformer.Result> each)
            throws IOException {
        String keep = LoaderFlags.GAP_TRANSLATED_DIR.get();
        Path dir = keep != null ? Files.createDirectories(Path.of(keep)) : ToolTemp.createDirectory("gap1201-");
        var shim = shimIndex();
        var transformer = new org.kylebeep.legacyconnector.loader.transform.Forge1201Transformer(shim);
        List<Path> out = new ArrayList<>();
        // as the game decides (LegacyModLocator, CheckJar): a 1.20.1 library jar translated with the set is the fallback its callers link against, so the
        // library tables must not rewrite those calls to the native build's shapes. Set before the peers are scanned, as the game does: a scan made before
        // named the library's classes as the native build does (Create's AbstractSimiScreen under net/createmod/catnip) while its callers kept the
        // library's own names, so a Create addon's screen found no Minecraft class above it and every inherited call row was missed (a false gap)
        Set<String> roots = fallbackRoots(mods);
        org.kylebeep.legacyconnector.loader.transform.Mc1201Tables.setFallbackRoots(roots);
        Set<String> natives = nativeModIds();
        org.kylebeep.legacyconnector.loader.transform.Mc1201Tables.setInstalled(natives == null ? Set.of() : natives);
        if (!roots.isEmpty()) System.out.println("fallback libraries (callers link their own API): " + roots);
        // the classes of all the jars: a mod class that extends a library class of another jar is judged with that class's supertypes and methods
        var peerSet = new org.kylebeep.legacyconnector.loader.transform.PeerClasses();
        for (Path m : mods) {
            if (nativeReplaced(m)) continue;   // replaced by the native build at run time: nobody extends its 1.20.1 classes
            try {
                var lj = new org.kylebeep.legacyconnector.loader.LegacyJar(m);
                lj.version = org.kylebeep.legacyconnector.loader.LegacyVersion.V1_20_1;
                lj.sourceVersion = detectedSource(m);
                lj.release = RELEASES.get(m);
                peerSet.add(transformer.scan(lj));
            } catch (RuntimeException | IOException e) {
                System.out.println("scan failed for " + m.getFileName() + ": " + e);
            }
        }
        var peers = peerSet.classes();
        // the mod set's data generation classes built at run time, as a launch computes them (RuntimeProviders1201): without it every provider another
        // jar builds at run time is shelled (GTCEu's run-time block states extend its nested Registrate's provider), and its calls look missing
        List<List<String>> runtimeFacts = new ArrayList<>();
        for (Path m : mods) {
            if (nativeReplaced(m)) continue;
            try {
                var lj = new org.kylebeep.legacyconnector.loader.LegacyJar(m);
                lj.version = org.kylebeep.legacyconnector.loader.LegacyVersion.V1_20_1;
                lj.sourceVersion = detectedSource(m);
                lj.release = RELEASES.get(m);
                runtimeFacts.add(transformer.runtimeProviderFacts(lj));
            } catch (RuntimeException | IOException e) {
                System.out.println("run-time data generation facts unreadable for " + m.getFileName() + ": " + e);
            }
        }
        var runtimeIndex = new org.kylebeep.legacyconnector.loader.transform.RuntimeProviders1201.Index(
                org.kylebeep.legacyconnector.loader.transform.RuntimeProviders1201.closure(runtimeFacts),
                org.kylebeep.legacyconnector.loader.transform.RuntimeProviders1201.candidates(runtimeFacts));
        org.kylebeep.legacyconnector.loader.transform.RuntimeProviders1201.setIndex(() -> runtimeIndex);
        if (!runtimeIndex.kept().isEmpty()) System.out.println("data generation classes built at run time (kept): " + runtimeIndex.kept().size());
        long older = SOURCES.values().stream().filter(java.util.Objects::nonNull).count();
        if (older > 0) System.out.println("source versions: " + older + " of " + mods.size() + " jar(s) run an older stage chain (" + new TreeSet<>(SOURCES.values().stream()
                .filter(java.util.Objects::nonNull).map(Object::toString).toList()) + ")");
        // the jars translate in parallel, as in the game, and like the game (LegacyJarTransformer) with a transformer of their own: a transformer holds the
        // jar it translates (its stage chain and SRG table, its classes and mod ids), so one shared by the threads gave a 1.19.2 jar the tables of a 1.18.2
        // or 1.20.1 jar translating beside it, left its SRG names unrenamed and made the report change from run to run; results keep the jars' order
        Integer asked = LoaderFlags.GAP_THREADS.getInt();
        int threads = Math.max(1, asked != null && asked > 0 ? asked : Runtime.getRuntime().availableProcessors() / 2);
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(threads, r -> {
            Thread th = new Thread(r, "gap-translate");
            th.setDaemon(true);
            return th;
        });
        List<java.util.concurrent.Future<Path>> pending = new ArrayList<>();
        for (Path m : mods) pending.add(pool.submit(() -> translateOne(new org.kylebeep.legacyconnector.loader.transform.Forge1201Transformer(shim), m, dir, peers, each)));
        pool.shutdown();
        for (int i = 0; i < pending.size(); i++) {
            try {
                Path t = pending.get(i).get();
                if (t != null) out.add(t);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("interrupted", e);
            } catch (java.util.concurrent.ExecutionException e) {
                System.out.println("translation failed: " + e.getCause());
                STATUS.put(mods.get(i).getFileName().toString(), "failed\t" + e.getCause());
            }
        }
        accessChecks(out, peers);
        System.out.println("translated " + out.size() + " jar(s) on " + threads + " thread(s)");
        return out;
    }

    /** One jar through the transformer and the translation audit: the translated jar, or null when it failed. */
    private static Path translateOne(org.kylebeep.legacyconnector.loader.transform.Forge1201Transformer transformer, Path m, Path dir,
            java.util.Map<String, org.kylebeep.legacyconnector.loader.shim.ClassInfo> peers,
            java.util.function.BiConsumer<Path, org.kylebeep.legacyconnector.loader.transform.LegacyJarTransformer.Result> each) {
            Path t = dir.resolve(m.getFileName());
            try {
                var lj = new org.kylebeep.legacyconnector.loader.LegacyJar(m);
                lj.version = org.kylebeep.legacyconnector.loader.LegacyVersion.V1_20_1;
                lj.sourceVersion = detectedSource(m);
                lj.release = RELEASES.get(m);
                var res = transformer.transform(lj, t, peers);
                ACCESS_PENDING.add(new Path[] {m, t});
                if (each != null) {
                    each.accept(m, res);
                    return t;
                }
                if (res.softLinked > 0) SOFT.computeIfAbsent(m.getFileName().toString(), k -> new TreeSet<>()).addAll(res.softSymbols);
                if (!res.softSites.isEmpty()) SOFT_SITES.put(m.getFileName().toString(), new TreeMap<>(res.softSites));
                if (!res.softMixinSymbols.isEmpty()) SOFT_MIXIN.computeIfAbsent(m.getFileName().toString(), k -> new TreeSet<>()).addAll(res.softMixinSymbols);
                if (res.softLinked > 0) System.out.println("soft-linked " + res.softLinked + " symbol(s) in " + m.getFileName());
                if (res.softLinked > 0 && LoaderFlags.GAP_SOFTLIST.on()) res.notes.stream().filter(n -> n.startsWith("Soft link: ") && n.length() > 40).forEach(n -> System.out.println("  " + m.getFileName() + " " + n));
                String notePrefix = LoaderFlags.GAP_NOTES.get();
                if (notePrefix != null && !notePrefix.isEmpty()) res.notes.stream().filter(n -> n.startsWith(notePrefix)).forEach(n -> System.out.println("  " + m.getFileName() + " NOTE " + n));
                try {   // the translation audit (docs/wiki/Diagnostics.md): next to the translated jar, read by tools/compat/probe.py
                    var r = org.kylebeep.legacyconnector.loader.transform.Audit1201.run(m, t, auditLiveness(), AUDIT_ALLOWLIST, org.kylebeep.legacyconnector.loader.transform.Audit1201.sourceOf(lj));
                    Files.writeString(dir.resolve(m.getFileName() + ".audit.json"), r.json().toString(), java.nio.charset.StandardCharsets.UTF_8);
                } catch (RuntimeException | IOException | LinkageError e) {
                    System.out.println("audit failed for " + m.getFileName() + ": " + e);
                }
            } catch (RuntimeException | IOException e) {
                System.out.println("translation failed for " + m.getFileName() + ": " + e);
                STATUS.put(m.getFileName().toString(), "failed\t" + e);
                return null;
            }
        return t;
    }

    private static final org.kylebeep.legacyconnector.loader.audit.AuditAllowlist AUDIT_ALLOWLIST = org.kylebeep.legacyconnector.loader.audit.AuditAllowlist.load();
    private static org.kylebeep.legacyconnector.loader.shim.ShimLiveness auditLive;

    private static synchronized org.kylebeep.legacyconnector.loader.shim.ShimLiveness auditLiveness() throws IOException {
        if (auditLive == null) auditLive = org.kylebeep.legacyconnector.loader.audit.LivenessSource.load(null, LoaderFlags.GAP_SHIM_INDEX.get()).get();
        return auditLive;
    }

    /** Distinct symbols and jar x symbol occurrences that are Minecraft's own (the area of the migration tables; Forge API gaps are not counted). */
    private String mcSummary() {
        StringBuilder sb = new StringBuilder("MC-gap (distinct/occurrences):");
        for (var e : new TreeMap<>(Map.of("classes", missingClasses, "methods", missingMethods, "fields", missingFields)).entrySet()) {
            int d = 0, o = 0;
            for (var en : e.getValue().entrySet()) {
                if (!(en.getKey().startsWith("net/minecraft/") || en.getKey().startsWith("com/mojang/"))) continue;
                d++;
                o += en.getValue().size();
            }
            sb.append(' ').append(e.getKey()).append(' ').append(d).append('/').append(o);
        }
        return sb.toString();
    }

    /** The package root of a class: its first three segments ({@code me/shedaniel/rei/}), or two for a shorter name. */
    static String root(String cls) {
        String[] p = cls.split("/");
        if (p.length >= 4) return p[0] + "/" + p[1] + "/" + p[2] + "/";
        if (p.length >= 2) return p[0] + "/" + p[1] + "/";
        return cls;
    }

    /**
     * The root of a mod or library that is not in this set when a missing symbol (a class, {@code owner.name(desc)} or {@code owner.name:desc}) names one,
     * as its owner or in its descriptor; null when the symbol is a gap of something present. Java, Minecraft, NeoForge, the layer and the libraries the game
     * always has are never absent.
     */
    static String absentRoot(String sym, Set<String> provided) {
        java.util.List<String> classes = new ArrayList<>();
        int paren = sym.lastIndexOf('('), colon = sym.indexOf(':');
        int cut = paren >= 0 ? paren : colon;
        if (cut < 0) classes.add(sym);
        else {
            String head = sym.substring(0, cut);
            int dot = head.lastIndexOf('.');
            classes.add(dot < 0 ? head : head.substring(0, dot));
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("L([^;<]+);").matcher(sym.substring(cut));
            while (m.find()) classes.add(m.group(1));
        }
        for (String c : classes) {
            if (c.startsWith("java/") || c.startsWith("jdk/") || c.startsWith("sun/") || c.startsWith("net/minecraft/") || c.startsWith("net/neoforged/")
                    || c.startsWith("com/mojang/") || c.startsWith("org/kylebeep/") || c.startsWith("legacyconnector/") || isLibrary(c)) continue;
            String r = root(c);
            if (!provided.contains(r)) return r;
        }
        return null;
    }

    /** The owner class of {@code owner.name(desc)} or {@code owner.name:desc}. */
    static String ownerOf(String sym) {
        int paren = sym.lastIndexOf('('), colon = sym.indexOf(':');
        int cut = paren >= 0 ? paren : colon;
        String head = cut < 0 ? sym : sym.substring(0, cut);
        int dot = head.lastIndexOf('.');
        return dot < 0 ? head : head.substring(0, dot);
    }

    /**
     * The root of a mod or library not in this set that a set class's supertype chain reaches (FluxNetworks' widgets extend Modern UI's {@code View}): a
     * member the owner would inherit from there is that mod's, and counts with it, not as a gap. Null when every supertype is present or is a gap of
     * something present.
     */
    String absentSuperRoot(String owner, Map<String, Cls> own, Set<String> provided) {
        return absentSuperRoot(owner, c -> {
            Cls k = own.get(c);
            if (k == null) k = target.get(c);
            if (k == null) return null;
            List<String> sup = new ArrayList<>();
            if (k.superName != null) sup.add(k.superName);
            if (k.interfaces != null) sup.addAll(List.of(k.interfaces));
            return sup;
        }, provided);
    }

    /** As above; {@code supersOf} answers a known class's direct supertypes, null for a class nothing in the survey holds. */
    static String absentSuperRoot(String owner, java.util.function.Function<String, List<String>> supersOf, Set<String> provided) {
        Deque<String> todo = new ArrayDeque<>(List.of(owner));
        Set<String> seen = new HashSet<>();
        while (!todo.isEmpty() && seen.size() < 64) {
            String c = todo.poll();
            if (c == null || !seen.add(c) || c.startsWith("java/")) continue;
            List<String> sup = supersOf.apply(c);
            if (sup == null) {
                if (c.equals(owner)) return null;
                String r = absentRoot(c, provided);
                if (r != null) return r;
                continue;
            }
            todo.addAll(sup);
        }
        return null;
    }

    private static void ranked(PrintStream out, String title, Map<String, Set<String>> map) {
        out.println("\n== " + title + ": " + map.size() + " distinct ==");
        map.entrySet().stream().sorted(Comparator.comparingInt((Map.Entry<String, Set<String>> e) -> -e.getValue().size()).thenComparing(Map.Entry::getKey))
                .limit(LoaderFlags.GAP_LIMIT.getInt(400)).forEach(e -> out.println(String.format("%3d  %s", e.getValue().size(), e.getKey())));
    }

    /** One jar's references that do not link: its missing classes, methods and fields, those inside mixin bodies, and its reference count. */
    private record Checked(String jar, int refs, Set<String> mc, Set<String> mm, Set<String> mf, Set<String> mixinSyms, Set<String> datagen,
            Set<String> datagenClasses, Set<String> datagenMethods) {
        /** This jar's result with that of a jar inside it. */
        Checked with(Checked inner) {
            return new Checked(jar, refs + inner.refs, both(mc, inner.mc), both(mm, inner.mm), both(mf, inner.mf), both(mixinSyms, inner.mixinSyms),
                    both(datagen, inner.datagen), both(datagenClasses, inner.datagenClasses), both(datagenMethods, inner.datagenMethods));
        }

        private static Set<String> both(Set<String> a, Set<String> b) {
            Set<String> all = new TreeSet<>(a);
            all.addAll(b);
            return all;
        }
    }

    /**
     * A class of a library the game ships (a mod's shaded Gson, Netty...) in a package the game has: the layer takes that package out of the mod's
     * jar at launch (SplitPackageResolver), so what the class refers to is never asked for.
     */
    static boolean gamesLibraryClass(String name, Set<String> targetPackages) {
        int slash = name.lastIndexOf('/');
        return slash > 0 && org.kylebeep.legacyconnector.loader.transform.LegacyJarTransformer.isProvidedLibrary(name) && targetPackages.contains(name.substring(0, slash));
    }

    private volatile Set<String> targetPackages;

    private Set<String> targetPackages() {
        Set<String> r = targetPackages;
        if (r == null) {
            Set<String> out = new HashSet<>();
            for (String c : target.keySet()) if (c.lastIndexOf('/') > 0) out.add(c.substring(0, c.lastIndexOf('/')));
            targetPackages = r = out;
        }
        return r;
    }

    /**
     * Whether every site of a soft-linked symbol ({@code class.name(desc)} or {@code class.<class>}) is data generation code: a method of a data generator
     * class, or a method the report judged data generation by itself (one taking a data generator). False without sites.
     */
    static boolean onlyDatagenSites(Set<String> sites, Set<String> datagenClasses, Set<String> datagenMethods) {
        if (sites == null || sites.isEmpty()) return false;
        for (String site : sites) {
            int paren = site.lastIndexOf('(');
            int dot = site.lastIndexOf('.', paren < 0 ? site.length() : paren);
            if (dot < 0) return false;
            if (!datagenClasses.contains(site.substring(0, dot)) && !datagenMethods.contains(site)) return false;
        }
        return true;
    }

    private Checked checkJar(Path mod, Map<String, Cls> own) throws IOException {
        Set<String> mc = new TreeSet<>(), mm = new TreeSet<>(), mf = new TreeSet<>(), mixinSyms = new TreeSet<>(), datagen = new TreeSet<>();
        Set<String> genClasses = new HashSet<>(), genMethods = new HashSet<>();
        int refs = 0;
        try (ZipFile zip = new ZipFile(mod.toFile())) {
            // what the layer's access transformer of this jar opens: no final-class or final-method gap
            var atEntry = zip.getEntry("META-INF/accesstransformer.cfg");
            Set<String> opened = openedBy(atEntry == null ? null : new String(zip.getInputStream(atEntry).readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
            opened.addAll(RUNTIME_OPENED);
            for (var en = zip.entries(); en.hasMoreElements(); ) {
                ZipEntry e = en.nextElement();
                if (!e.getName().endsWith(".class") || e.getName().startsWith("META-INF/")) continue;
                ClassNode n = new ClassNode();
                try {
                    new ClassReader(zip.getInputStream(e).readAllBytes()).accept(n, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                } catch (RuntimeException ex) {
                    continue;
                }
                if (gamePackages.contains(packageOf(n.name))) continue; // Connector loads the game's class of that package, not this one
                if (gamesLibraryClass(n.name, targetPackages())) {
                    genClasses.add(n.name); // not in the game's run either: its soft-linked symbols are nobody's
                    continue;
                }
                boolean mixin = isMixin(n);
                if (mixin) mixinClasses.add(n.name);
                // a mixin whose every target is a data generator (an accessor of vanilla's RecipeProvider, a mixin into the model builders) applies only
                // in data generation: its targets never load in a running game. A mixin with one run-time target stays counted
                boolean datagenMixin = mixin && datagenMixin(n, t -> dataProvider(t, own));
                if (datagenMixin || !mixin && (dataProvider(n.name, own) || onlyFromDatagen.contains(family(n.name)))) {
                    genClasses.add(n.name);
                    // a data generator runs only in the mod's own data generation run, never in a pack: its references are listed apart, not counted
                    Set<String> dc = new TreeSet<>(), dm = new TreeSet<>(), df = new TreeSet<>();
                    refs += check(n, own, dc, dm, df, opened);
                    dc.forEach(x -> datagen.add("class " + x));
                    dm.forEach(x -> datagen.add("method " + x));
                    df.forEach(x -> datagen.add("field " + x));
                    continue;
                }
                if (!mixin) {
                    // a method taking a data generator (a helper or lambda handed a lang/tag/loot provider: GTCEu's BlockLang.init(RegistrateLangProvider))
                    // is called only from data generation as well: its references are listed with the generators' ones
                    List<MethodNode> gen = new ArrayList<>();
                    for (MethodNode mn : n.methods) if (takesDataProvider(mn.desc, own)) gen.add(mn);
                    if (!gen.isEmpty()) {
                        for (MethodNode mn : gen) genMethods.add(n.name + "." + mn.name + mn.desc);
                        ClassNode g = new ClassNode();
                        g.name = n.name;
                        g.methods = gen;
                        Set<String> dc = new TreeSet<>(), dm = new TreeSet<>(), df = new TreeSet<>();
                        refs += check(g, own, dc, dm, df, opened);
                        dc.forEach(x -> datagen.add("class " + x));
                        dm.forEach(x -> datagen.add("method " + x));
                        df.forEach(x -> datagen.add("field " + x));
                        n.methods.removeAll(gen);
                    }
                }
                Set<String> c2 = mixin ? new TreeSet<>() : mc, m2 = mixin ? new TreeSet<>() : mm, f2 = mixin ? new TreeSet<>() : mf;
                refs += check(n, own, c2, m2, f2, opened);
                if (mixin) {
                    // a mixin body is merged into a vanilla class: a reference that does not link there throws on every use of the handler (CoFH Core getXa()I, issue 302)
                    mc.addAll(c2);
                    mm.addAll(m2);
                    mf.addAll(f2);
                    c2.forEach(x -> mixinSyms.add("class " + x + "  <- " + n.name));
                    m2.forEach(x -> mixinSyms.add("method " + x + "  <- " + n.name));
                    f2.forEach(x -> mixinSyms.add("field " + x + "  <- " + n.name));
                }
            }
            for (String x : generatorLambdas(mm, own.keySet())) {
                mm.remove(x);
                datagen.add("method " + x);
            }
            String jar = mod.getFileName().toString();
            var manifestEntry = zip.getEntry("META-INF/MANIFEST.MF");
            if (manifestEntry != null) {
                String src = new java.util.jar.Manifest(zip.getInputStream(manifestEntry)).getMainAttributes().getValue("LegacyConnector-Source");
                if (src != null) jar = src; // a translated jar is named after the original
            }
            return new Checked(jar, refs, mc, mm, mf, mixinSyms, datagen, genClasses, genMethods);
        }
    }

    /** Direct supertypes of every class of the surveyed jars as written (before translation). */
    private Map<String, List<String>> originalSupers = Map.of();
    /** The class families (a top-level class and its nested classes) of data generation packages that only data generators refer to. */
    private Set<String> onlyFromDatagen = Set.of();

    /** Per family of a data generation package: the classes of other families that refer to it; families no rule may take (mixins, entry points, services). */
    record DatagenReferrers(Map<String, Set<String>> byFamily, Set<String> excluded) {}

    private static Set<String> union(Set<String> a, Set<String> b) {
        if (b.isEmpty()) return a;
        Set<String> u = new HashSet<>(a);
        u.addAll(b);
        return u;
    }

    /** The classes of the set that are mixins (their methods are merged into game classes: never judged by their callers). */
    private final Set<String> mixinClasses = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** One call (an invoke instruction, or a method handle of an invokedynamic) of {@code owner.name} made in {@code caller} ({@code class.name(desc)}). */
    record Call(String owner, String name, String caller) {}

    /** The calls and string constants of a pass over the set for some method names. */
    record Calls(List<Call> calls, Set<String> strings) {}

    /** Adds the class's calls of methods named in {@code names} (invoke instructions and invokedynamic handles) and its string constants equal to one of them. */
    static void scanCalls(byte[] bytes, Set<String> names, List<Call> calls, Set<String> strings) {
        ClassNode n = new ClassNode();
        new ClassReader(bytes).accept(n, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        for (MethodNode m : n.methods) {
            if (m.instructions == null) continue;
            String caller = n.name + "." + m.name + m.desc;
            for (AbstractInsnNode in : m.instructions) {
                if (in instanceof MethodInsnNode mi) {
                    if (names.contains(mi.name)) calls.add(new Call(mi.owner, mi.name, caller));
                } else if (in instanceof InvokeDynamicInsnNode indy) {
                    List<Object> args = new ArrayList<>(java.util.Arrays.asList(indy.bsmArgs));
                    args.add(indy.bsm);
                    for (Object a : args) if (a instanceof org.objectweb.asm.Handle h && names.contains(h.getName())) calls.add(new Call(h.getOwner(), h.getName(), caller));
                } else if (in instanceof LdcInsnNode l && l.cst instanceof String str && names.contains(str)) {
                    strings.add(str);
                }
            }
        }
    }

    /** How many levels of callers the walk follows above a method holding a stand-in. */
    static final int CALLER_DEPTH = 4;

    /**
     * The methods of {@code targets} ({@code class.name(desc)}) that only data generation code calls, up to {@link #CALLER_DEPTH} levels of callers:
     * every caller is data generation code ({@code datagenCaller}) or such a method itself, and there is at least one. A call matches a method by name
     * when its owner is in the method's class hierarchy ({@code related}), more callers than the JVM would pick, so a wrong match only keeps a method
     * counted. Never taken ({@code excluded}, and here): constructors and static initializers, a method whose name is a string constant in the set
     * (reflection), one called through a handle of an invokedynamic from run-time code (that call is a caller like any other).
     * {@code callsFor} makes one pass over the set for a set of names.
     */
    static Set<String> walkCallers(Set<String> targets, java.util.function.Function<Set<String>, Calls> callsFor, java.util.function.BiPredicate<String, String> related,
            java.util.function.Predicate<String> datagenCaller, java.util.function.Predicate<String> excluded) {
        Map<String, List<String>> callers = new HashMap<>();
        Set<String> strings = new HashSet<>();
        Set<String> level = new HashSet<>();
        for (String t : targets) if (!excluded.test(t) && !initializer(t)) level.add(t);
        for (int depth = 0; depth < CALLER_DEPTH && !level.isEmpty(); depth++) {
            Set<String> names = new HashSet<>();
            for (String k : level) names.add(methodName(k));
            Calls found = callsFor.apply(names);
            strings.addAll(found.strings());
            Set<String> next = new HashSet<>();
            for (String k : level) {
                String cls = k.substring(0, k.indexOf('.')), name = methodName(k);
                List<String> by = new ArrayList<>();
                for (Call c : found.calls()) if (c.name().equals(name) && related.test(c.owner(), cls)) by.add(c.caller());
                callers.put(k, by);
                for (String c : by) if (!datagenCaller.test(c) && !callers.containsKey(c) && !excluded.test(c) && !initializer(c)) next.add(c);
            }
            level = next;
        }
        Set<String> out = new TreeSet<>();
        for (String t : targets) if (onlyDatagen(t, callers, strings, datagenCaller, excluded, new HashSet<>())) out.add(t);
        return out;
    }

    private static boolean onlyDatagen(String k, Map<String, List<String>> callers, Set<String> strings, java.util.function.Predicate<String> datagenCaller,
            java.util.function.Predicate<String> excluded, Set<String> visiting) {
        if (initializer(k) || excluded.test(k) || strings.contains(methodName(k))) return false;
        List<String> by = callers.get(k);
        if (by == null || by.isEmpty()) return false;
        visiting.add(k);
        try {
            // a caller already on this path (recursion, or an overload or bridge of the same name calling it) adds no other way in: it is skipped,
            // but at least one caller off the path must be data generation code
            int outside = 0;
            for (String c : by) {
                if (visiting.contains(c)) continue;
                outside++;
                if (!datagenCaller.test(c) && !onlyDatagen(c, callers, strings, datagenCaller, excluded, visiting)) return false;
            }
            return outside > 0;
        } finally {
            visiting.remove(k);
        }
    }

    private static boolean initializer(String key) {
        String n = methodName(key);
        return n.equals("<init>") || n.equals("<clinit>") || n.equals("<class>");
    }

    /** The method name of {@code class.name(desc)}; the descriptor starts at the LAST paren (a JVM method name may hold parentheses: Kotlin backtick names). */
    static String methodName(String key) {
        int paren = key.lastIndexOf('(');
        int dot = key.lastIndexOf('.', paren < 0 ? key.length() : paren);
        return key.substring(dot + 1, paren < 0 ? key.length() : paren);
    }

    /**
     * A method the walk never judges by its callers: one of a mixin class (merged into a game class), or one whose name a type outside the set declares
     * among its class's super types ({@code methodsOf}: {@code name(desc)} keys, null when the type is unknown, which counts as declaring it): the game or
     * a library calls such an override, and those calls are not in the set.
     */
    static boolean excludedFromWalk(String key, Set<String> mixins, java.util.function.Function<String, Set<String>> ancestors,
            java.util.function.Predicate<String> inSet, java.util.function.Function<String, Set<String>> methodsOf) {
        String cls = key.substring(0, key.indexOf('.')), name = methodName(key);
        if (mixins.contains(cls)) return true;
        for (String a : ancestors.apply(cls)) {
            if (a.equals(cls) || inSet.test(a)) continue;
            Set<String> declared = methodsOf.apply(a);
            if (declared == null) return true;
            for (String m : declared) if (m.startsWith(name + "(")) return true;
        }
        return false;
    }

    /** {@link #walkCallers} over the jars as written, with the report's own judgements of data generation code and of overrides. */
    private Set<String> calledOnlyFromDatagen(Set<String> targets, List<Path> jars, Map<String, Cls> own) {
        Map<String, Set<String>> supers = new HashMap<>();
        java.util.function.Function<String, Set<String>> ancestors = c -> supers.computeIfAbsent(c, k -> {
            Set<String> out = new HashSet<>();
            Deque<String> todo = new ArrayDeque<>(List.of(k));
            while (!todo.isEmpty() && out.size() < 256) {
                String x = todo.poll();
                if (x == null || !out.add(x)) continue;
                List<String> sup = originalSupers.get(x);
                if (sup == null) {
                    Cls cl = find(x, own);
                    if (cl != null) {
                        sup = new ArrayList<>();
                        if (cl.superName != null) sup.add(cl.superName);
                        if (cl.interfaces != null) sup.addAll(List.of(cl.interfaces));
                    }
                }
                if (sup != null) todo.addAll(sup);
            }
            return out;
        });
        java.util.function.BiPredicate<String, String> related = (owner, cls) -> ancestors.apply(owner).contains(cls) || ancestors.apply(cls).contains(owner);
        java.util.function.Predicate<String> datagenCaller = key -> {
            String cls = key.substring(0, key.indexOf('.'));
            int paren = key.lastIndexOf('(');
            return dataProvider(cls, own) || onlyFromDatagen.contains(family(cls)) || paren > 0 && takesDataProvider(key.substring(paren), own);
        };
        // a mixin's method, or one overriding a method of a type outside the set (the game or a library calls it), is never judged by its callers
        java.util.function.Predicate<String> excluded = key -> excludedFromWalk(key, mixinClasses, ancestors, own::containsKey, a -> {
            Cls outside = find(a, own);
            return outside == null ? null : outside.methods;
        });
        java.util.function.Function<Set<String>, Calls> pass = names -> {
            List<Call> calls = java.util.Collections.synchronizedList(new ArrayList<>());
            Set<String> strings = java.util.concurrent.ConcurrentHashMap.newKeySet();
            for (Path jar : jars) {
                try (ZipFile zip = new ZipFile(jar.toFile())) {
                    for (var en = zip.entries(); en.hasMoreElements(); ) {
                        ZipEntry e = en.nextElement();
                        if (!e.getName().endsWith(".class") || e.getName().startsWith("META-INF/")) continue;
                        try {
                            scanCalls(zip.getInputStream(e).readAllBytes(), names, calls, strings);
                        } catch (RuntimeException ex) {
                            // an unreadable class: its calls are not known, which can only leave a method counted (no caller found means counted)
                        }
                    }
                } catch (IOException ex) {
                    throw new java.io.UncheckedIOException(ex);
                }
            }
            return new Calls(calls, strings);
        };
        return walkCallers(targets, pass, related, datagenCaller, excluded);
    }

    /** The top-level class of a class name: its nested classes are one family with it. */
    static String family(String name) {
        int d = name.indexOf('$');
        return d < 0 ? name : name.substring(0, d);
    }

    /**
     * A family the rule may judge: a mod's class in a package named for data generation ({@code data}, {@code datagen}, {@code datagens} as a path segment:
     * Mystical Agriculture's {@code data/recipe} builders, LibX's {@code datagen/loot} builders). The game's, Forge's and NeoForge's classes are judged by
     * their own rules.
     */
    static boolean datagenPackage(String family) {
        if (family.startsWith("net/minecraft/") || family.startsWith("net/minecraftforge/") || family.startsWith("net/neoforged/")) return false;
        int slash = family.lastIndexOf('/');
        if (slash < 0) return false;
        String pkg = "/" + family.substring(0, slash) + "/";
        return pkg.contains("/data/") || pkg.contains("/datagen/") || pkg.contains("/datagens/");
    }

    /**
     * The families of data generation packages that only data generation code refers to: at least one class of another family refers to the family, and
     * every one of those is a data generator ({@code isGenerator}) or of a family found here (a builder used by another builder). Such a class is called
     * only while the data generators run, never in a pack (Mystical Agriculture's recipe builders, called from its RecipeProvider). A family nothing refers
     * to (reached by reflection or by a name in a file) or one in {@code excluded} is not taken; one run-time referrer, in any jar of the set, keeps it.
     */
    static Set<String> onlyFromDatagen(Map<String, Set<String>> byFamily, Set<String> excluded, java.util.function.Predicate<String> isGenerator) {
        Set<String> out = new HashSet<>();
        for (boolean changed = true; changed; ) {
            changed = false;
            for (var e : byFamily.entrySet()) {
                if (out.contains(e.getKey()) || excluded.contains(e.getKey()) || e.getValue().isEmpty()) continue;
                boolean all = true;
                for (String r : e.getValue()) {
                    if (!isGenerator.test(r) && !out.contains(family(r))) {
                        all = false;
                        break;
                    }
                }
                if (all) {
                    out.add(e.getKey());
                    changed = true;
                }
            }
        }
        return out;
    }

    /** An annotation that makes a class an entry point the game or another mod finds by itself: a mixin, {@code @Mod}, an event subscriber, a plugin. */
    static boolean entryPointAnnotation(String desc) {
        return desc.equals("Lorg/spongepowered/asm/mixin/Mixin;") || desc.endsWith("/Mod;") || desc.contains("EventBusSubscriber") || desc.endsWith("Plugin;");
    }

    /** The referrers of every data generation package family of the jars (top-level classes, as written), and the families no rule may take. */
    private static DatagenReferrers datagenReferrers(List<Path> jars) throws IOException {
        Map<String, Set<String>> byFamily = new HashMap<>();
        Set<String> excluded = new HashSet<>();
        for (Path jar : jars) {
            try (ZipFile zip = new ZipFile(jar.toFile())) {
                for (var en = zip.entries(); en.hasMoreElements(); ) {
                    ZipEntry e = en.nextElement();
                    String entry = e.getName();
                    if (entry.startsWith("META-INF/services/") && !e.isDirectory()) {
                        for (String line : new String(zip.getInputStream(e).readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\\R")) {
                            String c = line.strip();
                            if (!c.isEmpty() && !c.startsWith("#")) excluded.add(family(c.replace('.', '/')));
                        }
                        continue;
                    }
                    if (!entry.endsWith(".class") || entry.startsWith("META-INF/")) continue;
                    try {
                        referrers(zip.getInputStream(e).readAllBytes(), byFamily, excluded);
                    } catch (RuntimeException ex) {
                        // an unreadable class refers to nothing the rule could use
                    }
                }
            }
        }
        return new DatagenReferrers(byFamily, excluded);
    }

    /** Adds the class's references to families of data generation packages (other than its own) to {@code byFamily}; an entry point's family to {@code excluded}. */
    static void referrers(byte[] bytes, Map<String, Set<String>> byFamily, Set<String> excluded) {
        ClassReader r = new ClassReader(bytes);
        String self = r.getClassName(), own = family(self);
        Set<String> seen = new HashSet<>();
        org.objectweb.asm.commons.Remapper collect = new org.objectweb.asm.commons.Remapper() {
            @Override
            public String map(String internalName) {
                String f = family(internalName);
                if (!f.equals(own) && datagenPackage(f) && seen.add(f)) {
                    synchronized (byFamily) {
                        byFamily.computeIfAbsent(f, k -> new HashSet<>()).add(self);
                    }
                }
                return internalName;
            }
        };
        ClassNode header = new ClassNode();
        r.accept(new org.objectweb.asm.commons.ClassRemapper(header, collect), ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        if (datagenPackage(own)) {
            byFamily.computeIfAbsent(own, k -> new HashSet<>());
            for (var list : java.util.Arrays.asList(header.visibleAnnotations, header.invisibleAnnotations)) {
                if (list != null) for (var a : list) if (entryPointAnnotation(a.desc)) excluded.add(own);
            }
        }
    }

    /** The direct supertypes of the classes of the jars, read from the class headers only (in parallel). */
    static Map<String, List<String>> classHeaders(List<Path> jars) {
        Map<String, List<String>> out = new java.util.concurrent.ConcurrentHashMap<>();
        jars.parallelStream().forEach(j -> {
            try (ZipFile zip = new ZipFile(j.toFile())) {
                for (var en = zip.entries(); en.hasMoreElements(); ) {
                    ZipEntry e = en.nextElement();
                    if (org.kylebeep.legacyconnector.loader.transform.NestedCopies1201.nestedJarPath(e.getName())) {
                        // a jar-in-jar library is translated (and its data generators shelled) with the mod: Registrate's loot tables, which a mod's
                        // loot callback takes, are judged as written too
                        try (var nested = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(zip.getInputStream(e).readAllBytes()))) {
                            for (ZipEntry ne; (ne = nested.getNextEntry()) != null; ) {
                                if (ne.getName().endsWith(".class") && !ne.getName().startsWith("META-INF/")) header(nested.readAllBytes(), out);
                            }
                        } catch (IOException | RuntimeException ignored) {
                            // unreadable nested jar
                        }
                        continue;
                    }
                    if (!e.getName().endsWith(".class") || e.getName().startsWith("META-INF/")) continue;
                    try {
                        header(zip.getInputStream(e).readAllBytes(), out);
                    } catch (RuntimeException | IOException ignored) {
                        // unreadable entry
                    }
                }
            } catch (IOException ignored) {
                // unreadable jar
            }
        });
        return out;
    }

    private static void header(byte[] bytes, Map<String, List<String>> out) {
        ClassReader r = new ClassReader(bytes);
        List<String> sup = new ArrayList<>();
        if (r.getSuperName() != null) sup.add(r.getSuperName());
        sup.addAll(List.of(r.getInterfaces()));
        out.putIfAbsent(r.getClassName(), sup);
    }

    /** Whether a parameter of the method descriptor is a data generator type (Minecraft's DataProvider, or a class implementing it). */
    private boolean takesDataProvider(String desc, Map<String, Cls> own) {
        for (Type t : Type.getArgumentTypes(desc)) {
            if (t.getSort() == Type.OBJECT && (dataGenerationEvent(t.getInternalName()) || dataProvider(t.getInternalName(), own))) return true;
        }
        return false;
    }

    /** Forge's and NeoForge's event of the data generation run, which no game posts: its handler is where a mod makes its providers. */
    static boolean dataGenerationEvent(String name) {
        // under Forge's names of any version (1.16 had it in fml/event/lifecycle), NeoForge's, or the layer's stand-in
        return name.endsWith("/GatherDataEvent") && (name.startsWith("net/minecraftforge/") || name.startsWith("net/neoforged/") || name.startsWith("legacyconnector/"));
    }

    /**
     * A data generator: a class whose supertypes reach {@code net/minecraft/data/DataProvider}, or one nested in such a class. The jars' classes are
     * judged as written (the translator turns data generators into shells without their interfaces), Minecraft's through the target index.
     */
    private boolean dataProvider(String name, Map<String, Cls> own) {
        return dataProvider(name, c -> {
            List<String> orig = originalSupers.get(c);
            if (orig != null) return orig;
            Cls k = own.get(c);
            if (k == null) k = target.get(c);
            if (k == null) return null;
            List<String> sup = new ArrayList<>();
            if (k.superName != null) sup.add(k.superName);
            if (k.interfaces != null) sup.addAll(List.of(k.interfaces));
            return sup;
        });
    }

    static boolean dataProvider(String name, java.util.function.Function<String, List<String>> supersOf) {
        for (String outer = name; ; ) {
            Deque<String> todo = new ArrayDeque<>(List.of(outer));
            Set<String> seen = new HashSet<>();
            while (!todo.isEmpty() && seen.size() < 64) {
                String c = todo.poll();
                if (c == null || !seen.add(c)) continue;
                // Forge 1.20.1's own data generators (a jar as written names them, the target index holds only their NeoForge successors)
                // Minecraft's net/minecraft/data package is data generation (the loot sub-providers a Registrate loot callback is handed are no
                // DataProvider themselves), except its worldgen bootstrap classes, which the game also runs
                if (c.startsWith("net/minecraft/data/") && !c.startsWith("net/minecraft/data/worldgen/") || c.startsWith("net/minecraftforge/common/data/") || c.startsWith("net/minecraftforge/client/model/generators/")
                        // the same generators under NeoForge's names (the report reads the translated jars)
                        || c.startsWith("net/neoforged/neoforge/common/data/") || c.startsWith("net/neoforged/neoforge/client/model/generators/"))
                    return true;
                List<String> sup = supersOf.apply(c);
                if (sup != null) todo.addAll(sup);
            }
            int d = outer.lastIndexOf('$');
            if (d < 0) return false;
            outer = outer.substring(0, d);
        }
    }

    private int check(ClassNode n, Map<String, Cls> own, Set<String> mc, Set<String> mm, Set<String> mf, Set<String> opened) {
        int[] refs = {0};
        var type = (java.util.function.Consumer<String>) t -> {
            if (t == null) return;
            refs[0]++;
            String name = t;
            while (name.startsWith("[")) name = name.substring(1);
            if (name.startsWith("L") && name.endsWith(";")) name = name.substring(1, name.length() - 1);
            else if (name.length() == 1) return;
            String r = cls(name);
            if (find(r, own) == null && !isLibrary(r)) mc.add(r);
        };
        type.accept(n.superName);
        if (n.interfaces != null) n.interfaces.forEach(type);
        finalChecks(n, own, mm, opened);
        for (MethodNode m : n.methods) {
            descTypes(m.desc, type);
            if (m.instructions == null) continue;
            for (AbstractInsnNode in : m.instructions) {
                if (in instanceof MethodInsnNode mi) {
                    refs[0]++;
                    String owner = cls(mi.owner), name = member(mi.name), d = desc(mi.desc);
                    descTypes(mi.desc, type);
                    if (owner.startsWith("[")) continue;
                    type.accept(mi.owner);
                    Cls c = find(owner, own);
                    if (c == null) continue; // reported as a missing class
                    // signature-polymorphic JDK methods (MethodHandle.invoke/invokeExact, VarHandle.get/set/...) take any descriptor
                    if ((owner.equals("java/lang/invoke/MethodHandle") || owner.equals("java/lang/invoke/VarHandle")) && polymorphic(owner, name)) continue;
                    if (!hasMember(owner, name + d, true, own, new HashSet<>()) && !callRewrites.contains(owner + "." + name + d) && !callRewrites.contains("*." + name + d)
                            && !(owner.startsWith("net/neoforged/") && callRewrites.contains("@event." + name + d))) mm.add(owner + "." + name + d);
                } else if (in instanceof FieldInsnNode fi) {
                    refs[0]++;
                    String owner = cls(fi.owner), name = member(fi.name), d = desc(fi.desc);
                    type.accept(fi.owner);
                    Cls c = find(owner, own);
                    if (c == null) continue;
                    if (!hasMember(owner, name + ":" + d, false, own, new HashSet<>())) mf.add(owner + "." + name + ":" + d);
                } else if (in instanceof TypeInsnNode ti) {
                    type.accept(ti.desc);
                } else if (in instanceof MultiANewArrayInsnNode ma) {
                    type.accept(ma.desc);
                } else if (in instanceof LdcInsnNode l && l.cst instanceof Type t && t.getSort() == Type.OBJECT) {
                    type.accept(t.getInternalName());
                } else if (in instanceof InvokeDynamicInsnNode indy) {
                    refs[0]++;
                    String lost = lambdaGap(indy, own);
                    if (lost != null) mm.add(lost);
                }
            }
        }
        return refs[0];
    }

    /**
     * A lambda or method reference for an interface that no longer has the method it implements: it links, and the first call of the interface's own method
     * ends in an AbstractMethodError ({@code Interface.name(desc)<implemented by a lambda>}). Null when the interface has it or is not known here.
     */
    private String lambdaGap(InvokeDynamicInsnNode indy, Map<String, Cls> own) {
        if (!indy.bsm.getOwner().equals("java/lang/invoke/LambdaMetafactory") || indy.bsmArgs.length < 3 || !(indy.bsmArgs[0] instanceof Type sam)) return null;
        String owner = cls(Type.getReturnType(indy.desc).getInternalName()), key = member(indy.name) + desc(sam.getDescriptor());
        return find(owner, own) == null || hasMember(owner, key, true, own, new HashSet<>()) ? null : owner + "." + key + "<implemented by a lambda>";
    }

    /**
     * Of these missing methods, the lambdas of an interface of the jar set ({@code own}) whose lost method names a data generation type: the translation
     * takes such methods out on purpose (a mod library's bootstrap callback), and only a mod's own data generation calls them.
     */
    static List<String> generatorLambdas(Set<String> missing, Set<String> own) {
        List<String> out = new ArrayList<>();
        for (String x : missing) {
            int paren = x.indexOf('('), end = x.indexOf("<implemented by a lambda>");
            if (end < 0 || paren < 0 || !own.contains(x.substring(0, x.lastIndexOf('.', paren)))) continue;
            if (org.kylebeep.legacyconnector.loader.transform.RuntimeProviders1201.dataGenerationSignature(x.substring(paren, end))) out.add(x);
        }
        return out;
    }

    private static Cls index(ClassNode k) {
        Cls c = new Cls();
        c.name = k.name;
        c.superName = k.superName;
        c.interfaces = k.interfaces.toArray(new String[0]);
        k.methods.forEach(m -> c.methods.add(m.name + m.desc));
        c.finals(k);
        return c;
    }

    /** Test hook: {@link #lambdaGap} of a call site against these classes. */
    static String lambdaGap(InvokeDynamicInsnNode indy, java.util.Collection<ClassNode> classes) {
        Map<String, Cls> own = new HashMap<>();
        for (ClassNode n : classes) own.put(n.name, index(n));
        return new Gap1201().lambdaGap(indy, own);
    }

    /**
     * A class the game cannot define although every reference links: it extends a class that is final where it runs (a Forge class the layer renames
     * to NeoForge's final one, such as FluidStack), or it overrides a final method of a super class (JVMS 5.4.5). Each is listed with the missing
     * methods, as {@code Super.<final class, extended by Sub>} and {@code Super.name(desc)<final, overridden by Sub>}, so the jar counts as not linking.
     * What the translated jar's access transformer opens ({@code public-f} lines the layer writes for the game's closed classes and final methods) is no gap.
     */
    private void finalChecks(ClassNode n, Map<String, Cls> own, Set<String> mm, Set<String> opened) {
        // a mixin's super class is only what its body compiles against (the target's own super), not a class it extends at run time
        if (n.superName == null || (n.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0 || isMixin(n)) return;
        String self = cls(n.name);
        String sup = cls(n.superName);
        Cls direct = find(sup, own);
        if (direct != null && (direct.access & org.objectweb.asm.Opcodes.ACC_FINAL) != 0 && !direct.name.equals("java/lang/Enum") && !opened.contains(sup))
            mm.add(sup + ".<final class, extended by " + self + ">");
        Set<String> seen = new HashSet<>();
        for (Cls c = direct; c != null && seen.add(c.name); c = c.superName == null ? null : find(cls(c.superName), own)) {
            for (MethodNode m : n.methods) {
                if ((m.access & (org.objectweb.asm.Opcodes.ACC_STATIC | org.objectweb.asm.Opcodes.ACC_PRIVATE)) != 0 || m.name.startsWith("<")) continue;
                String key = member(m.name) + desc(m.desc);
                Integer acc = c.finalMethods.get(key);
                if (acc == null) continue;
                // a package-private final method is overridden only from its own package
                boolean packagePrivate = (acc & (org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_PROTECTED)) == 0;
                if (packagePrivate && !packageOf(c.name).equals(packageOf(self))) continue;
                if (opened.contains(c.name + "." + key)) continue;
                mm.add(c.name + "." + key + "<final, overridden by " + self + ">");
            }
        }
    }

    /** {@link #finalChecks} of {@code n} against the classes given (indexed as the survey indexes a jar): the tool's own test. */
    static Set<String> finalGaps(ClassNode n, List<ClassNode> classes, String accessTransformer) {
        Gap1201 gap = new Gap1201();
        Map<String, Cls> own = new HashMap<>();
        for (ClassNode k : classes) own.put(k.name, index(k));
        Set<String> mm = new TreeSet<>();
        gap.finalChecks(n, own, mm, openedBy(accessTransformer));
        return mm;
    }

    /**
     * What the layer's own access transformer opens for every hosted jar (the records its generated stand-ins extend: ItemPredicate, DimensionType...):
     * the runtime's {@code META-INF/accesstransformer.cfg}, read from the source tree the survey runs in (the Gradle task's working directory).
     */
    private static final Set<String> RUNTIME_OPENED = runtimeOpened();

    private static Set<String> runtimeOpened() {
        Path at = Path.of("src/main/resources/META-INF/accesstransformer.cfg");
        try {
            return Files.isRegularFile(at) ? openedBy(Files.readString(at)) : Set.of();
        } catch (IOException e) {
            return Set.of();
        }
    }

    /**
     * The classes and methods an access transformer takes {@code final} from ({@code public-f net.x.Foo}, {@code protected-f net.x.Foo name(desc)}):
     * {@code net/x/Foo} and {@code net/x/Foo.name(desc)}.
     */
    static Set<String> openedBy(String accessTransformer) {
        Set<String> opened = new HashSet<>();
        if (accessTransformer == null) return opened;
        for (String line : accessTransformer.split("\\R")) {
            int hash = line.indexOf('#');
            String[] t = (hash < 0 ? line : line.substring(0, hash)).trim().split("\\s+");
            if (t.length < 2 || !t[0].endsWith("-f")) continue;
            String owner = t[1].replace('.', '/');
            if (t.length == 2) opened.add(owner);
            else if (t[2].contains("(")) opened.add(owner + "." + t[2]);
        }
        return opened;
    }

    private static String packageOf(String name) {
        int slash = name.lastIndexOf('/');
        return slash < 0 ? "" : name.substring(0, slash);
    }

    /** The methods javac compiles with the call site's own descriptor (JLS 15.12.3): the JVM links them whatever the descriptor says. */
    private static boolean polymorphic(String owner, String name) {
        if (owner.equals("java/lang/invoke/MethodHandle")) return name.equals("invoke") || name.equals("invokeExact");
        return switch (name) {
            case "get", "set", "getVolatile", "setVolatile", "getOpaque", "setOpaque", "getAcquire", "setRelease", "compareAndSet", "compareAndExchange",
                    "compareAndExchangeAcquire", "compareAndExchangeRelease", "weakCompareAndSetPlain", "weakCompareAndSet", "weakCompareAndSetAcquire",
                    "weakCompareAndSetRelease", "getAndSet", "getAndSetAcquire", "getAndSetRelease", "getAndAdd", "getAndAddAcquire", "getAndAddRelease",
                    "getAndBitwiseOr", "getAndBitwiseOrAcquire", "getAndBitwiseOrRelease", "getAndBitwiseAnd", "getAndBitwiseAndAcquire",
                    "getAndBitwiseAndRelease", "getAndBitwiseXor", "getAndBitwiseXorAcquire", "getAndBitwiseXorRelease" -> true;
            default -> false;
        };
    }

    private static void descTypes(String desc, java.util.function.Consumer<String> type) {
        for (Type t : Type.getArgumentTypes(desc)) addType(t, type);
        addType(Type.getReturnType(desc), type);
    }

    private static void addType(Type t, java.util.function.Consumer<String> type) {
        if (t.getSort() == Type.ARRAY) t = t.getElementType();
        if (t.getSort() == Type.OBJECT) type.accept(t.getInternalName());
    }

    /**
     * -Dgap.assumeNative=prefix,prefix: API packages of libraries that have a native 1.21.1 build the pack would install (EMI, REI, The One Probe...) but whose
     * jar this offline run does not have; references to classes under them are not counted as gaps (off by default: it cannot see signature drift).
     */
    private static final String[] ASSUMED_NATIVE = LoaderFlags.GAP_ASSUME_NATIVE.get() == null ? null : LoaderFlags.GAP_ASSUME_NATIVE.get().split(",");

    /** Libraries a mod gets from the game at run time that this offline tool does not index (annotations, logging, Guava, Gson...). */
    private static boolean fmlIndexed;

    private static boolean isLibrary(String name) {
        if (ASSUMED_NATIVE != null) for (String prefix : ASSUMED_NATIVE) if (name.startsWith(prefix)) return true;
        return name.startsWith("com/google/") || name.startsWith("org/slf4j/") || name.startsWith("org/apache/") || name.startsWith("io/netty/")
                || name.startsWith("org/lwjgl/") || name.startsWith("org/joml/") || name.startsWith("it/unimi/") || name.startsWith("com/mojang/")
                || name.startsWith("org/jetbrains/") || name.startsWith("org/objectweb/") || name.startsWith("org/spongepowered/") || name.startsWith("javax/")
                || name.startsWith("com/electronwill/") || name.startsWith("org/openjdk/") || (!fmlIndexed && name.startsWith("net/neoforged/fml/")) || name.startsWith("net/neoforged/bus/")
                || name.startsWith("net/neoforged/neoforgespi/") || name.startsWith("legacyconnector/");
    }
}
