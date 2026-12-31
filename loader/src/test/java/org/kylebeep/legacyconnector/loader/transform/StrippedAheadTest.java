package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyModDecl;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;

/**
 * An add-on's handler for an event the installed release of the other mod does not have: the translation takes it out (nothing calls it, its signature names
 * a class that exists nowhere), so it says nothing about whether the add-on works with that mod. {@link StrippedAhead} has to name the methods the
 * translation takes out, no others and none less.
 */
class StrippedAheadTest {
    private static final String PAGE = "guide/api/pages/Page", GONE = "guide/api/pages/PageEvent";

    @TempDir
    Path dir;

    @AfterEach
    void close() {
        ModernLibraries.closeAll();
    }

    private static byte[] cls(String name, Consumer<ClassWriter> members) {
        ClassWriter w = new ClassWriter(0);
        w.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        members.accept(w);
        w.visitEnd();
        return w.toByteArray();
    }

    private static void method(ClassWriter w, int access, String name, String desc, Consumer<MethodVisitor> body) {
        MethodVisitor m = w.visitMethod(access, name, desc, null, null);
        m.visitCode();
        body.accept(m);
        if (desc.endsWith("V")) {
            m.visitInsn(Opcodes.RETURN);
        } else {
            m.visitInsn(Opcodes.ACONST_NULL);
            m.visitInsn(Opcodes.ARETURN);
        }
        m.visitMaxs(4, 4);
        m.visitEnd();
    }

    private static void make(MethodVisitor m, String owner) {
        m.visitMethodInsn(Opcodes.INVOKESTATIC, owner, "make", "()V", false);
    }

    private static byte[] api(String name) {
        return cls(name, w -> method(w, Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "make", "()V", m -> {}));
    }

