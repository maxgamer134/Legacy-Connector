package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.lang.module.Configuration;
import java.lang.module.ModuleFinder;
import java.lang.module.ResolutionException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.jar.Attributes;
import java.util.jar.Manifest;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SplitPackageResolverTest {
    private static Path jar(Path dir, String name, String... entries) throws IOException {
        Path p = dir.resolve(name);
        try (OutputStream o = Files.newOutputStream(p); ZipOutputStream z = new ZipOutputStream(o)) {
            for (String e : entries) {
                z.putNextEntry(new ZipEntry(e));
                z.write(new byte[] {1});
                z.closeEntry();
            }
        }
        return p;
    }

    private static Path moduleJar(Path dir, String fileName, String moduleName, String... entries) throws IOException {
        Path path = dir.resolve(fileName);
        Manifest manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        manifest.getMainAttributes().putValue("Automatic-Module-Name", moduleName);
        try (OutputStream output = Files.newOutputStream(path);
                ZipOutputStream zip = new ZipOutputStream(output)) {
            zip.putNextEntry(new ZipEntry("META-INF/MANIFEST.MF"));
            manifest.write(zip);
            zip.closeEntry();
            for (String entry : entries) {
                zip.putNextEntry(new ZipEntry(entry));
                zip.write(new byte[] {1});
                zip.closeEntry();
            }
        }
        return path;
    }

    private static Configuration resolveModules(List<Path> jars) {
        ModuleFinder finder = ModuleFinder.of(jars.toArray(Path[]::new));
        Set<String> roots = new HashSet<>();
        finder.findAll().forEach(module -> roots.add(module.descriptor().name()));
        return ModuleLayer.boot().configuration().resolve(ModuleFinder.of(), finder, roots);
    }

    @Test
    void theStrippedCopyOfAClassOnlyTranslationKeepsItsIndexAndFollowsARewrite(@TempDir Path dir) throws IOException {
        Path cache = Files.createDirectories(dir.resolve("cache"));
        Path a = jar(cache, "a.jar", "shaded/lib/Util.class", "moda/ModA.class", OverlayJars.INDEX);
        Path b = jar(cache, "b.jar", "shaded/lib/Util.class", "modb/ModB.class");
        SplitPackageResolver.Outcome first = SplitPackageResolver.resolve(List.of(a, b), cache);
        Path strippedA = first.jars().get(0);
        assertFalse(strippedA.equals(a), "the shared package is taken out of a copy");
        try (ZipFile zip = new ZipFile(strippedA.toFile())) {
            assertNotNull(zip.getEntry(OverlayJars.INDEX), "the copy still names the files its original serves");
            assertNull(zip.getEntry("shaded/lib/Util.class"));
        }
        // the translation is written again under the same name (the switch turned off: whole now): a new copy, not the stale one
        Files.delete(a);
        jar(cache, "a.jar", "shaded/lib/Util.class", "moda/ModA.class", "assets/moda/textures/x.png");
        Files.setLastModifiedTime(a, java.nio.file.attribute.FileTime.fromMillis(Files.getLastModifiedTime(a).toMillis() + 5000));
        SplitPackageResolver.Outcome second = SplitPackageResolver.resolve(List.of(a, b), cache);
        assertFalse(second.jars().get(0).equals(strippedA));
        try (ZipFile zip = new ZipFile(second.jars().get(0).toFile())) {
            assertNull(zip.getEntry(OverlayJars.INDEX));
            assertNotNull(zip.getEntry("assets/moda/textures/x.png"));
        }
    }

    @Test
    void theApisAuthorKeepsItsCopyOverARicherShadedOne() {
        Path mek = Path.of("mekanism.jar");
        Path pipez = Path.of("pipez.jar");
        var sizes = java.util.Map.of(mek, java.util.Map.of("mekanism/api/recipes", 40, "mekanism/api/recipes/chemical", 6, "mekanism/common", 900),
                pipez, java.util.Map.of("mekanism/api/recipes", 45, "de/maxhenkel/pipez", 120));
        assertEquals(mek, SplitPackageResolver.apiAuthor("mekanism/api/recipes", List.of(pipez, mek), sizes));
        // no author among the copies, or a generic root: the member count decides as before
        assertNull(SplitPackageResolver.apiAuthor("mekanism/api/recipes", List.of(pipez), sizes));
        var shaded = java.util.Map.of(mek, java.util.Map.of("com/api/x", 1, "com/a", 3), pipez, java.util.Map.of("com/api/x", 1, "com/b", 3));
        assertNull(SplitPackageResolver.apiAuthor("com/api/x", List.of(pipez, mek), shaded));
        assertNull(SplitPackageResolver.apiAuthor("mekanism/apitools", List.of(pipez, mek), sizes), "only an api folder");
    }

    @Test
    void hostProvidedPackagesAreDropped() {
        assertTrue(SplitPackageResolver.droppedWith("org/openjdk/nashorn/api/scripting", Set.of()));
        assertTrue(SplitPackageResolver.droppedWith("org/openjdk/nashorn/internal/objects", Set.of()));
        // NeoForge's own MixinExtras (a GAME-layer library, in no layer above the locator): a legacy jar's unrelocated copy goes
        assertTrue(SplitPackageResolver.droppedWith("com/llamalad7/mixinextras", Set.of()));
        assertTrue(SplitPackageResolver.droppedWith("com/llamalad7/mixinextras/injector/wrapoperation", Set.of()));
        assertFalse(SplitPackageResolver.droppedWith("com/llamalad7/mixinextrasfork", Set.of()));
        // a package of the layer's runtime jar (a translated jar's class renamed to the layer's copy), only while it is set
        try {
            SplitPackageResolver.layerPackages(Set.of("legacyconnector/v1_12_2/com/google/common/collect"));
            assertTrue(SplitPackageResolver.droppedWith("legacyconnector/v1_12_2/com/google/common/collect", Set.of()));
            assertFalse(SplitPackageResolver.droppedWith("legacyconnector/v1_12_2/com/google/common/base", Set.of()));
        } finally {
            SplitPackageResolver.layerPackages(Set.of());
        }
        assertFalse(SplitPackageResolver.droppedWith("legacyconnector/v1_12_2/com/google/common/collect", Set.of()));
        assertTrue(SplitPackageResolver.droppedWith("some/lib", Set.of("some/lib")));
        assertFalse(SplitPackageResolver.droppedWith("some/lib", Set.of("other/lib")));
        assertFalse(SplitPackageResolver.droppedWith("com/example/mod", Set.of()));
    }

    @Test
    void classPackagesReadsAClassFolder(@TempDir Path dir) throws IOException {
        // a development run's runtime is its build folder, not a jar: its packages are the layer's own (layerPackages)
        Files.createDirectories(dir.resolve("legacyconnector/v1_12_2/com/google/common/collect"));
        Files.write(dir.resolve("legacyconnector/v1_12_2/com/google/common/collect/TreeTraverser.class"), new byte[] {0});
        Files.createDirectories(dir.resolve("META-INF/versions/21/x"));
        Files.write(dir.resolve("META-INF/versions/21/x/A.class"), new byte[] {0});
        Files.write(dir.resolve("Top.class"), new byte[] {0});
        assertEquals(Set.of("legacyconnector/v1_12_2/com/google/common/collect"), SplitPackageResolver.classPackages(dir));
    }

    @Test
    void bundledNashornIsStrippedFromTheLegacyJarAndNotShared(@TempDir Path dir) throws IOException {
        Path mod = jar(dir, "huaji.jar", "org/openjdk/nashorn/api/scripting/NashornScriptEngineFactory.class", "com/example/Mod.class");
        Path other = jar(dir, "other.jar", "com/other/Thing.class");
        Path cache = Files.createDirectory(dir.resolve("cache"));
        SplitPackageResolver.Outcome out = SplitPackageResolver.resolve(List.of(mod, other), cache);
        assertNotNull(out.sharedLibrary());
        try (ZipFile z = new ZipFile(out.jars().get(0).toFile())) {
            assertNull(z.getEntry("org/openjdk/nashorn/api/scripting/NashornScriptEngineFactory.class"));
            assertNotNull(z.getEntry("com/example/Mod.class"));
        }
        try (ZipFile z = new ZipFile(out.sharedLibrary().toFile())) {
            assertNull(z.getEntry("org/openjdk/nashorn/api/scripting/NashornScriptEngineFactory.class"));
        }
        assertEquals(other, out.jars().get(1));
    }

    @Test
    void nativeModPackageConflictIsMergedBeforeAutomaticModulesResolve(@TempDir Path dir) throws IOException {
        Path connector = moduleJar(dir, "legacyconnector.jar", "legacyconnector", "net/minecraftforge/network/NetworkDirection.class");
        Path aeroie = moduleJar(dir, "AeroIE-1.1.0.jar", "vsie",
                "net/minecraftforge/network/NetworkEvent.class", "net/minecraftforge/network/NetworkEvent$Context.class");
        Path createUltimine = moduleJar(dir, "createultimine.jar", "createultimine", "com/example/createultimine/Mod.class");
        List<Path> originalModules = List.of(connector, aeroie, createUltimine);
        assertThrows(ResolutionException.class, () -> resolveModules(originalModules));

        Set<String> overlaps = SplitPackageResolver.findConflicts(connector, List.of(aeroie, createUltimine)).packages();
        assertEquals(Set.of("net/minecraftforge/network"), overlaps);

        Path cache = Files.createDirectory(dir.resolve("cache"));
        SplitPackageResolver.Outcome outcome = SplitPackageResolver.resolve(
                originalModules, cache, Set.of(), Set.copyOf(List.of(connector, aeroie)));

        assertNotNull(outcome.sharedLibrary());
        try (ZipFile strippedConnector = new ZipFile(outcome.jars().get(0).toFile());
                ZipFile strippedAeroie = new ZipFile(outcome.jars().get(1).toFile());
                ZipFile shared = new ZipFile(outcome.sharedLibrary().toFile())) {
            assertNull(strippedConnector.getEntry("net/minecraftforge/network/NetworkDirection.class"));
            assertNull(strippedAeroie.getEntry("net/minecraftforge/network/NetworkEvent.class"));
            assertNull(strippedAeroie.getEntry("net/minecraftforge/network/NetworkEvent$Context.class"));
            assertNotNull(shared.getEntry("net/minecraftforge/network/NetworkDirection.class"));
            assertNotNull(shared.getEntry("net/minecraftforge/network/NetworkEvent.class"));
            assertNotNull(shared.getEntry("net/minecraftforge/network/NetworkEvent$Context.class"));
        }
        assertDoesNotThrow(() -> resolveModules(List.of(
                outcome.jars().get(0), outcome.jars().get(1), outcome.jars().get(2), outcome.sharedLibrary())));
    }

    @Test
    void serviceFileLosesProvidersThatMoved() {
        byte[] file = String.join(System.lineSeparator(), "# comment", "a.moved.Impl", "b.kept.Other").getBytes(java.nio.charset.StandardCharsets.UTF_8);
        String kept = new String(SplitPackageResolver.withoutProviders(file, Set.of("a/moved")), java.nio.charset.StandardCharsets.UTF_8);
        assertFalse(kept.contains("a.moved.Impl"));
        assertTrue(kept.contains("b.kept.Other"));
        assertNull(SplitPackageResolver.withoutProviders("a.moved.Impl".getBytes(java.nio.charset.StandardCharsets.UTF_8), Set.of("a/moved")));
    }

    @Test
    void packagesWithoutACommonClassStayInTheOwnersJar(@TempDir Path dir) throws IOException {
        Path big = jar(dir, "big.jar", "shadows/Main.class", "shadows/Holders.class", "shadows/ench/Module.class", "api/shared/Api.class");
        Path small = jar(dir, "small.jar", "shadows/Fix.class", "api/shared/Api.class");
        Path cache = Files.createDirectory(dir.resolve("cache"));
        SplitPackageResolver.Outcome out = SplitPackageResolver.resolve(List.of(big, small), cache);
        assertEquals(Set.of("api/shared"), out.sharedPackages());
        try (ZipFile owner = new ZipFile(out.jars().get(0).toFile()); ZipFile donor = new ZipFile(out.jars().get(1).toFile())) {
            assertNotNull(owner.getEntry("shadows/Holders.class"));
            assertNotNull(owner.getEntry("shadows/Fix.class"));
            assertNull(donor.getEntry("shadows/Fix.class"));
        }
    }

    /** A class in another jar's module is listed with the jar it is from: the runtime asks which mod's it is (RedPower's four jars, Factorization beside DartCraft). */
    @Test
    void movedClassesAreListedWithTheJarTheyAreFrom(@TempDir Path dir) throws IOException {
        Path big = jar(dir, "big.jar", "shadows/Main.class", "shadows/Holders.class", "shadows/ench/Module.class", "lib/Core.class", "lib/Part.class", "lib/more/Own.class");
        Path small = jar(dir, "small.jar", "shadows/Fix.class", "lib/Part.class");
        Path cache = Files.createDirectory(dir.resolve("cache"));
        SplitPackageResolver.Outcome out = SplitPackageResolver.resolve(List.of(small, big), cache);
        String smallNow = out.jars().get(0).getFileName().toString(), bigNow = out.jars().get(1).getFileName().toString();
        assertEquals("shadows/Fix\t" + smallNow + "\n", moved(out.jars().get(1)));
        // both jars have lib/Part: it is the one's whose own package it is, whichever copy is served
        assertEquals("lib/Core\t" + bigNow + "\nlib/Part\t" + bigNow + "\n", moved(out.sharedLibrary()));
    }

    private static String moved(Path jar) throws IOException {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            return new String(zip.getInputStream(zip.getEntry(SplitPackageResolver.MOVED_CLASSES)).readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
    }

    /** A class with the given no-argument methods (their count is what makes a copy of a library "richer"). */
    private static byte[] classWithMethods(String name, String... methods) {
        org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(org.objectweb.asm.ClassWriter.COMPUTE_MAXS);
        w.visit(org.objectweb.asm.Opcodes.V17, org.objectweb.asm.Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        for (String m : methods) {
            org.objectweb.asm.MethodVisitor v = w.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC, m, "()V", null, null);
            v.visitCode();
            v.visitInsn(org.objectweb.asm.Opcodes.RETURN);
            v.visitMaxs(0, 0);
            v.visitEnd();
        }
        w.visitEnd();
        return w.toByteArray();
    }

    /** {@link #classWithMethods} whose {@code init} calls the given no-argument methods ({@code owner.name}). */
    private static byte[] caller(String name, String... calls) {
        org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(org.objectweb.asm.ClassWriter.COMPUTE_MAXS);
        w.visit(org.objectweb.asm.Opcodes.V17, org.objectweb.asm.Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        org.objectweb.asm.MethodVisitor v = w.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_STATIC, "init", "()V", null, null);
        v.visitCode();
        for (String c : calls) {
            v.visitInsn(org.objectweb.asm.Opcodes.ACONST_NULL);
            v.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKEVIRTUAL, c.substring(0, c.indexOf('.')), c.substring(c.indexOf('.') + 1), "()V", false);
        }
        v.visitInsn(org.objectweb.asm.Opcodes.RETURN);
        v.visitMaxs(0, 0);
        v.visitEnd();
        w.visitEnd();
        return w.toByteArray();
    }

    /**
     * Two mods shading two versions of one library: the jar whose copy loses in the game is listed with the members it uses and the served copy lacks
     * (the decision of a launch), and only those.
     */
    @Test
    void conflictsNameTheMembersTheServedCopyLacks(@TempDir Path dir) throws IOException {
        java.util.Map<String, byte[]> a = new java.util.TreeMap<>();
        a.put("moda/ModA.class", caller("moda/ModA", "lib/json/Json.read", "lib/json/Json.old", "lib/json/Json.toString"));
        a.put("lib/json/Json.class", classWithMethods("lib/json/Json", "read", "old", "unused"));
        java.util.Map<String, byte[]> b = new java.util.TreeMap<>();
        b.put("modb/ModB.class", caller("modb/ModB", "lib/json/Json.write"));
        b.put("lib/json/Json.class", classWithMethods("lib/json/Json", "read", "write", "flush", "close"));
        Path ja = jarWith(dir, "a.jar", a);
        Path jb = jarWith(dir, "b.jar", b);
        assertEquals(List.of(new SplitPackageResolver.Conflict(ja, jb, List.of("lib.json.Json.old()V"))),
                SplitPackageResolver.conflicts(List.of(ja, jb), java.util.Map.of(ja, Set.of("moda"), jb, Set.of("modb"))));
        // the same decision as a launch: the shared library holds b's copy
        SplitPackageResolver.Outcome launch = SplitPackageResolver.resolve(List.of(ja, jb), Files.createDirectories(dir.resolve("cache")));
        try (ZipFile shared = new ZipFile(launch.sharedLibrary().toFile())) {
            assertTrue(java.util.Arrays.equals(b.get("lib/json/Json.class"), shared.getInputStream(shared.getEntry("lib/json/Json.class")).readAllBytes()));
        }
    }

    /** A mod and its fork (one mod id, one package, different code) are never installed together: neither is judged by the other's classes. */
    @Test
    void alternativesOfOneModAreNoConflict(@TempDir Path dir) throws IOException {
        java.util.Map<String, byte[]> mod = new java.util.TreeMap<>();
        mod.put("com/ntm/Main.class", caller("com/ntm/Main", "com/ntm/dim/Body.level"));
        mod.put("com/ntm/dim/Body.class", classWithMethods("com/ntm/dim/Body", "level"));
        java.util.Map<String, byte[]> fork = new java.util.TreeMap<>();
        fork.put("com/ntm/Main.class", caller("com/ntm/Main", "com/ntm/dim/Body.space"));
        fork.put("com/ntm/dim/Body.class", classWithMethods("com/ntm/dim/Body", "space", "orbit"));
        Path jm = jarWith(dir, "mod.jar", mod);
        Path jf = jarWith(dir, "fork.jar", fork);
        java.util.Map<Path, Set<String>> ids = java.util.Map.of(jm, Set.of("ntm"), jf, Set.of("NTM", "ntmspace"));
        assertEquals(List.of(jm), SplitPackageResolver.withoutAlternatives(List.of(jm, jf), ids));
        assertEquals(List.of(), SplitPackageResolver.conflicts(List.of(jm, jf), ids));
    }

    /** A member the served copy inherits, or may inherit from a class outside the set, is no conflict; a constructor is never inherited. */
    @Test
    void inheritedMembersAreNoConflict(@TempDir Path dir) throws IOException {
        java.util.Map<String, byte[]> a = new java.util.TreeMap<>();
        a.put("moda/ModA.class", caller("moda/ModA", "lib/x/Child.go", "lib/x/Block.tick"));
        a.put("lib/x/Child.class", classWithMethods("lib/x/Child", "go"));
        a.put("lib/x/Block.class", classWithMethods("lib/x/Block", "tick"));
        java.util.Map<String, byte[]> b = new java.util.TreeMap<>();
        b.put("lib/x/Child.class", subclass("lib/x/Child", "lib/x/Base", "a", "b"));
        b.put("lib/x/Base.class", classWithMethods("lib/x/Base", "go"));
        b.put("lib/x/Block.class", subclass("lib/x/Block", "net/minecraft/Block", "c", "d"));
        Path ja = jarWith(dir, "a.jar", a);
        Path jb = jarWith(dir, "b.jar", b);
        assertEquals(List.of(), SplitPackageResolver.conflicts(List.of(ja, jb), java.util.Map.of()));
    }

    private static byte[] subclass(String name, String superName, String... methods) {
        org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(0);
        new org.objectweb.asm.ClassReader(classWithMethods(name, methods)).accept(new org.objectweb.asm.ClassVisitor(org.objectweb.asm.Opcodes.ASM9, w) {
            @Override
            public void visit(int version, int access, String n, String signature, String s, String[] interfaces) {
                super.visit(version, access, n, signature, superName, interfaces);
            }
        }, 0);
        return w.toByteArray();
    }

    /** A library two jars ship in two versions: core richer in a, type richer in b. Picked per package the game served a mix of both versions. */
    private static java.util.Map<String, byte[]> twoPackageLibrary(String owner, int coreMethods, int typeMethods) {
        java.util.Map<String, byte[]> m = new java.util.TreeMap<>();
        m.put(owner + "/Main.class", classWithMethods(owner + "/Main", "init"));
        String[] core = new String[coreMethods], type = new String[typeMethods];
        for (int i = 0; i < coreMethods; i++) core[i] = "c" + i;
        for (int i = 0; i < typeMethods; i++) type[i] = "t" + i;
        m.put("lib/json/core/Core.class", classWithMethods("lib/json/core/Core", core));
        m.put("lib/json/type/Type.class", classWithMethods("lib/json/type/Type", type));
        return m;
    }

    @Test
    void oneCopyServesTheWholeLibraryByMembers(@TempDir Path dir) throws IOException {
        java.util.Map<String, byte[]> a = twoPackageLibrary("moda", 10, 3); // 13 members in all
        java.util.Map<String, byte[]> b = twoPackageLibrary("modb", 5, 4);  // 9: richer in type alone
        Path ja = jarWith(dir, "a.jar", a);
        Path jb = jarWith(dir, "b.jar", b);
        SplitPackageResolver.Outcome out = SplitPackageResolver.resolve(List.of(ja, jb), Files.createDirectories(dir.resolve("cache")));
        try (ZipFile z = new ZipFile(out.sharedLibrary().toFile())) {
            assertTrue(java.util.Arrays.equals(a.get("lib/json/core/Core.class"), z.getInputStream(z.getEntry("lib/json/core/Core.class")).readAllBytes()));
            assertTrue(java.util.Arrays.equals(a.get("lib/json/type/Type.class"), z.getInputStream(z.getEntry("lib/json/type/Type.class")).readAllBytes()),
                    "type comes from the same copy as core, not from the copy richer in that package alone");
        }
        assertEquals(1, out.libraries().size(), out.libraries().toString());
        String line = out.libraries().get(0);
        assertTrue(line.startsWith("lib.json (2 package(s)): a.jar (no version, 13 members) serves it, by members; over b.jar (no version, 9 members)"), line);
        assertTrue(line.endsWith("[1 member(s) the winner lacks: lib.json.type.Type.t3()V]"), line);
        // a warm launch reads the decision back (the log names it every launch)
        assertEquals(out.libraries(), SplitPackageResolver.resolve(List.of(ja, jb), dir.resolve("cache")).libraries());
    }

    @Test
    void theHigherMavenVersionServesTheLibrary(@TempDir Path dir) throws IOException {
        java.util.Map<String, byte[]> a = twoPackageLibrary("moda", 10, 3);
        a.put("META-INF/maven/lib.json/json-core/pom.properties", "groupId=lib.json\nartifactId=json-core\nversion=2.9.10\n".getBytes());
        java.util.Map<String, byte[]> b = twoPackageLibrary("modb", 5, 4);
        b.put("META-INF/maven/lib.json/json-core/pom.properties", "groupId=lib.json\nartifactId=json-core\nversion=2.14.0\n".getBytes());
        Path ja = jarWith(dir, "a.jar", a);
        Path jb = jarWith(dir, "b.jar", b);
        SplitPackageResolver.Outcome out = SplitPackageResolver.resolve(List.of(ja, jb), Files.createDirectories(dir.resolve("cache")));
        try (ZipFile z = new ZipFile(out.sharedLibrary().toFile())) {
            assertTrue(java.util.Arrays.equals(b.get("lib/json/core/Core.class"), z.getInputStream(z.getEntry("lib/json/core/Core.class")).readAllBytes()),
                    "2.14.0 wins over the richer 2.9.10");
            assertTrue(java.util.Arrays.equals(b.get("lib/json/type/Type.class"), z.getInputStream(z.getEntry("lib/json/type/Type.class")).readAllBytes()));
        }
        assertEquals(List.of("lib.json (2 package(s)): b.jar (json-core 2.14.0, 9 members) serves it, by version; over a.jar (json-core 2.9.10, 13 members) "
                + "[5 member(s) the winner lacks: lib.json.core.Core.c5()V, lib.json.core.Core.c6()V, lib.json.core.Core.c7()V, ...]"), out.libraries());
    }

    private static byte[] pom(String group, String artifact, String version) {
        return ("groupId=" + group + "\nartifactId=" + artifact + "\nversion=" + version + "\n").getBytes();
    }

    /** The jar serving {@code lib/json/core/Core} of the two libraries, whose metadata are the given {artifact, version} pairs. */
    private static String server(Path dir, String[][] pomsOfA, String[][] pomsOfB) throws IOException {
        Files.createDirectories(dir);
        java.util.Map<String, byte[]> a = twoPackageLibrary("moda", 10, 3), b = twoPackageLibrary("modb", 5, 4);
        for (String[] p : pomsOfA) a.put("META-INF/maven/lib.json/" + p[0] + "/pom.properties", pom("lib.json", p[0], p[1]));
        for (String[] p : pomsOfB) b.put("META-INF/maven/lib.json/" + p[0] + "/pom.properties", pom("lib.json", p[0], p[1]));
        SplitPackageResolver.Outcome out = SplitPackageResolver.resolve(List.of(jarWith(dir, "a.jar", a), jarWith(dir, "b.jar", b)), Files.createDirectories(dir.resolve("cache")));
        try (ZipFile z = new ZipFile(out.sharedLibrary().toFile())) {
            return java.util.Arrays.equals(a.get("lib/json/core/Core.class"), z.getInputStream(z.getEntry("lib/json/core/Core.class")).readAllBytes()) ? "a" : "b";
        }
    }

    @Test
    void onlyVersionsOfTheSameArtifactAreCompared(@TempDir Path dir) throws IOException {
        // a has more members, b the higher number
        assertEquals("b", server(dir.resolve("same"), new String[][] {{"core", "2.9.10"}}, new String[][] {{"core", "2.13.0"}}));
        assertEquals("a", server(dir.resolve("other"), new String[][] {{"core", "2.9.10"}}, new String[][] {{"bind", "2.13.0"}}), "two artifacts have no common version");
        assertEquals("a", server(dir.resolve("one"), new String[][] {}, new String[][] {{"core", "2.13.0"}}), "one copy without a version");
        assertEquals("b", server(dir.resolve("extra"), new String[][] {{"core", "2.9.10"}, {"xml", "9.0"}}, new String[][] {{"core", "2.13.0"}}), "the common artifact decides");
        assertEquals("a", server(dir.resolve("mixed"), new String[][] {{"core", "2.9.10"}, {"bind", "2.14.0"}}, new String[][] {{"core", "2.13.0"}, {"bind", "2.9.0"}}),
                "artifacts that contradict each other decide nothing");
        assertEquals("a", server(dir.resolve("equal"), new String[][] {{"core", "2.9"}}, new String[][] {{"core", "2.9.0"}}), "one version: the members decide");
    }

    @Test
    void tiesDoNotDependOnTheOrderOfTheJars(@TempDir Path dir) throws IOException {
        // the same number of members, other names: whichever jar the folder lists first, one copy serves the library, and a class only the losers have too
        java.util.List<Path> jars = new java.util.ArrayList<>();
        for (String n : List.of("a", "b", "c")) {
            java.util.Map<String, byte[]> m = new java.util.TreeMap<>();
            m.put("mod" + n + "/Main.class", classWithMethods("mod" + n + "/Main", "init"));
            m.put("lib/json/core/Core.class", classWithMethods("lib/json/core/Core", "from" + n));
            m.put("lib/json/type/Type.class", classWithMethods("lib/json/type/Type", "from" + n));
            if (!n.equals("a")) m.put("lib/json/type/Extra.class", classWithMethods("lib/json/type/Extra", "from" + n));
            else m.put("lib/json/type/Other.class", classWithMethods("lib/json/type/Other", "from" + n));
            jars.add(jarWith(dir, n + ".jar", m));
        }
        java.util.Map<String, List<Byte>> expected = null;
        List<String> lines = null;
        int run = 0;
        for (int[] order : new int[][] {{0, 1, 2}, {2, 1, 0}, {1, 2, 0}, {1, 0, 2}}) {
            SplitPackageResolver.Outcome out = SplitPackageResolver.resolve(List.of(jars.get(order[0]), jars.get(order[1]), jars.get(order[2])),
                    Files.createDirectories(dir.resolve("cache" + run++)));
            java.util.Map<String, List<Byte>> served = new java.util.TreeMap<>();
            try (ZipFile z = new ZipFile(out.sharedLibrary().toFile())) {
                for (ZipEntry e : java.util.Collections.list(z.entries())) {
                    if (!e.getName().endsWith(".class")) continue;
                    List<Byte> bytes = new java.util.ArrayList<>();
                    for (byte x : z.getInputStream(e).readAllBytes()) bytes.add(x);
                    served.put(e.getName(), bytes);
                }
            }
            if (expected == null) {
                expected = served;
                lines = out.libraries();
                assertEquals(4, served.size(), served.keySet().toString());
            }
            assertEquals(expected, served);
            assertEquals(lines, out.libraries());
        }
    }

    @Test
    void libraryRootsAndVersions() {
        assertEquals("com/fasterxml/jackson", SplitPackageResolver.libraryRoot("com/fasterxml/jackson/databind/type"));
        assertEquals("kotlin/collections", SplitPackageResolver.libraryRoot("kotlin/collections/builders"));
        assertEquals("gnu", SplitPackageResolver.libraryRoot("gnu"));
        assertTrue(SplitPackageResolver.compareVersions("2.14.0", "2.9.10") > 0);
        assertEquals(0, SplitPackageResolver.compareVersions("1.0", "1.0.0"));
        assertTrue(SplitPackageResolver.compareVersions("2.9.10", "2.13.0") < 0);
        assertTrue(SplitPackageResolver.compareVersions("2.9.10.8", "2.9.10") > 0);
        assertTrue(SplitPackageResolver.compareVersions("1.2-rc1", "1.2-beta") > 0);
        assertTrue(SplitPackageResolver.compareVersions("1.2", "1.2-rc1") > 0);
        assertTrue(SplitPackageResolver.compareVersions("1.2.1-rc1", "1.2") > 0);
    }

    @Test
    void jarsWithoutSharedPackagesHaveNoConflict(@TempDir Path dir) throws IOException {
        Path ja = jarWith(dir, "a.jar", java.util.Map.of("moda/ModA.class", classWithMethods("moda/ModA", "init")));
        Path jb = jarWith(dir, "b.jar", java.util.Map.of("modb/ModB.class", classWithMethods("modb/ModB", "init")));
        assertTrue(SplitPackageResolver.conflicts(List.of(ja, jb), java.util.Map.of()).isEmpty());
    }

    /** A minimal generated mod entry: its own class literal in the constructor (as ModConstructors1201 writes for injectSubscribers). */
    private static byte[] entryClass(String name) {
        org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(org.objectweb.asm.ClassWriter.COMPUTE_MAXS);
        w.visit(org.objectweb.asm.Opcodes.V17, org.objectweb.asm.Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        w.visitAnnotation("Lnet/neoforged/fml/common/Mod;", true).visitEnd();
        org.objectweb.asm.MethodVisitor m = w.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        m.visitCode();
        m.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
        m.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        m.visitLdcInsn(org.objectweb.asm.Type.getObjectType(name));
        m.visitInsn(org.objectweb.asm.Opcodes.POP);
        m.visitInsn(org.objectweb.asm.Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        return w.toByteArray();
    }

    private static Path jarWith(Path dir, String name, java.util.Map<String, byte[]> entries) throws IOException {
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

    @Test
    void modEntriesStayInTheirOwnJar(@TempDir Path dir) throws IOException {
        // two modules of one mod keep their main classes in one package (ProjectRed: mrtjp/projectred/ProjectRedCore and ProjectRedTransmission)
        java.util.Map<String, byte[]> core = new java.util.TreeMap<>();
        core.put("mrtjp/projectred/ProjectRedCore.class", new byte[] {1});
        core.put("mrtjp/projectred/ProjectRedCore_LcModEntry.class", entryClass("mrtjp/projectred/ProjectRedCore_LcModEntry"));
        core.put("mrtjp/projectred/core/Big.class", new byte[] {1});
        java.util.Map<String, byte[]> wires = new java.util.TreeMap<>();
        wires.put("mrtjp/projectred/ProjectRedTransmission.class", new byte[] {1});
        wires.put("mrtjp/projectred/ProjectRedTransmission_LcModEntry.class", entryClass("mrtjp/projectred/ProjectRedTransmission_LcModEntry"));
        Path a = jarWith(dir, "core.jar", core);
        Path b = jarWith(dir, "transmission.jar", wires);
        Path cache = Files.createDirectory(dir.resolve("cache"));
        SplitPackageResolver.Outcome out = SplitPackageResolver.resolve(List.of(a, b), cache);
        String moved = SplitPackageResolver.relocatedEntry("mrtjp/projectred/ProjectRedTransmission_LcModEntry");
        assertEquals("legacyconnector_entry/mrtjp_projectred_ProjectRedTransmission/ProjectRedTransmission_LcModEntry", moved);
        try (ZipFile owner = new ZipFile(out.jars().get(0).toFile()); ZipFile donor = new ZipFile(out.jars().get(1).toFile())) {
            assertNotNull(owner.getEntry("mrtjp/projectred/ProjectRedTransmission.class"));
            assertNotNull(owner.getEntry("mrtjp/projectred/ProjectRedCore_LcModEntry.class"));
            assertNull(owner.getEntry("mrtjp/projectred/ProjectRedTransmission_LcModEntry.class"));
            assertNull(donor.getEntry("mrtjp/projectred/ProjectRedTransmission_LcModEntry.class"));
            var entry = donor.getEntry(moved + ".class");
            assertNotNull(entry);
            org.objectweb.asm.tree.ClassNode n = new org.objectweb.asm.tree.ClassNode();
            new org.objectweb.asm.ClassReader(donor.getInputStream(entry).readAllBytes()).accept(n, 0);
            assertEquals(moved, n.name);
            assertEquals(1, n.visibleAnnotations.size());
            // its own class literal follows the move
            assertTrue(n.methods.get(0).instructions.toArray().length > 0);
            boolean selfLiteral = false;
            for (var insn : n.methods.get(0).instructions) {
                if (insn instanceof org.objectweb.asm.tree.LdcInsnNode ldc && ldc.cst instanceof org.objectweb.asm.Type ty) selfLiteral = ty.getInternalName().equals(moved);
            }
            assertTrue(selfLiteral);
        }
    }
}
