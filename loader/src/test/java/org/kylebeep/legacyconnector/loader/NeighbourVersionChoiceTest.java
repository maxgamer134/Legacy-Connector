package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.loader.mapping.NeighbourMappings;
import org.kylebeep.legacyconnector.loader.mapping.NotchNames;
import org.kylebeep.legacyconnector.loader.transform.NeighbourNames;
import org.kylebeep.legacyconnector.loader.transform.Notch125To147;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** Which release a jar of 1.4 to 1.6.3 is, asked of the whole inspection. A ModLoader mod declares nothing: the letters, the hierarchy and the folder are all there is. */
class NeighbourVersionChoiceTest {
    /** #792: a 1.5.1 mod whose references 1.5.2 explains by half was "a ModLoader mod without evidence", 1.4.7. Needs the name table (-Pmappings125). */
    @Test
    void aModLoaderModOf151IsNotTakenFor147(@TempDir Path dir) throws IOException {
        assumeTrue(NeighbourNames.available("1.5.1"));
        LegacyJar jar = inspect(dir.resolve("mod.zip"), Map.of("mod_Plain", mod("mod_Plain", referencesOf("1.5.1", "1.5.2"))));
        assertEquals(LegacyVersion.V1_5_2, jar.version, jar.versionEvidence);
        assertEquals("1.5.1", jar.neighbour, jar.versionEvidence);
        assertTrue(jar.versionEvidence.startsWith("Minecraft 1.5.1 names"), jar.versionEvidence);
    }

    @Test
    void theFolderDecidesForAJarWithoutAnyEvidence(@TempDir Path dir) throws IOException {
        for (String release : NeighbourNames.FOLDERS) {
            Files.createDirectories(dir.resolve(release));
            LegacyJar jar = inspect(dir.resolve(release).resolve("mod.zip"), Map.of("mod_Plain", mod("mod_Plain", List.of())));
            assertEquals(NeighbourNames.baseOf(release), jar.version.id(), release);
            assertEquals(NeighbourNames.available(release) ? release : null, jar.neighbour, release);
        }
    }

    /** 1.2.3 (1.2.1 and 1.2.2 have the same letters) and 1.3.1: renamed with a table of their own, hosted as 1.2.5 and 1.3.2. */
    @Test
    void theReleasesBefore125And132AreReadInTheirOwnLetters(@TempDir Path dir) throws IOException {
        for (String[] c : new String[][] {{"1.2.3", "1.2.5"}, {"1.3.1", "1.3.2"}}) {
            assumeTrue(Notch125To147.fromResource(c[0]) != null && Notch125To147.fromResource(c[1]) != null);
            var before = Notch125To147.fromResource(c[0])[0];
            var after = Notch125To147.fromResource(c[1])[0];
            List<String[]> own = calls(before, after), its = calls(after, before);
            for (String folder : new String[] {"root", c[0], c[1]}) {
                Files.createDirectories(dir.resolve(folder));
                LegacyJar jar = inspect(dir.resolve(folder).resolve("mod-" + c[0] + ".zip"), Map.of("mod_Plain", mod("mod_Plain", own)));
                assertEquals(c[1], String.valueOf(jar.sourceVersion == null ? null : jar.sourceVersion.id()), folder + ": " + jar.versionEvidence);
                assertEquals(c[0], jar.neighbour, folder + ": " + jar.versionEvidence);
                assertTrue(jar.versionEvidence.startsWith("Minecraft " + c[0] + ","), jar.versionEvidence);
                LegacyJar later = inspect(dir.resolve(folder).resolve("later-" + c[0] + ".zip"), Map.of("mod_Plain", mod("mod_Plain", its)));
                assertEquals(c[1], String.valueOf(later.sourceVersion == null ? null : later.sourceVersion.id()), folder + ": " + later.versionEvidence);
                assertEquals(null, later.neighbour, folder + ": " + later.versionEvidence);
            }
        }
    }

    @Test
    void theFolderOfAnEarlyReleaseDecidesForAJarWithoutAnyEvidence(@TempDir Path dir) throws IOException {
        assumeTrue(Notch125To147.fromResource("1.2.3") != null && Notch125To147.fromResource("1.3.1") != null && Notch125To147.available() && Notch125To147.available(LegacyVersion.V1_3_2));
        for (String[] c : new String[][] {{"1.2.1", "1.2.5", "1.2.3"}, {"1.2.2", "1.2.5", "1.2.3"}, {"1.2.3", "1.2.5", "1.2.3"}, {"1.2.4", "1.2.5", null}, {"1.3.1", "1.3.2", "1.3.1"}}) {
            Files.createDirectories(dir.resolve(c[0]));
            LegacyJar jar = inspect(dir.resolve(c[0]).resolve("mod.zip"), Map.of("mod_Plain", mod("mod_Plain", List.of())));
            assertEquals(c[1], String.valueOf(jar.sourceVersion == null ? null : jar.sourceVersion.id()), c[0] + ": " + jar.versionEvidence);
            assertEquals(c[2], jar.neighbour, c[0]);
        }
    }

