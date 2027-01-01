package org.kylebeep.legacyconnector.loader.transform;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Classes of the NATIVE 1.21.1 mod jars of the mods folder (libraries a translated 1.20.1 mod runs against: Architectury, Curios, GeckoLib...). The migration
 * tables only know Minecraft and NeoForge; where a rewrite depends on what such a library declares today (the parameter types of a functional interface a
 * mod's lambda implements, or the Minecraft class above a library base class a mod extends), the class is read from its jar here. Only the supertypes and
 * method names and descriptors are kept; nothing is loaded or initialised.
 */
public final class NativeClasses1201 {
    private NativeClasses1201() {}

    /** What a native jar says about one of its classes: direct supertypes (super class first) and declared {@code name + descriptor}, in the class file's order. */
    public record Info(List<String> supers, Set<String> methods, boolean isInterface, Set<String> fields, Set<String> statics, Set<String> hidden,
            boolean isPublic) {
        public Info(List<String> supers, Set<String> methods) {
            this(supers, methods, false);
        }

        public Info(List<String> supers, Set<String> methods, boolean isInterface) {
            this(supers, methods, isInterface, null, Set.of(), Set.of(), false);
        }

        /** True when the class declares {@code name + desc} as a method another class may call (not private, package-private, synthetic or a bridge). */
        public boolean callable(String key) {
            return methods.contains(key) && !hidden.contains(key);
        }
    }

    private static volatile List<Path> jars = List.of();
    private static volatile Map<String, Path> index;
    private static final Map<String, Info> CLASSES = new ConcurrentHashMap<>();

    /** The native mod jars of the mods folder (set once per launch by the locator, before any jar is translated). */
    public static void setJars(List<Path> nativeJars) {
        setJars(nativeJars, null);
    }

    /**
     * @param names renames a class file from the names published Fabric mods have (intermediary) to Mojang's, or null. A Fabric mod for 1.21.1 is a native mod too
     *              when Sinytra Connector loads it, but its jar in the mods folder still has those names.
     */
    public static void setJars(List<Path> nativeJars, java.util.function.UnaryOperator<byte[]> names) {
        synchronized (NativeClasses1201.class) {
            jars = List.copyOf(nativeJars);
            renamer = names;
            index = null;
            deepClasses = null;
            deepPackages = null;
            deepRoots = null;
            deepPackages4 = null;
            deepBySimple = null;
            deepNested = null;
            CLASSES.clear();
            NESTED.clear();
        }
    }

    static List<Path> jars() {
        return jars;
    }

    private static volatile java.util.function.UnaryOperator<byte[]> renamer;

    /** A class file of a native jar in Mojang's names (see {@link #setJars(List, java.util.function.UnaryOperator)}). */
    public static byte[] named(byte[] data) {
        var names = renamer;
        if (names == null) return data;
        String text = new String(data, java.nio.charset.StandardCharsets.ISO_8859_1);
        return text.contains("class_") || text.contains("method_") || text.contains("field_") ? names.apply(data) : data;
    }

    /** Whether the entry is a jar the loader takes out of this jar: Fabric's folder counts in a jar that is a Fabric mod only, or for what NeoForge's own list names. */
    public static boolean nestedJar(ZipFile zip, String entry) {
        if (!entry.endsWith(".jar")) return false;
        if (entry.startsWith("META-INF/jarjar/")) return true;
        if (!entry.startsWith("META-INF/jars/")) return false;
        if (zip.getEntry("fabric.mod.json") != null && zip.getEntry("META-INF/neoforge.mods.toml") == null) return true;
        ZipEntry list = zip.getEntry("META-INF/jarjar/metadata.json");
        if (list == null) return false;
        try (var in = zip.getInputStream(list)) {
            for (var jar : com.google.gson.JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("jars"))
                if (jar.getAsJsonObject().get("path").getAsString().equals(entry)) return true;
        } catch (IOException | RuntimeException unreadable) {
            // FML loads nothing from a list it cannot read either
        }
        return false;
    }

    /** Names and sizes of the jars: part of the translation cache key, because a rewrite can depend on a library class. */
    public static String fingerprint() {
        List<String> out = new ArrayList<>();
        for (Path jar : jars) {
            try {
                out.add(jar.getFileName() + ":" + Files.size(jar));
            } catch (IOException e) {
                out.add(String.valueOf(jar.getFileName()));
            }
        }
        Collections.sort(out);
        return String.join(",", out);
    }

    private static Map<String, Path> index() {
        Map<String, Path> i = index;
        if (i != null) return i;
        synchronized (NativeClasses1201.class) {
            if (index != null) return index;
            Map<String, Path> map = new HashMap<>();
            for (Path jar : jars) {
                try (ZipFile zip = new ZipFile(jar.toFile())) {
                    for (var en = zip.entries(); en.hasMoreElements(); ) {
                        String n = en.nextElement().getName();
                        if (n.endsWith(".class") && !n.startsWith("META-INF/")) map.putIfAbsent(n.substring(0, n.length() - 6), jar);
                    }
                } catch (IOException | RuntimeException ignored) {
                    // an unreadable jar is FML's to report
                }
            }
            return index = map;
        }
    }

    /**
     * A package of {@code packages} (internal names, {@code net/foo/bar}) that a top-level native jar of the mods folder also holds, or null. Two modules
     * cannot export one package: a legacy jar holding such a package next to the native one fails the module layer before any mod loads.
     */
    public static String sharedPackage(Collection<String> packages) {
        Set<String> nativePackages = new HashSet<>();
        for (String name : index().keySet()) {
            int at = name.lastIndexOf('/');
            if (at > 0) nativePackages.add(name.substring(0, at));
        }
        for (String p : new java.util.TreeSet<>(packages)) if (nativePackages.contains(p)) return p;
        return null;
    }

    /** The class as its native jar declares it, or null when no native jar of the set holds it. */
    public static Info info(String internalName) {
        Info i = info0(internalName);
        if (TranslationDeps.active()) TranslationDeps.record("native-info", internalName, () -> infoAnswer(i));
        return i;
    }

    /** The answer a translation's dependency file keeps for {@link #info} (see {@link TranslationDeps}). */
    public static String infoAnswer(Info i) {
        if (i == null) return "-";
        List<String> m = new ArrayList<>(i.methods()); // in declared order: a mixin's bare method name means the first one
        // fields, static members and access too: the soft link's call adapter judges by them
        List<String> extra = new ArrayList<>();
        if (i.fields() != null) extra.addAll(i.fields());
        for (String k : i.statics()) extra.add("!" + k);
        for (String k : i.hidden()) extra.add("-" + k);
        Collections.sort(extra);
        return TranslationDeps.digest(String.join(",", i.supers()) + "|" + String.join(",", m) + (i.isInterface() ? "|I" : "") + (i.isPublic() ? "|P" : "") + "|" + String.join(",", extra)) + ":" + i.supers().size() + ":" + m.size();
    }

    /** The current answer to a recorded question of kind {@code native-info}, {@code native-presence} or {@code native-libpkg}; null for another kind. */
    public static String answer(String kind, String internalName) {
        return switch (kind) {
            case "native-info" -> infoAnswer(info0(internalName));
            case "native-declared" -> infoAnswer(declared0(internalName));
            case "native-calls" -> String.valueOf(calls0(internalName));
            case "native-callers" -> callersOf(internalName).toString();
            case "native-presence" -> String.valueOf(presence0(internalName));
            case "native-libpkg" -> String.valueOf(inLibraryPackage0(internalName));
            case "native-moved" -> String.valueOf(moved0(internalName));
            case "native-nowhere" -> String.valueOf(nowhere0(internalName));
            case "native-overwrites" -> NativeOverwrites1201.answer(internalName);
            // not null: that reads as "nothing there", which may be what was recorded
            default -> throw new IllegalArgumentException("no answer for " + kind);
        };
    }

    private static Info info0(String internalName) {
        Info known = CLASSES.get(internalName);
        if (known != null) return known;
        if (jars.isEmpty()) return null;
        Path jar = index().get(internalName);
        if (jar == null) return null;
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            ZipEntry e = zip.getEntry(internalName + ".class");
            if (e == null) return null;
            Info info;
            try (InputStream in = zip.getInputStream(e)) {
                info = read(in);
            }
            CLASSES.put(internalName, info);
            return info;
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
    }

    /** Where a class of a jar-in-jar library sits. */
    private record Nested(Path jar, String entry) {}

    private static volatile Map<String, Nested> deepNested;
    private static final Map<String, Info> NESTED = new ConcurrentHashMap<>();

    /**
     * As {@link #info}, also for a class of a jar inside a native jar: Sodium, for one, ships its classes that way. Kept apart from {@link #info}, whose
     * callers take a null for "not a library class the mod links against".
     */
    public static Info declared(String internalName) {
        Info i = declared0(internalName);
        if (TranslationDeps.active()) TranslationDeps.record("native-declared", internalName, () -> infoAnswer(i));
        return i;
    }

    private static Info declared0(String internalName) {
        Info top = info0(internalName);
        if (top != null || jars.isEmpty()) return top;
        Info known = NESTED.get(internalName);
        if (known != null) return known;
        try {
            byte[] b = nestedBytes(internalName);
            if (b == null) return null;
            Info info = read(new java.io.ByteArrayInputStream(b));
            NESTED.put(internalName, info);
            return info;
        } catch (IOException | RuntimeException ignored) {
            return null; // unreadable: nothing is known about the class
        }
    }

    private static byte[] nestedBytes(String internalName) throws IOException {
        deepIndex();
        Nested at = deepNested.get(internalName);
        if (at == null) return null;
        try (ZipFile zip = new ZipFile(at.jar().toFile()); var in = new java.util.zip.ZipInputStream(zip.getInputStream(zip.getEntry(at.entry())))) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) if (e.getName().equals(internalName + ".class")) return in.readAllBytes();
        }
        return null;
    }

    /**
     * Whether {@code method} ({@code name + desc}) of a library class calls or accesses {@code member} ({@code Lowner;name(desc)}, {@code Lowner;name:desc};
     * owner and descriptor may be left out). True as well when that cannot be told: only a method that was read answers false.
     */
    public static boolean calls(String internalName, String method, String member) {
        String question = internalName + " " + method + " " + member;
        boolean answer = calls0(question);
        if (TranslationDeps.active()) TranslationDeps.record("native-calls", question, () -> String.valueOf(answer));
        return answer;
    }

    private static final java.util.regex.Pattern MEMBER = java.util.regex.Pattern.compile("^(?:L([^;]+);)?([A-Za-z0-9_$<>]+)(?:(\\(.*)|:(.+))?$");

    private static boolean calls0(String question) {
        String[] q = question.split(" ", 3);
        Set<String> declared = new HashSet<>();
        Set<String> callers = callers0(q[0], q[2], declared);
        return callers == null || !declared.contains(q[1]) || callers.contains(q[1]);
    }

    /** The methods ({@code name + desc}) of a library class that call or access {@code member} (as in {@link #calls}); empty when it cannot be told. */
    public static Set<String> callers(String internalName, String member) {
        String question = internalName + " " + member;
        Set<String> answer = callersOf(question);
        if (TranslationDeps.active()) TranslationDeps.record("native-callers", question, () -> answer.toString());
        return answer;
    }

    private static Set<String> callersOf(String question) {
        String[] q = question.split(" ", 2);
        Set<String> callers = callers0(q[0], q[1], new HashSet<>());
        return callers == null ? Set.of() : callers;
    }

    /** The callers in order of their names, {@code declared} filled with every method of the class; null when the class or the member's form is not known. */
    private static Set<String> callers0(String internalName, String called, Set<String> declared) {
        java.util.regex.Matcher member = MEMBER.matcher(called);
        if (!member.matches() || jars.isEmpty()) return null;
        String owner = member.group(1), name = member.group(2), desc = member.group(3) != null ? member.group(3) : member.group(4);
        Set<String> callers = new java.util.TreeSet<>();
        try {
            Path jar = index().get(internalName);
            byte[] b;
            if (jar == null) b = nestedBytes(internalName);
            else try (ZipFile zip = new ZipFile(jar.toFile()); InputStream in = zip.getInputStream(zip.getEntry(internalName + ".class"))) {
                b = in.readAllBytes();
            }
            if (b == null) return null;
            new ClassReader(named(b)).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String method, String descriptor, String signature, String[] exceptions) {
                    declared.add(method + descriptor);
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String o, String n, String d, boolean isInterface) {
                            note(o, n, d);
                        }

                        @Override
                        public void visitFieldInsn(int opcode, String o, String n, String d) {
                            note(o, n, d);
                        }

                        private void note(String o, String n, String d) {
                            if (n.equals(name) && (owner == null || owner.equals(o)) && (desc == null || desc.equals(d))) callers.add(method + descriptor);
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
        return callers;
    }

    private static Info read(InputStream in) throws IOException {
        List<String> supers = new ArrayList<>(3);
        Set<String> methods = new java.util.LinkedHashSet<>(), fields = new HashSet<>(), statics = new HashSet<>(), hidden = new HashSet<>();
        boolean[] iface = {false}, open = {false};
        new ClassReader(named(in.readAllBytes())).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
                iface[0] = (access & Opcodes.ACC_INTERFACE) != 0;
                open[0] = (access & Opcodes.ACC_PUBLIC) != 0;
                if (superName != null) supers.add(superName);
                if (interfaces != null) Collections.addAll(supers, interfaces);
            }

            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                methods.add(name + descriptor);
                note(access, name + descriptor);
                return null;
            }

            @Override
            public org.objectweb.asm.FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                fields.add(name + ":" + descriptor);
                note(access, name + ":" + descriptor);
                return null;
            }

            private void note(int access, String key) {
                if ((access & Opcodes.ACC_STATIC) != 0) statics.add(key);
                if ((access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED)) == 0 || (access & (Opcodes.ACC_SYNTHETIC | Opcodes.ACC_BRIDGE)) != 0) hidden.add(key);
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return new Info(List.copyOf(supers), Collections.unmodifiableSet(methods), iface[0], Set.copyOf(fields), Set.copyOf(statics), Set.copyOf(hidden), open[0]);
    }

    /** {@code name + descriptor} of the methods the class declares, or null when no native jar of the set holds it. */
    public static Set<String> methods(String internalName) {
        Info i = info(internalName); // recorded by info
        return i == null ? null : i.methods();
    }

    private static volatile Set<String> deepClasses;
    private static volatile Set<String> deepPackages;
    private static volatile Set<String> deepPackages4;
    /**
     * First package segments a native jar owns as a library root: it has a class in a package shallower than three segments under it ({@code appeng/core/AppEng}:
     * AE2 keeps its packages two deep, so {@link #packagePrefix} never covers them). Domain-style roots ({@code com}, {@code net}, {@code org}...) do not count:
     * a shallow class there ({@code org/json/JSONObject} in a nested jar) says nothing about the rest of the root.
     */
    private static volatile Set<String> deepRoots;

    private static void deepIndex() {
        if (deepClasses != null) return;
        synchronized (NativeClasses1201.class) {
            if (deepClasses != null) return;
            Map<String, Nested> nested = new HashMap<>();
            Set<String> classes = new HashSet<>(), packages = new HashSet<>(), packages4 = new HashSet<>(), roots = new HashSet<>();
            for (Path jar : jars) {
                Map<String, String> own = new HashMap<>();
                Set<String> ids = new HashSet<>();
                try (ZipFile zip = new ZipFile(jar.toFile())) {
                    for (var en = zip.entries(); en.hasMoreElements(); ) {
                        ZipEntry e = en.nextElement();
                        String n = e.getName();
                        if (n.endsWith(".class") && !n.startsWith("META-INF/")) addDeep(n, classes, own, packages4, roots);
                        else if (MOD_FILES.contains(n)) addIds(n, zip.getInputStream(e).readAllBytes(), ids);
                        else if (nestedJar(zip, n)) {
                            try (var zin = new java.util.zip.ZipInputStream(zip.getInputStream(e))) {
                                Nested at = new Nested(jar, n);
                                Map<String, String> ownNested = new HashMap<>();
                                Set<String> idsNested = new HashSet<>();
                                for (ZipEntry ne; (ne = zin.getNextEntry()) != null; ) {
                                    String nn = ne.getName();
                                    if (MOD_FILES.contains(nn)) addIds(nn, zin.readAllBytes(), idsNested);
                                    if (!nn.endsWith(".class") || nn.startsWith("META-INF/")) continue;
                                    addDeep(nn, classes, ownNested, packages4, roots);
                                    nested.putIfAbsent(nn.substring(0, nn.length() - 6), at);
                                }
                                addOwn(ownNested, idsNested, packages);
                            }
                        }
                    }
                } catch (IOException | RuntimeException ignored) {
                    // an unreadable jar is FML's to report
                }
                addOwn(own, ids, packages);
            }
            deepNested = nested;
            deepPackages = packages;
            deepPackages4 = packages4;
            deepRoots = roots;
            deepClasses = classes;
        }
    }

    private static final Set<String> MOD_FILES = Set.of("META-INF/neoforge.mods.toml", "fabric.mod.json");

    /** The mod ids a jar's own description declares, as a package segment would spell them. */
    private static void addIds(String file, byte[] data, Set<String> ids) {
        String text = new String(data, java.nio.charset.StandardCharsets.UTF_8);
        try {
            if (file.endsWith(".toml")) for (String id : org.kylebeep.legacyconnector.loader.ModsToml.modIds(text)) ids.add(segment(id));
            else ids.add(segment(com.google.gson.JsonParser.parseString(text).getAsJsonObject().get("id").getAsString()));
        } catch (RuntimeException ignored) {
            // a description nobody can read is the platform's to report; the packages are judged without the id
        }
    }

    private static String segment(String s) {
        return s.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    /** One jar's packages: the three segments whole when the third is the jar's own mod id ({@code net/author/lib} of the mod lib, with classes in its api alone). */
    private static void addOwn(Map<String, String> own, Set<String> ids, Set<String> packages) {
        own.forEach((three, answersFor) -> packages.add(ids.contains(segment(three.substring(three.lastIndexOf('/') + 1))) ? three : answersFor));
    }

    /** @param own what one jar answers for, by the first three segments of its packages: the fourth too while all its classes there share it */
    private static void addDeep(String entry, Set<String> classes, Map<String, String> own, Set<String> packages4, Set<String> roots) {
        String name = entry.substring(0, entry.length() - 6);
        classes.add(name);
        String pkg = packagePrefix(name);
        if (pkg != null) {
            String four = packagePrefix(name, 4);
            own.merge(pkg, four == null ? pkg : four, (a, b) -> a.equals(b) ? a : pkg);
        }
        else {
            String root = libraryRoot(name);
            if (root != null) roots.add(root);
        }
        String pkg4 = packagePrefix(name, 4);
        if (pkg4 != null) packages4.add(pkg4);
    }

    /** The first {@code segments} package segments of a class name, or null for a class in a shallower package. */
    static String packagePrefix(String internalName, int segments) {
        int at = -1;
        for (int i = 0; i < segments; i++) {
            at = internalName.indexOf('/', at + 1);
            if (at < 0) return null;
        }
        return internalName.substring(0, at);
    }

    /**
     * Whether a class sits in a package of an installed native library, judged one segment deeper than {@link #presence}: a class of a package with four or more
     * segments must share its first four with a native class ({@code net/blay09/mods/balm} does not cover {@code net/blay09/mods/waystones}, nor
     * {@code dev/latvian/mods/rhino} {@code dev/latvian/mods/kubejs}: one author's mods share three segments). A shallower class falls back to {@link #presence}.
     */
    public static boolean inLibraryPackage(String internalName) {
        boolean r = inLibraryPackage0(internalName);
        if (TranslationDeps.active()) TranslationDeps.record("native-libpkg", internalName, () -> String.valueOf(r));
        return r;
    }

    private static boolean inLibraryPackage0(String internalName) {
        if (jars.isEmpty()) return false;
        deepIndex();
        if (deepClasses.contains(internalName)) return true;
        if (platformHas(internalName)) return false;
        String pkg4 = packagePrefix(internalName, 4);
        if (pkg4 != null) return deepPackages4.contains(pkg4);
        return presence0(internalName) != null;
    }

    /** {@link #platformHas}' answers; a test without the game's libraries on its class path writes them here. */
    static final Map<String, Boolean> PLATFORM = new ConcurrentHashMap<>();

    /** Whether the loader's own class path (the platform's libraries) has the class: such a class is never judged by a native jar's bundled copy. */
    static boolean platformHas(String internalName) {
        if (internalName.startsWith("net/minecraft/") || internalName.startsWith("com/mojang/")) return false; // judged by the member index
        return PLATFORM.computeIfAbsent(internalName, n -> {
            ClassLoader cl = NativeClasses1201.class.getClassLoader();
            return cl != null && cl.getResource(n + ".class") != null;
        });
    }

    /** The first three package segments ({@code fuzs/puzzleslib/api}), or null for a class in a shallower package. */
    static String packagePrefix(String internalName) {
        int a = internalName.indexOf('/');
        int b = a < 0 ? -1 : internalName.indexOf('/', a + 1);
        int c = b < 0 ? -1 : internalName.indexOf('/', b + 1);
        return c < 0 ? null : internalName.substring(0, c);
    }

    /**
     * Whether a class exists in the native mod jars (jar-in-jar included): TRUE or FALSE when the class sits in a package of a library that is installed (a
     * native jar has classes under its first three package segments, in more than one package there or in the fourth segment's, or the third is its mod id),
     * null when no native jar covers that package, so nothing is known about it.
     */
    public static Boolean presence(String internalName) {
        Boolean r = presence0(internalName);
        if (TranslationDeps.active()) TranslationDeps.record("native-presence", internalName, () -> String.valueOf(r));
        return r;
    }

    private static Boolean presence0(String internalName) {
        if (jars.isEmpty()) return null;
        deepIndex();
        if (deepClasses.contains(internalName)) return Boolean.TRUE;
        // a library the platform itself ships (Apache Commons, Guava...) is there whatever a native jar bundles of it: Iris carries commons-collections4
        // in a nested jar, which made org/apache/commons a "native" package and every commons-lang3 class absent, stubbed to throw
        if (platformHas(internalName)) return Boolean.TRUE;
        // the layer supplies its own classes, and they are in none of these jars
        if (internalName.startsWith("org/kylebeep/legacyconnector/") || internalName.startsWith("legacyconnector/")) return null;
        String pkg = packagePrefix(internalName);
        if (pkg != null) {
            // a jar answers for the packages it has: net/blay09/mods/balm is not gone waystones, and Extras (org/kylebeep/legacyconnector/extras) not the layer
            String pkg4 = packagePrefix(internalName, 4);
            if (deepPackages.contains(pkg) || pkg4 != null && deepPackages.contains(pkg4)) return inPlainJar(internalName) ? Boolean.TRUE : Boolean.FALSE;
            // a package the native library dropped under a root it owns (appeng/helpers/iface/PatternProviderLogic: AE2 19 moved it to
            // appeng/helpers/patternprovider): missing too, as a shallow class of that root is
            String root = ownRoot(internalName);
            return root != null && deepRoots.contains(root) ? Boolean.FALSE : null;
        }
        // a class in a shallow package (appeng/capabilities/Capabilities) is judged by the library root it sits under
        String root = libraryRoot(internalName);
        return root != null && deepRoots.contains(root) ? Boolean.FALSE : null;
    }

    /** Roots whose classes the layer, the loader or the JDK supplies, or that the member index judges: never answered by {@link #nowhere}. */
    private static final List<String> SUPPLIED = List.of("java/", "javax/", "jdk/", "sun/", "com/sun/", "org/w3c/", "org/xml/", "net/minecraft/", "com/mojang/",
            "net/minecraftforge/", "net/neoforged/", "cpw/mods/", "org/spongepowered/", "com/llamalad7/mixinextras/", "org/kylebeep/", "legacyconnector/");

    /** Classes every game has: a process that does not see them does not see the platform's libraries. */
    static final List<String> GAME_LIBRARIES = List.of("org/joml/Matrix4f", "it/unimi/dsi/fastutil/objects/Object2IntMap");

    /**
     * Whether a class that {@link #presence} cannot judge is in no jar of the game at all: no native jar shares its package, and neither the platform nor the
     * layer supplies it, nor a jar without mods of its own ({@link #setPlainJars}). The caller has asked the legacy jars. False when this process does not see
     * the platform's libraries or knows no native jar.
     */
    static boolean nowhere(String internalName) {
        boolean r = nowhere0(internalName);
        if (TranslationDeps.active()) TranslationDeps.record("native-nowhere", internalName, () -> String.valueOf(r));
        return r;
    }

    private static List<Path> plainJars = List.of();
    private static Set<String> plainClasses;

    /** The jars of the mods folder that hold no mod themselves but are loaded all the same: Kotlin for Forge is a jar of jars, the Kotlin library among them. */
    public static synchronized void setPlainJars(List<Path> list) {
        plainJars = List.copyOf(list);
        plainClasses = null;
    }

    private static synchronized boolean inPlainJar(String internalName) {
        if (plainClasses == null) {
            Set<String> names = new HashSet<>();
            for (Path jar : plainJars) {
                try (var in = new java.util.zip.ZipInputStream(new java.io.BufferedInputStream(java.nio.file.Files.newInputStream(jar)))) {
                    plainClasses(in, names);
                } catch (IOException | RuntimeException ignored) {
                    // not a readable jar; FML reports it
                }
            }
            plainClasses = names;
        }
        return plainClasses.contains(internalName);
    }

    private static void plainClasses(java.util.zip.ZipInputStream in, Set<String> names) throws IOException {
        for (java.util.zip.ZipEntry e; (e = in.getNextEntry()) != null; ) {
            String n = e.getName();
            if (n.endsWith(".class")) names.add(n.substring(0, n.length() - 6));
            else if (n.endsWith(".jar")) plainClasses(new java.util.zip.ZipInputStream(in), names);
        }
    }

    private static boolean nowhere0(String internalName) {
        if (jars.isEmpty() || internalName.indexOf('/') < 0) return false;
        for (String root : SUPPLIED) if (internalName.startsWith(root)) return false;
        for (String library : GAME_LIBRARIES) if (!platformHas(library)) return false;
        return presence0(internalName) == null && !inPlainJar(internalName);
    }

    private static final Set<String> DOMAIN_ROOTS = Set.of("java", "javax", "jdk", "sun", "kotlin", "scala", "info", "team", "mods", "games");

    /** The first package segment of a class when it can be a library's own root (not a domain such as com, net, org, io, dev), at any depth. */
    static String ownRoot(String internalName) {
        int a = internalName.indexOf('/');
        if (a < 0) return null;
        String root = internalName.substring(0, a);
        return root.length() > 3 && !DOMAIN_ROOTS.contains(root) ? root : null;
    }

    /** The first package segment of a class in a package shallower than three segments, when it can be a library's own root (not a domain such as com, net, org, io, dev). */
    static String libraryRoot(String internalName) {
        int a = internalName.indexOf('/');
        if (a < 0 || packagePrefix(internalName) != null) return null;
        String root = internalName.substring(0, a);
        return root.length() > 3 && !DOMAIN_ROOTS.contains(root) ? root : null;
    }

    private static volatile Map<String, List<String>> deepBySimple;

    /**
     * Where the native build keeps a class it no longer has under that name: a class absent from the native jars ({@link #presence} FALSE) whose simple name
     * (inner classes included, {@code Materials$ANArmorMaterial}) is declared by exactly one native class under the same first three package segments, the
     * same library's own packages ({@code com/hollingsworth/arsnouveau}: Ars Nouveau 5 moved {@code api/perk/ArmorPerkHolder} to
     * {@code common/items/data/ArmorPerkHolder}). Null when the class is present, its package is unknown, or the name is missing or ambiguous there.
     */
    public static String moved(String internalName) {
        String r = moved0(internalName);
        if (TranslationDeps.active()) TranslationDeps.record("native-moved", internalName, () -> String.valueOf(r));
        return r;
    }

    private static String moved0(String internalName) {
        if (!Boolean.FALSE.equals(presence0(internalName))) return null;
        String pkg = packagePrefix(internalName);
        Map<String, List<String>> by = deepBySimple;
        if (by == null) {
            synchronized (NativeClasses1201.class) {
                if (deepBySimple == null) {
                    Map<String, List<String>> map = new HashMap<>();
                    for (String c : deepClasses) {
                        String p = packagePrefix(c);
                        if (p != null) map.computeIfAbsent(p + "|" + c.substring(c.lastIndexOf('/') + 1), k -> new ArrayList<>(1)).add(c);
                    }
                    deepBySimple = map;
                }
                by = deepBySimple;
            }
        }
        List<String> found = by.get(pkg + "|" + internalName.substring(internalName.lastIndexOf('/') + 1));
        return found != null && found.size() == 1 ? found.get(0) : null;
    }
}
