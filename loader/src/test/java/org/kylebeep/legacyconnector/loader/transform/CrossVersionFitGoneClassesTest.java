package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyModDecl;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/** A mod whose API lost a class between the versions: the calls into what is still there link, the class that is gone does not. */
class CrossVersionFitGoneClassesTest {
    @TempDir
    Path dir;

    private static byte[] type(String name) {
        ClassWriter w = new ClassWriter(0);
        w.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        var m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "make", "()V", null, null);
        m.visitCode();
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        return w.toByteArray();
    }

    private static byte[] caller(String name, String... owners) {
        ClassWriter w = new ClassWriter(0);
        w.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        var m = w.visitMethod(Opcodes.ACC_PUBLIC, "run", "()V", null, null);
        m.visitCode();
        for (String owner : owners) m.visitMethodInsn(Opcodes.INVOKESTATIC, owner, "make", "()V", false);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 1);
        m.visitEnd();
        w.visitEnd();
        return w.toByteArray();
    }

    private LegacyJar jar(String file, LegacyVersion version, String id, String main, Map<String, byte[]> classes) throws IOException {
        Path path = dir.resolve(file);
        try (var out = new ZipOutputStream(Files.newOutputStream(path))) {
            for (var e : classes.entrySet()) {
                out.putNextEntry(new ZipEntry(e.getKey() + ".class"));
                out.write(e.getValue());
                out.closeEntry();
            }
        }
        LegacyJar jar = new LegacyJar(path);
        jar.version = version;
        LegacyModDecl m = new LegacyModDecl();
        m.legacyId = id;
        m.mainClass = main;
        jar.mods.add(m);
        return jar;
    }

    private CrossVersionFit.Result fit(String... called) throws IOException {
        return filled(null, called);
    }

    private CrossVersionFit.Result filled(String table, String... called) throws IOException {
        LegacyJar guide = jar("guide.jar", LegacyVersion.V1_12_2, "guide", "author.guide.GuideMod", Map.of("author/guide/GuideMod", type("author/guide/GuideMod"),
                "author/guide/api/Book", type("author/guide/api/Book")));
        LegacyJar magic = jar("magic.jar", LegacyVersion.V1_7_10, "magic", "magic.Magic", Map.of("magic/Magic", caller("magic/Magic", called)));
        return CrossVersionFit.compute(List.of(guide, magic), null,
                table == null ? null : () -> new ByteArrayInputStream(table.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void aModWithAllItsClassesCountsAsLoaded() throws IOException {
        assertEquals(Set.of("1.7.10:guide"), fit("author/guide/api/Book").fit());
        assertEquals(Set.of("1.7.10:guide"), fit("author/guide/api/Book", "someone/elses/Api").fit(), "a class of a mod that is not installed says nothing about this one");
    }

    @Test
    void aModThatLostAClassDoesNot() throws IOException {
        var result = fit("author/guide/api/Book", "author/guide/entries/TextEntry");
        assertEquals(Set.of(), result.fit());
        assertEquals(Set.of("1.7.10:guide"), result.unfit());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("author.guide.entries.TextEntry is missing")), result.notes().toString());
    }

    /** A mod whose main class lies beside its API ({@code guide.common.GuideMod}, {@code guide.api...}), and which bundles another project's. */
    private CrossVersionFit.Result beside(String... called) throws IOException {
        LegacyJar guide = jar("beside.jar", LegacyVersion.V1_7_10, "guide", "guide.common.GuideMod", Map.of("guide/common/GuideMod", type("guide/common/GuideMod"),
                "guide/api/pages/Page", type("guide/api/pages/Page"), "power/api/Cell", type("power/api/Cell")));
        LegacyJar magic = jar("caller.jar", LegacyVersion.V1_12_2, "magic", "magic.Magic", Map.of("magic/Magic", caller("magic/Magic", called)));
        return CrossVersionFit.compute(List.of(guide, magic), null, null);
    }

    @Test
    void aClassGoneFromTheApiBesideTheMainClassCounts() throws IOException {
        assertEquals(Set.of("1.12.2:guide"), beside("guide/api/pages/Page").fit());
        var result = beside("guide/api/pages/Page", "guide/api/pages/PageEvent");
        assertEquals(Set.of(), result.fit());
        assertEquals(Set.of("1.12.2:guide"), result.unfit());
        assertEquals(Set.of("1.12.2:guide"), beside("guide/api/pages/Page", "power/api/Wire").fit(), "another project's API it bundles is not its own");
    }

    /** The calls of a class into {@code guide} (1.7.10) whose bytes the test wrote; {@code note}: a package of the guide that holds only its note. */
    private CrossVersionFit.Result with(byte[] caller, boolean note) throws IOException {
        var classes = new java.util.HashMap<>(Map.of("guide/common/GuideMod", type("guide/common/GuideMod"), "guide/api/pages/Page", type("guide/api/pages/Page")));
        if (note) classes.put("guide/api/book/package-info", type("guide/api/book/package-info"));
        LegacyJar guide = jar("used.jar", LegacyVersion.V1_7_10, "guide", "guide.common.GuideMod", classes);
        LegacyJar magic = jar("user.jar", LegacyVersion.V1_12_2, "magic", "magic.Magic", Map.of("magic/Magic", caller));
        return CrossVersionFit.compute(List.of(guide, magic), null, null);
    }

    private static byte[] naming(java.util.function.Consumer<ClassWriter> head, String[] interfaces, java.util.function.Consumer<org.objectweb.asm.MethodVisitor> body) {
        ClassWriter w = new ClassWriter(0);
        w.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, "magic/Magic", null, "java/lang/Object", interfaces);
        head.accept(w);
        var m = w.visitMethod(Opcodes.ACC_PUBLIC, "run", "()V", null, null);
        m.visitCode();
        body.accept(m);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(2, 1);
        m.visitEnd();
        w.visitEnd();
        return w.toByteArray();
    }

    /** Each caller also calls a class the guide has: a mod nothing links to has no verdict at all. */
    @Test
    void aGoneClassThatIsOnlyNamedIsNotMissing() {
        String gone = "guide/api/pages/PageModel", page = "guide/api/pages/Page";
        java.util.function.Consumer<org.objectweb.asm.MethodVisitor> callsPage = m -> m.visitMethodInsn(Opcodes.INVOKESTATIC, page, "make", "()V", false);
        Set<String> fits = Set.of("1.12.2:guide");
        assertAll(
                () -> assertEquals(fits, with(naming(w -> w.visitInnerClass(gone + "$Loader", gone, "Loader", Opcodes.ACC_STATIC), null, callsPage), false).fit(),
                        "the outer class of a nested one"),
                () -> assertEquals(fits, with(naming(w -> {}, new String[] {gone}, callsPage), false).fit(), "an interface is taken off the class"),
                () -> assertEquals(fits, with(caller("magic/Magic", page, "guide/api/book/BookEvent"), true).fit(), "a package that holds only its note is no API"));
    }

    /** The reason is asked for: a mod is also in no {@code fit} when nothing links to it, or when a member is missing. */
    private void missing(String gone, java.util.function.Consumer<ClassWriter> head, java.util.function.Consumer<org.objectweb.asm.MethodVisitor> body, String how) throws IOException {
        var result = with(naming(head, null, body), false);
        assertEquals(Set.of(), result.fit(), how);
        assertTrue(result.notes().stream().anyMatch(n -> n.contains(gone.replace('/', '.') + " is missing (named by magic.Magic)")), how + ": " + result.notes());
    }

    @Test
    void aGoneClassTheCodeNeedsIsMissing() {
        String gone = "guide/api/pages/PageModel", page = "guide/api/pages/Page";
        assertAll(
                () -> missing(gone, w -> {}, m -> {
                    m.visitTypeInsn(Opcodes.NEW, gone);
                    m.visitInsn(Opcodes.POP);
                }, "made"),
                () -> missing(gone, w -> {}, m -> {
                    m.visitInsn(Opcodes.ACONST_NULL);
                    m.visitTypeInsn(Opcodes.CHECKCAST, "[L" + gone + ";");
                    m.visitInsn(Opcodes.POP);
                }, "cast to an array of it"),
                () -> missing(gone, w -> {}, m -> {
                    m.visitFieldInsn(Opcodes.GETSTATIC, gone, "MAIN", "Ljava/lang/Object;");
                    m.visitInsn(Opcodes.POP);
                }, "read"),
                // in the signature of a method called on what is there: the class also has to stand in the pool
                () -> missing(gone, w -> w.visitInnerClass(gone, page, "Model", Opcodes.ACC_STATIC), m -> {
                    m.visitInsn(Opcodes.ACONST_NULL);
                    m.visitMethodInsn(Opcodes.INVOKESTATIC, page, "make", "(L" + gone + ";)V", false);
                }, "asked for by a method of the API"));
    }

    /** The ids 1.7.10 mods do not see when {@code magic} calls {@code calls} and the 1.12.2 jars are {@code hosted} ({@code id main class, class, ...}). */
    private Set<String> unseen(List<String> calls, String[]... hosted) throws IOException {
        List<LegacyJar> jars = new java.util.ArrayList<>();
        for (String[] h : hosted) {
            var classes = new java.util.HashMap<String, byte[]>();
            for (int i = 1; i < h.length; i++) classes.put(h[i], type(h[i]));
            jars.add(jar(h[0] + ".jar", LegacyVersion.V1_12_2, h[0], h[1].replace('/', '.'), classes));
        }
        jars.add(jar("magic.jar", LegacyVersion.V1_7_10, "magic", "magic.Magic", Map.of("magic/Magic", caller("magic/Magic", calls.toArray(new String[0])))));
        return CrossVersionFit.compute(jars, null, null).unfit();
    }

    /** One author's mods with classes in one package: whose class is gone may not hang on the order a hash map or the mod folder gives. */
    @Test
    void aPackageOfSeveralJarsIsTheNearestMods() throws IOException {
        for (int i = 0; i < 24; i++) {
            // the library's package, of which the other mod bundles a class; the class names differ so that the map's order does
            String lib = "author/lib/api" + i + "/";
            String[] library = {"library", "author/lib/core/Library", lib + "Part" + i}, user = {"user", "author/user/UserMod", lib + "Copied" + i};
            List<String> calls = List.of(lib + "Part" + i, lib + "Copied" + i, lib + "Gone");
            assertEquals(Set.of("1.7.10:library"), unseen(calls, library, user), "library first, " + i);
            assertEquals(Set.of("1.7.10:library"), unseen(calls, user, library), "library last, " + i);
            // neither is nearer: the class may have been either's
            String both = "author/shared" + i + "/";
            library[2] = both + "Part" + i;
            user[2] = both + "Copied" + i;
            calls = List.of(both + "Part" + i, both + "Copied" + i, both + "Gone");
            assertEquals(Set.of("1.7.10:library", "1.7.10:user"), unseen(calls, library, user), "nobody's, " + i);
            assertEquals(Set.of("1.7.10:library", "1.7.10:user"), unseen(calls, user, library), "nobody's, the other way round, " + i);
        }
    }

    @Test
    void twoJarsWithOneMainPackageBothOwnIt() throws IOException {
        String[] core = {"core", "author/mod/main/Core"}, addon = {"addon", "author/mod/main/Addon"};
        List<String> calls = List.of("author/mod/main/Core", "author/mod/main/Addon", "author/mod/main/deep/Gone");
        assertEquals(Set.of("1.7.10:core", "1.7.10:addon"), unseen(calls, core, addon));
        assertEquals(Set.of("1.7.10:core", "1.7.10:addon"), unseen(calls, addon, core));
        // a module that has the package is the one that lost the class
        String[] module = {"addon", "author/mod/main/Addon", "author/mod/main/deep/Part"};
        assertEquals(Set.of("1.7.10:addon"), unseen(calls, core, module));
        assertEquals(Set.of("1.7.10:addon"), unseen(calls, module, core));
    }

    /** {@code dev.author}, {@code com.github.author}: a bundled library of somebody else under the same first names is not the mod's own API. */
    @Test
    void anotherAuthorUnderACommonNameIsAnotherAuthor() {
        assertAll(java.util.stream.Stream.of("com/", "dev/", "xyz/", "gg/", "kr/", "link/", "tk/", "top/", "com/github/", "io/github/", "net/mcreator/").map(root -> () -> {
            String main = root + "author/guide/core/GuideMod", page = root + "author/guide/api/Page", bundled = root + "someone/lib/Part";
            assertEquals(Set.of(), unseen(List.of(page, bundled, root + "someone/lib/Gone"), new String[] {"guide", main, page, bundled}), root + ": a library it bundles");
            assertEquals(Set.of("1.7.10:guide"), unseen(List.of(page, root + "author/guide/api/Gone"), new String[] {"guide", main, page, bundled}), root + ": its own API");
        }));
    }

    @Test
    void aClassThatIsGoneButFilledIsNotMissing() throws IOException {
        String api = "api\t1.7.10\tauthor/guide/GuideMod\t1.12.2:guide\n", gone = "author/guide/network/Packets";
        assertEquals(Set.of("1.7.10:guide"), filled(api + "members\t" + gone + "\tfills/Guide\tmake,send\n", "author/guide/api/Book", gone).fit(), "its members are filled");
        assertEquals(Set.of("1.7.10:guide"), filled(api + "class\t" + gone + "\tfills/Packets\n", "author/guide/api/Book", gone).fit(), "another class stands for it");
        assertEquals(Set.of(), filled(api + "members\t" + gone + "\tfills/Guide\tsend\n", "author/guide/api/Book", gone).fit(), "the member called is not filled");
    }
}