    /** #792: the folder of a supported version decides the line, whatever few or partly fitting letters suggest; the letters choose the release in it. A .zip like the reporter's. */
    @Test
    void theFolderOfALineDecidesTheLine(@TempDir Path dir) throws IOException {
        String[] lines = {"1.4.7", "1.5.2", "1.6.4"};
        for (String line : lines) {
            Files.createDirectories(dir.resolve(line));
            LegacyJar bare = inspect(dir.resolve(line).resolve("bare.zip"), Map.of("mod_Plain", mod("mod_Plain", List.of())));
            assertEquals(line, bare.version.id(), bare.versionEvidence);
            for (String letters : lines) {
                if (letters.equals(line)) continue;
                // thirteen references of another line: a hint, no proof
                LegacyJar slight = inspect(dir.resolve(line).resolve("slight-" + letters + ".zip"), Map.of("mod_Plain", mod("mod_Plain", supportedReferences(letters, line).subList(0, 13))));
                assertEquals(line, slight.version.id(), letters + " letters: " + slight.versionEvidence);
                assertEquals(List.of(), slight.notes);
                // forty of them, all the jar has: it lies in the wrong folder
                LegacyJar other = inspect(dir.resolve(line).resolve("other-" + letters + ".zip"), Map.of("mod_Plain", mod("mod_Plain", supportedReferences(letters, line))));
                assertEquals(letters, other.version.id(), "in mods/" + line + ": " + other.versionEvidence);
                assertEquals(List.of("It lies in mods/" + line + "/, but it is a Minecraft " + letters + " mod and is read as one: it belongs in mods/" + letters + "/"), other.notes);
            }
        }
        assumeTrue(NeighbourNames.available("1.5.1"));
        LegacyJar jar = inspect(dir.resolve("1.5.2/1.5.1 Mod v3.0.zip"), Map.of("mod_Plain", mod("mod_Plain", referencesOf("1.5.1", "1.5.2"))));
        assertEquals(LegacyVersion.V1_5_2, jar.version, jar.versionEvidence);
        assertEquals("1.5.1", jar.neighbour, jar.versionEvidence);
        assertEquals(List.of(), jar.notes, "1.5.1 is of the folder's line");
    }

    /** Forty void methods of a supported release that {@code without} does not have. */
    private static List<String[]> supportedReferences(String release, String without) throws IOException {
        List<String[]> out = new ArrayList<>();
        for (String[] p : rows("legacyconnector/legacy/" + release + "/notch.txt", " ")) {
            if (out.size() == 40) break;
            if (!p[0].equals("M") || p[1].indexOf('/') >= 0 || p[2].length() > 3 || !p[3].endsWith(")V") || NotchNames.get(without).method(p[1], p[2], p[3], null) != null) continue;
            out.add(p);
        }
        assertEquals(40, out.size());
        return out;
    }

    /** A module whose mod class extends the base class of its core mod, which is another jar. */
    @Test
    void aModClassOnAnotherModsBaseIsAMod(@TempDir Path dir) throws IOException {
        assumeTrue(Notch125To147.available(), "needs -PtestTables");
        Files.createDirectories(dir.resolve("1.2.5"));
        LegacyJar jar = inspect(dir.resolve("1.2.5/module.zip"), Map.of("mod_Module", extending("mod_Module", "some/core/OwnBaseMod")));
        assertEquals("mod_Module", jar.mods.get(0).mainClass.replace('.', '/'));
        var supers = Map.of("mod_A", "java/lang/Thread", "mod_B", "net/minecraft/item/Item", "some/mod_C", "some/core/OwnBaseMod", "mod_D", "Mine", "Mine", "some/core/OwnBaseMod");
        assertEquals(List.of("mod_D"), supers.keySet().stream().filter(c -> c.contains("mod_") && LegacyJarInspector.extendsAnotherModsClass(c, supers)).toList());
    }

