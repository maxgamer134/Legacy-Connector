package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.*;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.mapping.ForwardRenames;

/** 1.8.9 as a source version: how a declared version reads, the toggle and the forward table chain. */
class Mc189JarsTest {
    @BeforeEach
    @AfterEach
    void reset() {
        System.clearProperty(Mc189Jars.PROPERTY);
        Mc189Jars.configure(new Properties());
    }

    @Test
    void declaredVersions() {
        assertEquals(Boolean.TRUE, Mc189Jars.declares18("[1.8.9]"));
        assertEquals(Boolean.TRUE, Mc189Jars.declares18("1.8.9"));
        assertEquals(Boolean.TRUE, Mc189Jars.declares18("1.8"));
        assertEquals(Boolean.TRUE, Mc189Jars.declares18("[1.8,1.9)"), "the range stops before 1.9");
        assertEquals(Boolean.TRUE, Mc189Jars.declares18("[1.8.8,1.8.9]"));
        assertEquals(Boolean.FALSE, Mc189Jars.declares18("[1.8,1.12.2]"), "a range that includes 1.9 or newer runs as the newer one");
        assertEquals(Boolean.FALSE, Mc189Jars.declares18("[1.12.2]"));
        assertEquals(Boolean.FALSE, Mc189Jars.declares18("1.9.4"));
        assertEquals(Boolean.FALSE, Mc189Jars.declares18("1.11.2"));
        assertNull(Mc189Jars.declares18(null));
        assertNull(Mc189Jars.declares18("[1.7.10]"));
    }

    @Test
    void toggle() {
        assertTrue(Mc189Jars.enabled());
        Properties p = new Properties();
        p.setProperty(Mc189Jars.CONFIG_KEY, "false");
        Mc189Jars.configure(p);
        assertFalse(Mc189Jars.enabled());
        System.setProperty(Mc189Jars.PROPERTY, "true");
        assertTrue(Mc189Jars.enabled(), "the system property wins");
    }

    @Test
    void sourceVersionIsHostedAs1122() {
        assertEquals(LegacyVersion.V1_12_2, LegacyVersion.V1_8_9.family());
        assertEquals(LegacyVersion.V1_12_2, LegacyVersion.V1_8_9.forward());
        assertEquals("legacyconnector/v1_12_2/", LegacyVersion.V1_8_9.linkPrefix());
        assertFalse(LegacyVersion.V1_8_9.numericIds());
        assertTrue(LegacyVersion.V1_8_9.isSourceOn1122());
        assertTrue(LegacyVersion.V1_11_2.isSourceOn1122());
        assertFalse(LegacyVersion.V1_12_2.isSourceOn1122());
        assertEquals("1.8.9", LegacyVersion.V1_8_9.forwardTableIds().get(LegacyVersion.V1_8_9.forwardTableIds().size() - 1));
        assertTrue(LegacyVersion.V1_8_9.forwardTableIds().contains("1.11.2"), "the 1.11.2 stage is part of the chain");
    }

    @Test
    void theBirchGeneratorHasIts1122Name() {
        // left to the synthesizer it is no WorldGenerator, and a method that keeps it in such a variable does not verify (TragicMC, #848)
        assertEquals("net/minecraft/world/gen/feature/WorldGenBirchTree",
                ForwardRenames.forVersion(LegacyVersion.V1_8_9).get("net/minecraft/world/gen/feature/WorldGenForest"));
    }

    @Test
    void classRenameTargetsExistInTheShim() throws Exception {
        Set<String> shim = new HashSet<>();
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("legacyconnector/legacy/1.12.2/hierarchy.txt")) {
            assertNotNull(in);
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line = r.readLine(); line != null; line = r.readLine()) {
                int sp = line.indexOf(' ');
                if (sp > 0) shim.add(line.substring(0, sp));
            }
        }
        for (var e : ForwardRenames.forVersion(LegacyVersion.V1_8_9).entrySet()) {
            if (!e.getValue().startsWith("mezz/jei/")) assertTrue(shim.contains(e.getValue()), e.getKey() + " -> " + e.getValue() + " is not a 1.12.2 class");
        }
    }

    /** A jar of one class: a method with this signature, and optionally a string constant and an annotation value. */
    private static java.nio.file.Path jar(java.nio.file.Path dir, String file, String descriptor, String text) throws java.io.IOException {
        var w = new org.objectweb.asm.ClassWriter(0);
        w.visit(org.objectweb.asm.Opcodes.V1_8, org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_ABSTRACT, "a/B", null, "java/lang/Object", null);
        var m = w.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_ABSTRACT, "x", descriptor, null, null);
        var a = m.visitAnnotation("La/Selector;", true);
        a.visit("target", text);
        a.visitEnd();
        m.visitEnd();
        w.visitEnd();
        java.nio.file.Path out = dir.resolve(file);
        try (var zip = new java.util.zip.ZipOutputStream(java.nio.file.Files.newOutputStream(out))) {
            zip.putNextEntry(new java.util.zip.ZipEntry("a/B.class"));
            zip.write(w.toByteArray());
        }
        return out;
    }

    private static boolean codeIs18(java.nio.file.Path jar) throws java.io.IOException {
        try (var zip = new java.util.zip.ZipFile(jar.toFile())) {
            return !Mc189Jars.only18(zip).isEmpty();
        }
    }

    /** A jar that calls itself 1.11.2 or 1.10.2 but uses what 1.9 removed is 1.8.9 code; a name in a string is no use of it. */
    @Test
    void codeThatOnly18CanRun(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws java.io.IOException {
        String chat = "(Lnet/minecraft/util/IChatComponent;)V";
        assertTrue(codeIs18(jar(dir, "old.jar", chat, "none")));
        assertTrue(codeIs18(jar(dir, "selector.jar", chat, "Lnet/minecraft/block/Block;drop(Lnet/minecraft/util/math/BlockPos;)V")),
                "a mixin's target for another version, as a string");
        assertFalse(codeIs18(jar(dir, "both.jar", "(Lnet/minecraft/util/IChatComponent;Lnet/minecraft/util/math/BlockPos;)V", "none")), "a jar for several versions");
        assertFalse(codeIs18(jar(dir, "text.jar", "()V", "net/minecraft/util/IChatComponent")));
        assertFalse(codeIs18(jar(dir, "text19.jar", "(Lnet/minecraft/util/IChatComponent;Lnet/minecraft/util/text/TextFormatting;)V", "none")), "1.9 text classes");
        for (String folder : new String[] {"1.9.4", "1.10.2", "1.11.2", "1.12.2"}) assertTrue(Mc189Jars.chosenLaterFolder(dir.resolve(folder).resolve("a.jar")), folder);
        assertFalse(Mc189Jars.chosenLaterFolder(dir.resolve("1.8.9").resolve("a.jar")));
        assertFalse(Mc189Jars.chosenLaterFolder(dir.resolve("mods").resolve("a.jar")));
        System.setProperty(Mc189Jars.PROPERTY, "false");
        assertFalse(codeIs18(jar(dir, "off.jar", chat, "none")));
    }
}
