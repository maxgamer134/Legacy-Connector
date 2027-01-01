package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.loader.transform.NativeClasses1201;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** The code-only detector and the automatic side-by-side fallback for libraries that have a native 1.21.1 build (synthetic jars). */
class LibraryFallbackTest {
    private static final String LIB = "net/example/kuma/Api";

    @AfterEach
    void reset() {
        NativeClasses1201.setJars(List.of());
        NativeLibraries1201.setIsolated(Set.of());
    }

    /** A class with one static no-arg void method per name; {@code mentions} are class names that end up in its constant pool (a field type each). */
    private static byte[] cls(String name, List<String> methods, List<String> mentions) {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        for (String m : methods) {
            MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, m, "()V", null, null);
            mv.visitCode();
            mv.visitInsn(Opcodes.RETURN);
            mv.visitMaxs(0, 0);
            mv.visitEnd();
        }
        int i = 0;
        for (String c : mentions) cw.visitField(Opcodes.ACC_PUBLIC, "f" + i++, "L" + c + ";", null, null).visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    /** A mod class that calls LIB.name()V. */
    private static byte[] caller(String name, String method) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "run", "()V", null, null);
        mv.visitCode();
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, LIB, method, "()V", false);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    private static Path jar(Path dir, String name, Map<String, byte[]> entries) throws IOException {
        Path p = dir.resolve(name);
        try (OutputStream o = Files.newOutputStream(p); ZipOutputStream z = new ZipOutputStream(o)) {
            for (var e : entries.entrySet()) {
                z.putNextEntry(new ZipEntry(e.getKey()));
                z.write(e.getValue());
                z.closeEntry();
            }
        }
        return p;
    }

    private static LegacyJar legacy(Path path, String id) {
        LegacyJar j = new LegacyJar(path);
        j.version = LegacyVersion.V1_20_1;
        LegacyModDecl m = new LegacyModDecl();
        m.legacyId = id;
        m.mainClass = "org/example/Main";
        j.mods.add(m);
        return j;
    }

    private static Path libJar(Path dir, List<String> mentions) throws IOException {
        return jar(dir, "kuma.jar", new TreeMap<>(Map.of(LIB + ".class", cls(LIB, List.of("old"), mentions))));
    }

    private static Path dependentJar(Path dir) throws IOException {
        String toml = "[[mods]]\nmodId=\"dep\"\n[[dependencies.dep]]\nmodId=\"kuma_api\"\nmandatory=true\n";
        return jar(dir, "dep.jar", new TreeMap<>(Map.of("org/example/dep/Dep.class", caller("org/example/dep/Dep", "old"),
                "META-INF/mods.toml", toml.getBytes(StandardCharsets.UTF_8))));
    }

    private static void nativeBuild(Path dir, String method) throws IOException {
        NativeClasses1201.setJars(List.of(jar(dir, "native-kuma.jar", new TreeMap<>(Map.of(LIB + ".class", cls(LIB, List.of(method), List.of()))))));
    }

    @Test
    void detectorFindsRegistryNetworkCapabilityAndMixinEvidence(@TempDir Path dir) throws IOException {
        assertTrue(LibraryState1201.classify(libJar(dir, List.of())).codeOnly());
        Path reg = jar(dir, "r.jar", Map.of("a/B.class", cls("a/B", List.of(), List.of("net/minecraftforge/registries/DeferredRegister"))));
        LibraryState1201.State s = LibraryState1201.classify(reg);
        assertFalse(s.codeOnly());
        assertTrue(s.evidence().get(0).startsWith("registry: a/B"));
        assertFalse(LibraryState1201.classify(jar(dir, "n.jar", Map.of("a/B.class", cls("a/B", List.of(), List.of("net/minecraftforge/network/simple/SimpleChannel"))))).codeOnly());
        assertFalse(LibraryState1201.classify(jar(dir, "c.jar", Map.of("a/B.class", cls("a/B", List.of(), List.of("net/minecraftforge/common/capabilities/CapabilityManager"))))).codeOnly());
        assertFalse(LibraryState1201.classify(jar(dir, "m.jar", Map.of("x.mixins.json", "{\"package\":\"a\",\"mixins\":[\"M\"]}".getBytes(StandardCharsets.UTF_8)))).codeOnly());
        assertTrue(LibraryState1201.classify(jar(dir, "e.jar", Map.of("x.mixins.json", "{\"package\":\"a\",\"mixins\":[]}".getBytes(StandardCharsets.UTF_8)))).codeOnly(), "an empty mixin config targets nothing");
    }

    @Test
    void mixinConfigsAreFoundByContentWhateverTheirName(@TempDir Path dir) throws IOException {
        byte[] config = "{\"package\":\"a.mixin\",\"client\":[\"TitleScreenMixin\"]}".getBytes(StandardCharsets.UTF_8);
        for (String name : List.of("konkrete.mixin.json", "mixins.kuma.json", "kuma/kuma_mixins.json")) {
            LibraryState1201.State s = LibraryState1201.classify(jar(dir, name.replace('/', '_') + ".jar", Map.of(name, config)));
            assertFalse(s.codeOnly(), name);
            assertTrue(s.evidence().get(0).startsWith("mixin: " + name), s.evidence().toString());
        }
        // resource JSON (models, recipes, lang) and refmaps are no mixin configs
        assertTrue(LibraryState1201.classify(jar(dir, "r.jar", Map.of("assets/kuma/models/item/a.json", config, "data/kuma/recipes/a.json", config,
                "kuma.refmap.json", "{\"mappings\":{}}".getBytes(StandardCharsets.UTF_8), "kuma.json", "{\"mixins\":[\"not a mixin config\"]}".getBytes(StandardCharsets.UTF_8)))).codeOnly());
    }

    @Test
    void jdkMembersOfLibraryClassesResolve(@TempDir Path dir) throws IOException {
        // a native enum and interface: ordinal()/name() come from java/lang/Enum, hashCode() of an interface from Object
        ClassWriter e = new ClassWriter(0);
        e.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_ENUM, LIB, null, "java/lang/Enum", null);
        e.visitEnd();
        ClassWriter i = new ClassWriter(0);
        i.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT, "net/example/kuma/Face", null, "java/lang/Object", null);
        i.visitEnd();
        NativeClasses1201.setJars(List.of(jar(dir, "native-kuma.jar", new TreeMap<>(Map.of(LIB + ".class", e.toByteArray(), "net/example/kuma/Face.class", i.toByteArray())))));
        assertTrue(org.kylebeep.legacyconnector.loader.transform.LibraryApiCheck1201.declared(LIB, "ordinal()I", 0));
        assertTrue(org.kylebeep.legacyconnector.loader.transform.LibraryApiCheck1201.declared(LIB, "name()Ljava/lang/String;", 0));
        assertTrue(org.kylebeep.legacyconnector.loader.transform.LibraryApiCheck1201.declared("net/example/kuma/Face", "hashCode()I", 0));
        assertFalse(org.kylebeep.legacyconnector.loader.transform.LibraryApiCheck1201.declared(LIB, "old()V", 0), "a real miss stays a miss");
    }

    @Test
    void codeOnlyLibraryRunsSideBySideWhenTheNativeBuildLacksAReference(@TempDir Path dir) throws IOException {
        nativeBuild(dir, "neu"); // the native API renamed old() to neu()
        LegacyJar lib = legacy(libJar(dir, List.of()), "kuma_api");
        LegacyJar dep = legacy(dependentJar(dir), "dep");
        SideBySidePlanner.Result r = SideBySidePlanner.plan(List.of(lib, dep), Set.of("kuma_api"), new Properties(), List.of());
        assertNotNull(r.plan().unit(LegacyVersion.V1_20_1, "kuma_api"));
        assertEquals("kuma_api_l1201", lib.mods.get(0).fmlId());
        assertTrue(r.notes().get(lib).contains("code only"), r.notes().get(lib));
        assertTrue(r.notes().get(lib).contains("dep.jar"));
        assertNull(NativeLibraries1201.replacing(lib, Set.of("kuma_api")), "the isolated copy is loaded, not skipped");
    }

    @Test
    void codeOnlyLibraryStaysBridgedWhenEveryReferenceLinks(@TempDir Path dir) throws IOException {
        nativeBuild(dir, "old");
        LegacyJar lib = legacy(libJar(dir, List.of()), "kuma_api");
        LegacyJar dep = legacy(dependentJar(dir), "dep");
        SideBySidePlanner.Result r = SideBySidePlanner.plan(List.of(lib, dep), Set.of("kuma_api"), new Properties(), List.of());
        assertNull(r.plan().unit(LegacyVersion.V1_20_1, "kuma_api"));
        assertNotNull(NativeLibraries1201.replacing(lib, Set.of("kuma_api")));
    }

    @Test
    void statefulLibraryStaysBridgedEvenWithMissingReferences(@TempDir Path dir) throws IOException {
        nativeBuild(dir, "neu");
        LegacyJar lib = legacy(libJar(dir, List.of("net/minecraftforge/registries/DeferredRegister")), "kuma_api");
        LegacyJar dep = legacy(dependentJar(dir), "dep");
        SideBySidePlanner.Result r = SideBySidePlanner.plan(List.of(lib, dep), Set.of("kuma_api"), new Properties(), List.of());
        assertNull(r.plan().unit(LegacyVersion.V1_20_1, "kuma_api"), "a library that registers content is never run twice");
    }

    @Test
    void absentCopyGetsAReportNote(@TempDir Path dir) throws IOException {
        nativeBuild(dir, "neu");
        LegacyJar dep = legacy(dependentJar(dir), "dep");
        SideBySidePlanner.Result r = SideBySidePlanner.plan(List.of(dep), Set.of("kuma_api"), new Properties(), List.of());
        assertTrue(r.notes().get(dep).contains("installing the 1.20.1 copy"), String.valueOf(r.notes().get(dep)));
    }

    /** #795: an add-on that names only the mod it extends and another library: the note named that other library for Framework's missing classes. */
    @Test
    void absentCopyNoteNamesTheLibraryThePackageBelongsTo(@TempDir Path dir) throws IOException {
        String gone = "net/example/framework/api/Gone", kept = "net/example/framework/api/Kept";
        NativeClasses1201.setJars(List.of(jar(dir, "native-framework.jar", new TreeMap<>(Map.of(kept + ".class", cls(kept, List.of("x"), List.of()))))));
        String toml = "[[mods]]\nmodId=\"dep\"\n[[dependencies.dep]]\nmodId=\"terrablender\"\nmandatory=true\n";
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "dep/Dep", null, "java/lang/Object", null);
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "run", "()V", null, null);
        mv.visitCode();
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, gone, "x", "()V", false);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        LegacyJar dep = legacy(jar(dir, "dep.jar", new TreeMap<>(Map.of("dep/Dep.class", cw.toByteArray(), "META-INF/mods.toml", toml.getBytes()))), "dep");
        String note = String.valueOf(SideBySidePlanner.plan(List.of(dep), Set.of("terrablender", "framework"), new Properties(), List.of()).notes().get(dep));
        assertTrue(note.contains("native build of Framework do not link"), note);
    }

    /** #659: the library's old API is bridged for 1.16.5 mods, whose jar has MCP's class names; the check asked the 1.20.1 tables and names. */
    @Test
    void theNativeBuildIsHeldAgainstTheTablesAndNamesOfTheModsOwnVersion(@TempDir Path dir) throws IOException {
        String lib = "dev/kosmx/playerAnim/", registry = lib + "minecraftApi/Registry";
        ClassWriter own = new ClassWriter(0);
        own.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, registry, null, "java/lang/Object", null);
        own.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_NATIVE, "load", "(Lnet/minecraft/resources/ResourceLocation;)V", null, null).visitEnd();
        own.visitEnd();
        NativeClasses1201.setJars(List.of(jar(dir, "native-anim.jar", new TreeMap<>(Map.of(registry + ".class", own.toByteArray(), lib + "impl/Helper.class",
                cls(lib + "impl/Helper", List.of("x"), List.of()))))));
        String toml = "[[mods]]\nmodId=\"dep\"\n[[dependencies.dep]]\nmodId=\"playeranimator\"\nmandatory=false\n";
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, "dep/Dep", null, "java/lang/Object", null);
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "run", "()V", null, null);
        mv.visitCode();
        mv.visitInsn(Opcodes.ACONST_NULL);
        mv.visitTypeInsn(Opcodes.CHECKCAST, lib + "impl/IBendHelper");
        mv.visitInsn(Opcodes.POP);
        mv.visitInsn(Opcodes.ACONST_NULL);
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, registry, "load", "(Lnet/minecraft/util/ResourceLocation;)V", false);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        LegacyJar dep = legacy(jar(dir, "dep.jar", new TreeMap<>(Map.of("dep/Dep.class", cw.toByteArray(), "META-INF/mods.toml", toml.getBytes(StandardCharsets.UTF_8)))), "dep");
        dep.sourceVersion = LegacyVersion.V1_16_5;
        assertNull(SideBySidePlanner.plan(List.of(dep), Set.of("playeranimator"), new Properties(), List.of()).notes().get(dep));
        dep.sourceVersion = LegacyVersion.V1_18_2; // no row from there on: the library itself has no such class since 1.0
        String note = String.valueOf(SideBySidePlanner.plan(List.of(dep), Set.of("playeranimator"), new Properties(), List.of()).notes().get(dep));
        assertTrue(note.contains("IBendHelper") && note.contains("install the 1.18.2 copy"), note);
    }

    @Test
    void absentCopyNoteIgnoresClassesOfTheAuthorsOtherMods(@TempDir Path dir) throws IOException {
        // the native library lives in net/example/kuma/api; the dependent's own classes and an optional add-on's sit next to it (net/example/kuma/<mod>)
        NativeClasses1201.setJars(List.of(jar(dir, "native-kuma.jar", new TreeMap<>(Map.of(LIB + ".class", cls(LIB, List.of("neu"), List.of()))))));
        String toml = "[[mods]]\nmodId=\"dep\"\n[[dependencies.dep]]\nmodId=\"kuma_api\"\nmandatory=true\n";
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "net/example/kuma/dep/Dep", null, "java/lang/Object", null);
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "run", "()V", null, null);
        mv.visitCode();
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, "net/example/kuma/dep/Own", "x", "()V", false); // its own class
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, "net/example/kuma/addon/Optional", "y", "()V", false); // another mod of the author, not installed
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        Path depJar = jar(dir, "dep2.jar", new TreeMap<>(Map.of("net/example/kuma/dep/Dep.class", cw.toByteArray(),
                "net/example/kuma/dep/Own.class", cls("net/example/kuma/dep/Own", List.of("x"), List.of()),
                "META-INF/mods.toml", toml.getBytes(StandardCharsets.UTF_8))));
        LegacyJar dep = legacy(depJar, "dep");
        SideBySidePlanner.Result r = SideBySidePlanner.plan(List.of(dep), Set.of("kuma_api"), new Properties(), List.of());
        assertNull(r.notes().get(dep), String.valueOf(r.notes().get(dep)));
        // a real miss in the library's own package is still reported
        LegacyJar old = legacy(dependentJar(dir), "dep");
        r = SideBySidePlanner.plan(List.of(old), Set.of("kuma_api"), new Properties(), List.of());
        assertTrue(r.notes().get(old).contains("installing the 1.20.1 copy"), String.valueOf(r.notes().get(old)));
    }

    @Test
    void anOlderModIsToldToInstallTheCopyOfItsVersionBesideTheNativeBuild(@TempDir Path dir) throws IOException {
        NativeClasses1201.setJars(List.of(jar(dir, "kuma-native.jar", Map.of(LIB + ".class", cls(LIB, List.of("kept"), List.of())))));
        LegacyJar old = legacy(dependentJar(dir), "dep");
        old.sourceVersion = LegacyVersion.V1_16_5;
        String note = String.valueOf(SideBySidePlanner.plan(List.of(old), Set.of("kuma_api"), new Properties(), List.of()).notes().get(old));
        assertTrue(note.contains("install the 1.16.5 copy of the library too"), note);
    }

    @Test
    void theInstalledCopyOfAnOlderModsVersionIsUsedAlsoWhenTheNativeBuildWouldLink(@TempDir Path dir) throws IOException {
        nativeBuild(dir, "old");
        LegacyJar old = legacy(dependentJar(dir), "dep"), lib = legacy(libJar(dir, List.of()), "kuma_api");
        old.sourceVersion = lib.sourceVersion = LegacyVersion.V1_16_5;
        SideBySidePlanner.Result r = SideBySidePlanner.plan(List.of(old, lib), Set.of("kuma_api"), new Properties(), List.of());
        assertEquals("kuma_api_l1201", r.plan().unit(LegacyVersion.V1_16_5, "kuma_api").newId());
        // without a mod of its version nobody needs it
        old.sourceVersion = LegacyVersion.V1_20_1;
        lib.mods.get(0).fmlIdOverride = null;
        assertNull(SideBySidePlanner.plan(List.of(old, lib), Set.of("kuma_api"), new Properties(), List.of()).plan().unit(LegacyVersion.V1_16_5, "kuma_api"));
    }

    @Test
    void tableFlagsOverrideTheDetector() {
        assertEquals("codeonly", NativeLibraries1201.flags("sideBySide, codeOnly").contains("codeonly") ? "codeonly" : "");
        assertTrue(NativeLibraries1201.flags("stateful").contains("stateful"));
    }
}