    private static byte[] extending(String name, String base) {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, name, null, base, null);
        cw.visitEnd();
        return cw.toByteArray();
    }

    /** Forty void methods the one table has and the other has not. */
    private static List<String[]> calls(Notch125To147.Table table, Notch125To147.Table other) {
        var taken = new java.util.HashSet<>(other.memberNames());
        List<String[]> own = table.memberNames().stream().filter(m -> !taken.contains(m) && m.endsWith(")V") && m.indexOf('<') < 0 && m.indexOf('/') < 0).sorted()
                .map(m -> new String[] {"M", m.substring(0, m.indexOf('.')), m.substring(m.indexOf('.') + 1, m.indexOf(' ')), m.substring(m.indexOf(' ') + 1)})
                .filter(m -> m[2].length() <= 3).toList();
        List<String[]> spread = new ArrayList<>();
        for (int i = 0; i < 40; i++) spread.add(own.get(i * own.size() / 40));
        return spread;
    }

    @Test
    void aJarInTheWrongFolderGoesByItsLetters(@TempDir Path dir) throws IOException {
        assumeTrue(NeighbourNames.available("1.5.1") && NeighbourNames.available("1.4.2"));
        Files.createDirectories(dir.resolve("1.4.2"));
        LegacyJar jar = inspect(dir.resolve("1.4.2/mod.zip"), Map.of("mod_Plain", mod("mod_Plain", referencesOf("1.5.1", "1.5.2"))));
        assertEquals(LegacyVersion.V1_5_2, jar.version, jar.versionEvidence);
        assertEquals("1.5.1", jar.neighbour);
    }

    /** Too few references to count, but classes that implement interfaces of 1.5.2 whose letters are classes in 1.4.7. */
    @Test
    void aHierarchyThatCannotBe147RulesItOut(@TempDir Path dir) throws IOException {
        NotchNames old = NotchNames.get("1.4.7"), base = NotchNames.get("1.5.2");
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put("mod_Plain", mod("mod_Plain", List.of()));
        for (String[] p : rows("legacyconnector/legacy/1.5.2/notch.txt", " ")) {
            if (!p[0].equals("C") || p[1].indexOf('/') >= 0 || classes.size() > 20) continue;
            if (!Boolean.TRUE.equals(base.isInterface(p[1])) || !Boolean.FALSE.equals(old.isInterface(p[1]))) continue;
            ClassWriter cw = new ClassWriter(0);
            cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "Thing" + classes.size(), null, "java/lang/Object", new String[] {p[1]});
            cw.visitEnd();
            classes.put("Thing" + classes.size(), cw.toByteArray());
        }
        assertTrue(classes.size() > 10, "interfaces of 1.5.2 that are classes in 1.4.7: " + classes.size());
        LegacyJar jar = inspect(dir.resolve("mod.zip"), classes);
        assertEquals(LegacyVersion.V1_5_2, jar.version, jar.versionEvidence);
        assertEquals(LegacyVersion.V1_4_7, inspect(dir.resolve("plain.zip"), Map.of("mod_Plain", mod("mod_Plain", List.of()))).version, "nothing speaks against 1.4.7");
    }

    private static LegacyJar inspect(Path file, Map<String, byte[]> classes) throws IOException {
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(file))) {
            for (var e : classes.entrySet()) {
                out.putNextEntry(new ZipEntry(e.getKey() + ".class"));
                out.write(e.getValue());
                out.closeEntry();
            }
        }
        LegacyJar jar = LegacyJarInspector.inspect(file);
        assertNotNull(jar);
        return jar;
    }

    /** Forty calls of the release, 22 of which its supported release has under the same letters. */
    private static List<String[]> referencesOf(String release, String supported) throws IOException {
        List<String[]> same = new ArrayList<>(), own = new ArrayList<>();
        for (String[] p : rows(NeighbourMappings.resource(release), "\t")) {
            if (!p[0].equals("M") || p[1].indexOf('/') >= 0 || p[2].length() > 3 || !p[3].endsWith(")V")) continue;
            boolean there = NotchNames.get(supported).method(p[1], p[2], p[3], null) != null;
            if (there) {
                if (same.size() < 22) same.add(p);
            } else if (own.size() < 18) own.add(p);
        }
        same.addAll(own);
        assertEquals(40, same.size());
        return same;
    }

    private static List<String[]> rows(String resource, String separator) throws IOException {
        try (InputStream in = NotchNames.class.getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(in, resource);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().map(l -> l.split(separator)).toList();
        }
    }

    /** Only read, never run: the calls have no arguments on the stack. */
    private static byte[] mod(String name, List<String[]> calls) {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, name, null, "BaseMod", null);
        MethodVisitor m = cw.visitMethod(Opcodes.ACC_PUBLIC, "load", "()V", null, null);
        m.visitCode();
        for (String[] c : calls) m.visitMethodInsn(Opcodes.INVOKESTATIC, c[1], c[2], c[3], false);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 1);
        m.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }
}