    private static byte[] zip(Map<String, byte[]> entries) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var out = new ZipOutputStream(bytes)) {
            for (var e : entries.entrySet()) {
                out.putNextEntry(new ZipEntry(e.getKey()));
                out.write(e.getValue());
                out.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    private LegacyJar jar(String file, LegacyVersion version, String id, String main, Map<String, byte[]> entries) throws IOException {
        Path path = dir.resolve(file);
        Files.write(path, zip(entries));
        LegacyJar jar = new LegacyJar(path);
        jar.version = version;
        LegacyModDecl m = new LegacyModDecl();
        m.legacyId = id;
        m.name = id;
        m.version = "1.0";
        m.mainClass = main;
        jar.mods.add(m);
        return jar;
    }

    private static LegacyJarTransformer transformer(ShimIndex shim) {
        return new LegacyJarTransformer(shim, StrippedAheadTest.class.getClassLoader());
    }

    private LegacyJar guide() throws IOException {
        return jar("guide.jar", LegacyVersion.V1_7_10, "guide", "guide.common.GuideMod",
                Map.of("guide/common/GuideMod.class", api("guide/common/GuideMod"), PAGE + ".class", api(PAGE)));
    }

    private LegacyJar magic(Consumer<ClassWriter> more) throws IOException {
        return jar("magic.jar", LegacyVersion.V1_12_2, "magic", "magic.Magic", Map.of("magic/Magic.class", cls("magic/Magic", w -> {
            method(w, Opcodes.ACC_PUBLIC, "run", "()V", m -> make(m, PAGE));
            more.accept(w);
        })));
    }

    private CrossVersionFit.Result fit(Consumer<ClassWriter> more) throws IOException {
        List<LegacyJar> jars = List.of(guide(), magic(more));
        return CrossVersionFit.compute(jars, null, null, transformer(new ShimIndex(new HashMap<>())).strippedAhead(jars));
    }

    private static final Set<String> FITS = Set.of("1.12.2:guide");

    @Test
    void aHandlerForAnEventThatIsGoneIsNoUse() {
        assertAll(
                () -> assertEquals(FITS, fit(w -> method(w, Opcodes.ACC_PUBLIC, "onPage", "(L" + GONE + ";)V", m -> make(m, GONE))).fit(), "handler"),
                () -> assertEquals(FITS, fit(w -> method(w, Opcodes.ACC_PUBLIC, "pages", "()[L" + GONE + ";", m -> make(m, GONE))).fit(), "getter"),
                () -> assertEquals(FITS, fit(w -> method(w, Opcodes.ACC_PUBLIC, "onOther", "(Lsomeone/elses/Event;)V", m -> make(m, GONE))).fit(),
                        "a third mod's event, which nothing installed has"),
                () -> assertEquals(FITS, fit(w -> method(w, Opcodes.ACC_PUBLIC, "onPage", "(L" + GONE + ";)V",
                        m -> m.visitMethodInsn(Opcodes.INVOKESTATIC, PAGE, "turn", "()V", false))).fit(), "it calls a method that is gone too"));
    }

    @Test
    void whatStaysInTheClassStillCounts() {
        Consumer<ClassWriter> handler = w -> method(w, Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "onPage", "(L" + GONE + ";)V", m -> make(m, GONE));
        Handle handle = new Handle(Opcodes.H_INVOKESTATIC, "magic/Magic", "onPage", "(L" + GONE + ";)V", false);
        assertAll(
                () -> absent(w -> method(w, Opcodes.ACC_PUBLIC, "tick", "()V", m -> make(m, GONE)), "the signature does not name it"),
                () -> absent(handler.andThen(w -> method(w, Opcodes.ACC_PUBLIC, "tick", "()V", m -> {
                    m.visitInsn(Opcodes.ACONST_NULL);
                    m.visitMethodInsn(Opcodes.INVOKESTATIC, "magic/Magic", "onPage", "(L" + GONE + ";)V", false);
                })), "the mod calls it"),
                () -> absent(handler.andThen(w -> method(w, Opcodes.ACC_PUBLIC, "tick", "()V", m -> {
                    m.visitInvokeDynamicInsn("accept", "()Ljava/util/function/Consumer;", new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory",
                            "metafactory", "()V", false), handle);
                    m.visitInsn(Opcodes.POP);
                })), "the mod hands it on"),
                () -> absent(w -> {
                    MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "(L" + GONE + ";)V", null, null);
                    m.visitCode();
                    m.visitVarInsn(Opcodes.ALOAD, 0);
                    m.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
                    make(m, GONE);
                    m.visitInsn(Opcodes.RETURN);
                    m.visitMaxs(2, 2);
                    m.visitEnd();
                }, "a constructor"));
    }

    private void absent(Consumer<ClassWriter> more, String how) throws IOException {
        var result = fit(more);
        assertEquals(Set.of(), result.fit(), how);
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("guide.api.pages.PageEvent is missing (named by magic.Magic)")), how + ": " + result.notes());
    }

    /** A stored result holds while the classes it found absent are: a build of the layer (or a modern mod) that brings one changes the answer. */
    @Test
    void aStoredResultIsLeftWhenAnAbsentClassAppears() throws IOException {
        String other = "someone/elses/Event", shimmed = "legacyconnector/v1_12_2/" + other;
        List<LegacyJar> jars = List.of(guide(), magic(w -> method(w, Opcodes.ACC_PUBLIC, "onOther", "(L" + other + ";)V", m -> make(m, GONE))));
        Path cache = dir.resolve("cache");
        ShimIndex none = new ShimIndex(new HashMap<>()), has = new ShimIndex(new HashMap<>(Map.of(shimmed, new ClassInfo(shimmed, "java/lang/Object", List.of(), Opcodes.ACC_PUBLIC))));
        assertEquals(FITS, CrossVersionFit.compute(jars, cache, null, transformer(none).strippedAhead(jars)).fit());
        Path file = cache.resolve("cross-version-fit.txt");
        assertTrue(Files.readString(file).contains("\t" + other + "\ttrue"), Files.readString(file));
        Files.writeString(file, Files.readString(file).replace("fit\t1.12.2:guide", "fit\t1.12.2:stored"));
        assertEquals(Set.of("1.12.2:stored"), CrossVersionFit.compute(jars, cache, null, transformer(none).strippedAhead(jars)).fit(), "read from the file");
        assertEquals(Set.of(), CrossVersionFit.compute(jars, cache, null, transformer(has).strippedAhead(jars)).fit(), "the layer has the class now");
    }

    // ---- the same methods as the translation ----

    /** Signatures of every kind of class, each in a method nothing calls, one the jar calls, one it hands on as a handle, and a constructor. */
    private void agree(LegacyVersion version, LegacyVersion source) throws IOException {
        LegacyVersion foreign = version.family() == LegacyVersion.V1_12_2 ? LegacyVersion.V1_7_10 : LegacyVersion.V1_12_2;
        List<String> types = List.of(GONE, "someone/elses/Event", PAGE, "cpw/mods/peer/Chest", "peer/api/Thing", "peer/lib/Nested", "own/lib/Nested", "own/pkg/Own",
                "net/minecraft/item/ItemStack", "net/minecraft/none/Such", "net/minecraftforge/none/Such", "cpw/mods/fml/none/Such", "cpw/mods/other/None",
                "java/util/List", "java/none/Such", "javax/none/Such", "gnu/trove/None", "org/apache/none/Such", "org/objectweb/asm/ClassReader",
                "org/junit/jupiter/api/Test", "org/junit/none/Such", "aab", "NoPackage", "modern/lib/There", "modern/lib/Missing", "shimmed/api/Optional",
                "guide/old/Filled", "guide/old/Members", "org/spongepowered/asm/none/Such", "com/mojang/none/Such", "kotlin/none/Such", "in/native/enum/Such");
        String own = "own/pkg/Own";
        List<Handle> handed = new ArrayList<>();
        Set<String> bare = new TreeSet<>();
        byte[] ownClass = cls(own, w -> {
            int n = 0;
            for (String t : types) {
                n++;
                for (String desc : List.of("(L" + t + ";)V", "()L" + t + ";", "(I[[L" + t + ";Ljava/lang/String;)V")) {
                    int k = n * 10 + desc.length() % 10;
                    method(w, Opcodes.ACC_PUBLIC, "free" + k, desc, m -> {});
                    if (t.indexOf('/') < 0) bare.add("free" + k);
                    method(w, Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "handed" + k, desc, m -> {});
                    handed.add(new Handle(Opcodes.H_INVOKESTATIC, own, "handed" + k, desc, false));
                    method(w, Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "called" + k, desc, m -> {});
                }
                method(w, Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "nested" + n, "(L" + t + ";)V", m -> {});
            }
        });
        byte[] calls = cls("own/pkg/Calls", w -> method(w, Opcodes.ACC_PUBLIC, "all", "()V", m -> {
            for (Handle h : handed) {
                m.visitMethodInsn(Opcodes.INVOKESTATIC, own, h.getName().replace("handed", "called"), h.getDesc(), false);
                m.visitInvokeDynamicInsn("x", "()V", new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory", "()V", false), h);
            }
        }));
        // a library jar inside the jar calls into it as well
        byte[] nestedCalls = cls("own/lib/Nested", w -> method(w, Opcodes.ACC_PUBLIC, "all", "()V", m -> {
            for (int n = 1; n <= types.size(); n++) m.visitMethodInsn(Opcodes.INVOKESTATIC, own, "nested" + n, "(L" + types.get(n - 1) + ";)V", false);
        }));
        LegacyJar mod = jar("own.jar", version, "own", "own.pkg.Own",
                new LinkedHashMap<>(Map.of(own + ".class", ownClass, "own/pkg/Calls.class", calls, "libs/nested.jar", zip(Map.of("own/lib/Nested.class", nestedCalls)))));
        mod.sourceVersion = source;
        mod.mods.get(0).dependencies = "required-after:modern";
        LegacyJar peer = jar("peer.jar", version, "peer", "peer.api.Thing", Map.of("cpw/mods/peer/Chest.class", api("cpw/mods/peer/Chest"),
                "peer/api/Thing.class", api("peer/api/Thing"), "libs/nested.jar", zip(Map.of("peer/lib/Nested.class", api("peer/lib/Nested")))));
        LegacyJar guide = jar("other.jar", foreign, "guide", "guide.common.GuideMod",
                Map.of("guide/common/GuideMod.class", api("guide/common/GuideMod"), PAGE + ".class", api(PAGE)));
        List<LegacyJar> jars = List.of(mod, peer, guide);

        Path modern = dir.resolve("modern.jar");
        Files.write(modern, zip(Map.of("modern/lib/There.class", api("modern/lib/There"))));
        String optional = version.shimPrefix() + "shimmed/api/Optional";
        LegacyJarTransformer transformer = transformer(new ShimIndex(new HashMap<>(Map.of(optional, new ClassInfo(optional, "java/lang/Object", List.of(), Opcodes.ACC_PUBLIC)))))
                .modernLibraries(new ModernLibraries(Map.of("modern", new ModernLibraries.Lib("modern", modern, Set.of("modern/lib")))))
                .bundledByOtherVersions(Map.of(version, Set.of("guide/common/GuideMod", PAGE)));
        String table = "api\t" + version.family().id() + "\tguide/common/GuideMod\t" + foreign.id() + ":guide\n"
                + "class\tguide/old/Filled\torg/kylebeep/legacyconnector/fills/Filled\nmembers\tguide/old/Members\torg/kylebeep/legacyconnector/fills/Members\tmake\n";
        Supplier<java.io.InputStream> fills = () -> new ByteArrayInputStream(table.getBytes(StandardCharsets.UTF_8));

        StrippedAhead ahead = transformer.strippedAhead(jars);
        CrossVersionFit.Result fit = CrossVersionFit.compute(jars, null, fills, ahead);
        CrossFillTable filled = fit.fills().getOrDefault(version.family(), CrossFillTable.NONE);
        Set<String> foretold = new TreeSet<>();
        for (String s : ahead.stripped(mod, filled, ownClass)) foretold.add(s.substring(0, s.indexOf('(')));

        transformer.crossVersionFit(fit).presentMods(List.of("own", "peer", "guide"));
        PeerClasses peers = new PeerClasses();
        for (LegacyJar j : List.of(mod, peer)) peers.add(transformer.scan(j, Set.of("cpw/mods/peer/Chest", "peer/api/Thing", "peer/lib/Nested", own, "own/pkg/Calls", "own/lib/Nested")));
        Path out = dir.resolve("out.jar");
        transformer.transform(mod, out, peers.classes());
        Set<String> removed = new TreeSet<>();
        new ClassNodeOf(ownClass).methods().forEach(removed::add);
        try (ZipFile zip = new ZipFile(out.toFile())) {
            new ClassNodeOf(zip.getInputStream(zip.getEntry(own + ".class")).readAllBytes()).methods().forEach(removed::remove);
        }
        assertTrue(removed.size() >= 24 && removed.stream().allMatch(n -> n.startsWith("free")), removed.toString());
        // a name without a package may be a game class by its obfuscated name, which the translation knows only once it has read the jar: such a method counts
        removed.removeAll(bare);
        assertEquals(removed, foretold, version + " from " + source);
    }

    private record ClassNodeOf(byte[] bytes) {
        List<String> methods() {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.SKIP_CODE);
            return node.methods.stream().map(m -> m.name).toList();
        }
    }

    @Test
    void theTranslationTakesOutTheSameMethods() {
        assertAll(
                () -> agree(LegacyVersion.V1_7_10, null),
                () -> agree(LegacyVersion.V1_7_10, LegacyVersion.V1_7_2),
                () -> agree(LegacyVersion.V1_12_2, null),
                () -> agree(LegacyVersion.V1_12_2, LegacyVersion.V1_11_2),
                () -> agree(LegacyVersion.V1_12_2, LegacyVersion.V1_8_9),
                () -> agree(LegacyVersion.V1_6_4, null),
                () -> agree(LegacyVersion.V1_4_7, null));
    }

    /** 1.20.1 jars keep such methods; the classes of Beta and 1.2.5 jars get other names first, so nothing is foretold for them. */
    @Test
    void nothingIsForetoldWhereTheNamesOrTheMethodsStay() throws IOException {
        byte[] handler = cls("magic/Magic", w -> method(w, Opcodes.ACC_PUBLIC, "onPage", "(L" + GONE + ";)V", m -> {}));
        LegacyJar magic = jar("magic.jar", LegacyVersion.V1_20_1, "magic", "magic.Magic", Map.of("magic/Magic.class", handler));
        for (LegacyVersion version : List.of(LegacyVersion.V1_20_1, LegacyVersion.VB1_7_3, LegacyVersion.V1_4_7)) {
            magic.version = version;
            magic.sourceVersion = version == LegacyVersion.V1_4_7 ? LegacyVersion.V1_2_5 : null;
            assertEquals(Set.of(), transformer(new ShimIndex(new HashMap<>())).strippedAhead(List.of(magic)).stripped(magic, CrossFillTable.NONE, handler), version.id());
        }
    }

    /** A class whose code cannot be read stays as it is and stops nothing: the translation reports it later. */
    @Test
    void aClassWithUnreadableCodeIsLeftAsItIs() throws IOException {
        byte[] handler = cls("magic/Magic", w -> {
            method(w, Opcodes.ACC_PUBLIC, "onPage", "(L" + GONE + ";)V", m -> {});
            method(w, Opcodes.ACC_PUBLIC, "broken", "()V", m -> {
                m.visitIntInsn(Opcodes.SIPUSH, 0x5A5B);
                m.visitInsn(Opcodes.POP);
            });
        });
        LegacyJar magic = jar("magic.jar", LegacyVersion.V1_12_2, "magic", "magic.Magic", Map.of("magic/Magic.class", handler));
        StrippedAhead ahead = transformer(new ShimIndex(new HashMap<>())).strippedAhead(List.of(magic));
        assertEquals(Set.of("onPage(L" + GONE + ";)V"), ahead.stripped(magic, CrossFillTable.NONE, handler));
        byte[] unreadable = handler.clone();
        int at = 0;
        while ((unreadable[at] & 0xFF) != Opcodes.SIPUSH || unreadable[at + 1] != 0x5A || unreadable[at + 2] != 0x5B) at++;
        unreadable[at] = (byte) 0xFD; // no instruction has this number
        assertSame(unreadable, ahead.kept(magic, CrossFillTable.NONE, unreadable));
    }
}
