package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;

/** What a mod's jar holds beside its own classes is there as LaunchWrapper's class loader gave it, on the Java that runs the game. */
class BundledClassesTest {
    private static final String EXTRA = "legacyconnector_extra/";

    @TempDir Path temp;

    /** A class whose method makes one of each of {@code news} and loads {@code texts}. */
    private static byte[] type(String name, List<String> news, String... texts) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "use", "()V", null, null);
        m.visitCode();
        for (String n : news) {
            m.visitTypeInsn(Opcodes.NEW, n);
            m.visitInsn(Opcodes.POP);
        }
        for (String t : texts) {
            m.visitLdcInsn(t);
            m.visitInsn(Opcodes.POP);
        }
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        return w.toByteArray();
    }

    private static byte[] zip(Map<String, byte[]> entries) throws Exception {
        var bytes = new ByteArrayOutputStream();
        try (JarOutputStream out = new JarOutputStream(bytes)) {
            for (var e : entries.entrySet()) {
                out.putNextEntry(new JarEntry(e.getKey()));
                out.write(e.getValue());
                out.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    private LegacyJar jar(String file, LegacyVersion version, Map<String, byte[]> entries) throws Exception {
        LegacyJar jar = new LegacyJar(Files.write(temp.resolve(file), zip(entries)));
        jar.version = version;
        return jar;
    }

    private Map<String, byte[]> translated(LegacyVersion version, Map<String, byte[]> mine, Map<String, byte[]> library) throws Exception {
        return translated(new ShimIndex(Map.of()), version, mine, library);
    }

    private Map<String, byte[]> translated(ShimIndex shim, LegacyVersion version, Map<String, byte[]> mine, Map<String, byte[]> library) throws Exception {
        LegacyJarTransformer transformer = new LegacyJarTransformer(shim, getClass().getClassLoader());
        PeerClasses peers = new PeerClasses();
        if (!library.isEmpty()) peers.add(transformer.scan(jar("library.jar", version, library)));
        Path output = temp.resolve("translated.jar");
        transformer.transform(jar("mine.jar", version, mine), output, peers.classes());
        Map<String, byte[]> out = new LinkedHashMap<>();
        // as the game's Java opens it, which would take a versioned copy
        try (JarFile zip = new JarFile(output.toFile(), false, JarFile.OPEN_READ, Runtime.version())) {
            for (var e : zip.stream().filter(e -> !e.isDirectory()).toList()) out.put(e.getName(), zip.getInputStream(e).readAllBytes());
        }
        return out;
    }

    /** {@code [made classes..., texts...]} of the class's {@code use}. */
    private static List<String> uses(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        var use = node.methods.stream().filter(m -> m.name.equals("use")).findFirst().orElseThrow();
        List<String> out = new java.util.ArrayList<>();
        for (var i : use.instructions) if (i instanceof TypeInsnNode t) out.add(t.desc);
        for (var i : use.instructions) if (i instanceof LdcInsnNode l) out.add(String.valueOf(l.cst));
        return out;
    }

    private static String only(java.util.Set<String> names, String end) {
        var found = names.stream().filter(n -> n.endsWith(end)).collect(Collectors.toList());
        assertEquals(1, found.size(), end + " in " + names);
        return found.get(0);
    }

    @ParameterizedTest
    @EnumSource(value = LegacyVersion.class, names = {"V1_7_10", "V1_12_2"})
    void aBundledLibraryClassTheGamesCopyLacksStays(LegacyVersion version) throws Exception {
        String here = "com/google/gson/Gson", gone = "com/google/gson/GoneSince", through = "com/google/gson/internal/GoneToo", text = "com/google/gson/GoneByName",
                unasked = "com/google/gson/GoneUnasked";
        assertNotNull(getClass().getClassLoader().getResource(here + ".class"), "the test's own library");
        var mine = new LinkedHashMap<String, byte[]>();
        mine.put("mod/Mine.class", type("mod/Mine", List.of(here, gone), text.replace('/', '.')));
        mine.put(here + ".class", type(here, List.of()));
        mine.put(gone + ".class", type(gone, List.of(here, through)));
        for (String n : List.of(through, text, unasked)) mine.put(n + ".class", type(n, List.of()));
        var out = translated(version, mine, Map.of());
        assertTrue(out.keySet().stream().noneMatch(n -> n.startsWith("com/google/")), "the packages are the game's: " + out.keySet());
        assertTrue(out.keySet().stream().noneMatch(n -> n.endsWith("/Gson.class") || n.endsWith("/GoneUnasked.class")), out.keySet().toString());
        String moved = only(out.keySet(), "/" + gone + ".class").replace(".class", "");
        assertTrue(moved.startsWith(EXTRA), moved);
        String root = moved.substring(0, moved.length() - gone.length());
        assertEquals(List.of(here, moved, (root + text).replace('/', '.')), uses(out.get("mod/Mine.class")));
        assertEquals(List.of(here, root + through), uses(out.get(moved + ".class")));
        assertTrue(out.containsKey(root + through + ".class") && out.containsKey(root + text + ".class"));
    }

    /** A class whose {@code use} calls static methods without or with one argument; {@code calls}: owner, name, descriptor. */
    private static byte[] calling(String name, String... calls) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "use", "()V", null, null);
        m.visitCode();
        for (int i = 0; i < calls.length; i += 3) {
            if (!calls[i + 2].startsWith("()")) m.visitInsn(Opcodes.ACONST_NULL);
            m.visitMethodInsn(Opcodes.INVOKESTATIC, calls[i], calls[i + 1], calls[i + 2], false);
            m.visitInsn(Opcodes.POP);
        }
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        return w.toByteArray();
    }

    private static List<String> calls(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        List<String> out = new java.util.ArrayList<>();
        for (var m : node.methods) for (var i : m.instructions) if (i instanceof org.objectweb.asm.tree.MethodInsnNode c && c.getOpcode() == Opcodes.INVOKESTATIC) out.add(c.owner + "." + c.name + c.desc);
        return out;
    }

    private static final String GUAVA = "com/google/common/", COMPAT = "org/kylebeep/legacyconnector/compat/jdk/GuavaCompat";

    /** Guava 18 to 33: {@code Objects.toStringHelper} is {@code MoreObjects}', and the shim has {@code TreeTraverser}. A jar that brings its own Guava calls the same. */
    @ParameterizedTest
    @EnumSource(value = LegacyVersion.class, names = {"V1_7_10", "V1_12_2"})
    void aBundledClassTheLayerHasAnotherForLeadsThere(LegacyVersion version) throws Exception {
        String helper = GUAVA + "base/Objects$ToStringHelper", now = GUAVA + "base/MoreObjects$ToStringHelper", tree = GUAVA + "collect/TreeTraverser";
        String inShim = version.shimPrefix() + tree;
        assertNotNull(getClass().getClassLoader().getResource(now + ".class"), "the test's own library");
        var shim = new ShimIndex(Map.of(inShim, new org.kylebeep.legacyconnector.loader.shim.ClassInfo(inShim, "java/lang/Object", List.of(), Opcodes.ACC_PUBLIC)));
        var mine = new LinkedHashMap<String, byte[]>();
        mine.put("mod/Mine.class", calling("mod/Mine", GUAVA + "base/Objects", "toStringHelper", "(Ljava/lang/Object;)L" + helper + ";",
                GUAVA + "io/Files", "fileTreeTraverser", "()L" + tree + ";"));
        mine.put("mod/Names.class", type("mod/Names", List.of(helper, tree)));
        for (String n : List.of(GUAVA + "base/Objects", helper, helper + "$ValueHolder", tree, tree + "$1")) mine.put(n + ".class", type(n, List.of()));
        var out = translated(shim, version, mine, Map.of());
        assertTrue(out.keySet().stream().noneMatch(n -> n.contains("com/google/")), out.keySet().toString());
        assertEquals(List.of(now, inShim), uses(out.get("mod/Names.class")));
        var calls = calls(out.get("mod/Mine.class"));
        assertEquals(GUAVA + "base/MoreObjects.toStringHelper(Ljava/lang/Object;)L" + now + ";", calls.get(0));
        assertTrue(calls.get(1).startsWith(COMPAT + ".fileTreeTraverser") && calls.get(1).endsWith("()L" + inShim + ";"), calls.toString());
    }

    /** Nothing of today's Guava stands for {@code CheckedFuture}, so the jar's is kept for its own futures; the methods that made one are gone all the same. */
    @ParameterizedTest
    @CsvSource({"V1_7_10, false", "V1_7_10, true", "V1_12_2, false", "V1_12_2, true"})
    void theCallsThatNameAKeptClassAreStillRedirected(LegacyVersion version, boolean fromAnotherJar) throws Exception {
        String future = GUAVA + "util/concurrent/CheckedFuture", futures = GUAVA + "util/concurrent/Futures";
        byte[] caller = calling("mod/Mine", futures, "immediateCheckedFuture", "(Ljava/lang/Object;)L" + future + ";",
                futures, "immediateFailedCheckedFuture", "(Ljava/lang/Exception;)L" + future + ";");
        var bundle = new LinkedHashMap<String, byte[]>();
        bundle.put("lib/Own.class", type("lib/Own", List.of(future)));
        bundle.put(future + ".class", type(future, List.of()));
        var mine = new LinkedHashMap<String, byte[]>();
        mine.put("mod/Mine.class", caller);
        if (!fromAnotherJar) mine.putAll(bundle);
        var out = translated(version, mine, fromAnotherJar ? bundle : Map.of());
        assertEquals(List.of(COMPAT + ".immediateCheckedFuture(Ljava/lang/Object;)L" + GUAVA + "util/concurrent/ListenableFuture;",
                COMPAT + ".immediateFailedCheckedFuture(Ljava/lang/Exception;)L" + GUAVA + "util/concurrent/ListenableFuture;"), calls(out.get("mod/Mine.class")));
        if (!fromAnotherJar) assertEquals(List.of(only(out.keySet(), "/" + future + ".class").replace(".class", "")), uses(out.get("lib/Own.class")));
    }

    /** One jar has the class, another names it: both were on one class path. */
    @ParameterizedTest
    @EnumSource(value = LegacyVersion.class, names = {"V1_7_10", "V1_12_2"})
    void aLibraryClassTheGamesCopyLacksIsFoundFromAnotherJar(LegacyVersion version) throws Exception {
        String here = "org/apache/commons/lang3/StringUtils", added = "org/apache/commons/lang3/AddedByAMod", inner = "org/apache/commons/lang3/AddedToo";
        assertNotNull(getClass().getClassLoader().getResource(here + ".class"), "the test's own library");
        var library = new LinkedHashMap<String, byte[]>();
        library.put(added + ".class", type(added, List.of(here, inner)));
        library.put(inner + ".class", type(inner, List.of()));
        var uses = uses(translated(version, Map.of("mod/Mine.class", type("mod/Mine", List.of(added, here), added.replace('/', '.'))), library).get("mod/Mine.class"));
        var kept = translated(version, library, Map.of());
        String moved = only(kept.keySet(), "/" + added + ".class").replace(".class", "");
        assertTrue(moved.startsWith(EXTRA), moved);
        String root = moved.substring(0, moved.length() - added.length());
        assertEquals(List.of(here, root + inner), uses(kept.get(moved + ".class")));
        assertTrue(uses.get(0).startsWith(EXTRA) && uses.get(0).endsWith("/" + added), uses.toString());
        assertEquals(List.of(here, uses.get(0).replace('/', '.')), uses.subList(1, 3));
        // a whole copy of the library keeps only what somebody names
        library.put(here + ".class", type(here, List.of()));
        assertTrue(translated(version, library, Map.of()).keySet().stream().noneMatch(n -> n.contains("commons/lang3")));
    }

    @ParameterizedTest
    @EnumSource(value = LegacyVersion.class, names = {"V1_7_10", "V1_12_2"})
    void aNestedJarIsUnpackedAndStillAFile(LegacyVersion version) throws Exception {
        byte[] nested = zip(Map.of("other/Library.class", type("other/Library", List.of())));
        var out = translated(version, Map.of("mod/Mine.class", type("mod/Mine", List.of("other/Library")), "META-INF/libs/library.jar", nested), Map.of());
        assertTrue(out.containsKey("other/Library.class"));
        assertArrayEquals(nested, out.get("META-INF/libs/library.jar"));
    }

    private static final int NOW = JarFile.runtimeVersion().feature();
    private static final String COPIES = "META-INF/versions/";

    private static byte[] text(String s) {
        return s.getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    /** {@code pack/Mine} outside the folder, for Java 9, this one and the next; {@code OnlyNine} and {@code OnlyLater} have no file outside it. */
    private static Map<String, byte[]> copies(String pack) {
        var jar = new LinkedHashMap<String, byte[]>();
        // the highest first: neither the first nor the last file of the archive is the answer
        jar.put(COPIES + NOW + "/" + pack + "/Mine.class", type(pack + "/Mine", List.of(), "now"));
        jar.put(COPIES + (NOW + 1) + "/" + pack + "/Mine.class", type(pack + "/Mine", List.of(), "later"));
        jar.put(COPIES + (NOW + 1) + "/" + pack + "/OnlyLater.class", type(pack + "/OnlyLater", List.of()));
        jar.put(COPIES + "9/" + pack + "/Mine.class", type(pack + "/Mine", List.of(), "nine"));
        jar.put(COPIES + "9/" + pack + "/OnlyNine.class", type(pack + "/OnlyNine", List.of(), "nine"));
        jar.put(COPIES + "9/module-info.class", type("module-info", List.of()));
        jar.put(pack + "/Mine.class", type(pack + "/Mine", List.of(), "base"));
        jar.put(pack + "/Plain.class", type(pack + "/Plain", List.of(), "base"));
        return jar;
    }

    /** The files with a manifest that has {@code line}, before or after them. */
    private static Map<String, byte[]> withManifest(String line, boolean last, Map<String, byte[]> files) {
        var jar = new LinkedHashMap<String, byte[]>();
        byte[] manifest = text("Manifest-Version: 1.0\n" + line + "\n");
        if (!last) jar.put(JarFile.MANIFEST_NAME, manifest);
        jar.putAll(files);
        if (last) jar.put(JarFile.MANIFEST_NAME, manifest);
        return jar;
    }

    /** What {@code use} of the class loads when Java itself opens the jar; null when it has no such class. */
    private List<String> asJavaReadsIt(Map<String, byte[]> jar, String name) throws Exception {
        try (JarFile zip = new JarFile(Files.write(temp.resolve("java.jar"), zip(jar)).toFile(), false, JarFile.OPEN_READ, JarFile.runtimeVersion())) {
            JarEntry e = zip.getJarEntry(name);
            return e == null ? null : uses(zip.getInputStream(e).readAllBytes());
        }
    }

    private void holds(Map<String, byte[]> out, String name, String use) {
        if (use == null) assertFalse(out.containsKey(name), name + " in " + out.keySet());
        else {
            assertTrue(out.containsKey(name), name + " in " + out.keySet());
            assertEquals(List.of(use), uses(out.get(name)), name);
        }
    }

    @ParameterizedTest
    @CsvSource({"V1_7_10, false", "V1_7_10, true", "V1_12_2, false", "V1_12_2, true"})
    void ofAMultiReleaseJarTheHighestCopyUpToThisJavaIsTheClass(LegacyVersion version, boolean manifestLast) throws Exception {
        var files = copies("mod");
        var mine = withManifest("Multi-Release: true\n", manifestLast, files);
        var out = translated(version, mine, Map.of());
        holds(out, "mod/Mine.class", "now");
        holds(out, "mod/OnlyNine.class", "nine");
        holds(out, "mod/OnlyLater.class", null);
        holds(out, "mod/Plain.class", "base");
        for (String name : List.of("mod/Mine.class", "mod/OnlyNine.class", "mod/OnlyLater.class", "mod/Plain.class"))
            assertEquals(asJavaReadsIt(mine, name), out.containsKey(name) ? uses(out.get(name)) : null, name);
        assertEquals(List.of(COPIES + "9/module-info.class"), out.keySet().stream().filter(n -> n.endsWith("module-info.class")).toList(), "no class to load");
        for (var e : files.entrySet()) if (e.getKey().startsWith(COPIES)) assertArrayEquals(e.getValue(), out.get(e.getKey()), e.getKey() + " is still a file");
        assertFalse(new String(out.get(JarFile.MANIFEST_NAME), java.nio.charset.StandardCharsets.UTF_8).contains("Multi-Release"),
                "the game would take the untranslated file over the class");
    }

    @ParameterizedTest
    @CsvSource({"V1_7_10, ''", "V1_7_10, 'Multi-Release: false;'", "V1_7_10, ';Name: mod/;Multi-Release: true;'", "V1_12_2, ''"})
    void withoutTheLineTheCopiesAreFiles(LegacyVersion version, String line) throws Exception {
        var files = copies("mod");
        var mine = withManifest(line.replace(';', '\n'), false, files);
        var out = translated(version, mine, Map.of());
        holds(out, "mod/Mine.class", "base");
        holds(out, "mod/OnlyNine.class", null);
        holds(out, "mod/OnlyLater.class", null);
        for (String name : List.of("mod/Mine.class", "mod/OnlyNine.class", "mod/OnlyLater.class"))
            assertEquals(asJavaReadsIt(mine, name), out.containsKey(name) ? uses(out.get(name)) : null, name);
        for (var e : files.entrySet()) if (e.getKey().startsWith(COPIES)) assertArrayEquals(e.getValue(), out.get(e.getKey()), e.getKey());
    }

    @ParameterizedTest
    @CsvSource({"V1_7_10, true, false", "V1_7_10, true, true", "V1_7_10, false, false", "V1_12_2, true, true", "V1_12_2, false, false"})
    void aNestedJarHasItsOwnLine(LegacyVersion version, boolean declared, boolean manifestLast) throws Exception {
        byte[] nested = zip(withManifest(declared ? "Multi-Release: true\n" : "", manifestLast, copies("other")));
        // the mod's own manifest says the opposite: each jar counts for itself
        var mine = withManifest(declared ? "" : "Multi-Release: true\n", false, Map.of("mod/Mine.class", type("mod/Mine", List.of("other/Mine")), "libs/library.jar", nested));
        var out = translated(version, mine, Map.of());
        holds(out, "other/Mine.class", declared ? "now" : "base");
        holds(out, "other/OnlyNine.class", declared ? "nine" : null);
        holds(out, "other/OnlyLater.class", null);
        holds(out, "other/Plain.class", "base");
        assertTrue(out.keySet().stream().noneMatch(n -> n.endsWith("module-info.class")), out.keySet().toString());
        assertArrayEquals(nested, out.get("libs/library.jar"));
    }

    @Test
    void theModsOwnClassComesBeforeANestedJarsCopy() throws Exception {
        var mine = new LinkedHashMap<String, byte[]>();
        mine.put("libs/library.jar", zip(withManifest("Multi-Release: true\n", false, copies("other"))));
        mine.put("other/Mine.class", type("other/Mine", List.of(), "the mod's"));
        holds(translated(LegacyVersion.V1_7_10, mine, Map.of()), "other/Mine.class", "the mod's");
    }

    @Test
    void serviceFilesHaveNoCopies() throws Exception {
        var files = copies("mod");
        files.put("META-INF/services/some.Service", text("mod.Mine\n"));
        files.put(COPIES + "9/META-INF/services/some.Service", text("mod.OnlyNine\n"));
        var out = translated(LegacyVersion.V1_7_10, withManifest("Multi-Release: true\n", false, files), Map.of());
        assertEquals("mod.Mine", new String(out.get("META-INF/services/some.Service"), java.nio.charset.StandardCharsets.UTF_8).strip());
    }

    /** A coremod is handed the class the game will run, once; the other jars of the set know the names a copy brings. */
    @Test
    void coremodsAndOtherJarsSeeTheCopyThatIsTaken() throws Exception {
        LegacyJar jar = jar("mine.jar", LegacyVersion.V1_7_10, withManifest("Multi-Release: true\n", true, copies("mod")));
        Map<String, List<String>> seen = new java.util.TreeMap<>();
        LegacyJarTransformer transformer = new LegacyJarTransformer(new ShimIndex(Map.of()), getClass().getClassLoader()).patcher((of, name, bytes) -> {
            assertNull(seen.put(name, uses(bytes)), name + " twice");
            return bytes;
        });
        transformer.transform(jar, temp.resolve("translated.jar"), new PeerClasses().classes());
        assertEquals(Map.of("mod/Mine", List.of("now"), "mod/OnlyNine", List.of("nine"), "mod/Plain", List.of("base")), seen);
        assertEquals(java.util.Set.of("mod/Mine", "mod/OnlyNine", "mod/Plain"), transformer.originalClassNames(jar));
        byte[] library = zip(withManifest("Multi-Release: true\n", true, copies("other")));
        assertEquals(java.util.Set.of("other/Mine", "other/OnlyNine", "other/Plain"),
                transformer.originalClassNames(jar("holder.jar", LegacyVersion.V1_7_10, Map.of("lib/library.jar", library))));
    }

    @ParameterizedTest
    @EnumSource(value = LegacyVersion.class, names = {"V1_7_10", "V1_12_2"})
    void aClassAnotherJarHasInTheGamesPackagesIsFound(LegacyVersion version) throws Exception {
        String added = "net/minecraft/world/ThingOfAMod", vanilla = "net/minecraft/world/World";
        var out = translated(version, Map.of("mod/Mine.class", type("mod/Mine", List.of(added, vanilla), added.replace('/', '.'))),
                Map.of(added + ".class", type(added, List.of()), vanilla + ".class", type(vanilla, List.of())));
        var uses = uses(out.get("mod/Mine.class"));
        assertTrue(uses.get(0).startsWith(EXTRA) && uses.get(0).endsWith("/" + added), uses.toString());
        assertTrue(uses.get(1).endsWith("/" + vanilla) && !uses.get(1).startsWith(EXTRA), "the game's own came first on the class path: " + uses);
        assertEquals(uses.get(0).replace('/', '.'), uses.get(2));
    }

    @Test
    void theTextsOfAClassFileAreRead() {
        var texts = ConstantPoolTexts.of(type("mod/Mine", List.of("a/B"), "c.D"));
        assertTrue(texts.containsAll(List.of("mod/Mine", "a/B", "c.D")), texts.toString());
        assertEquals(List.of("(La/B<Lc/D;>;I)[Le/F;", "a/B", "c/D", "e/F"), ConstantPoolTexts.classesIn("(La/B<Lc/D;>;I)[Le/F;"));
        assertEquals(List.of(), ConstantPoolTexts.of(new byte[0]));
    }
}
