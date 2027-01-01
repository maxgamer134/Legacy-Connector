package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.loader.mapping.BetaMappings;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/** Up to Minecraft 1.5.2 the JSON library argo was part of the game's jar under obfuscated names: a mod that calls it so needs the library as one that names it does. */
class GameArgoTest {
    @TempDir
    Path temp;

    private static byte[] cls(String name, String calls) {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        var mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "run", "()V", null, null);
        mv.visitCode();
        mv.visitLdcInsn("x");
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, calls, "a", "(Ljava/lang/String;)Ljava/lang/Object;", false);
        mv.visitInsn(Opcodes.POP);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(1, 1);
        mv.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    private Path jar(Map<String, byte[]> files) throws IOException {
        Path p = Files.createTempFile(temp, "mod", ".zip");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(p))) {
            for (var e : files.entrySet()) {
                out.putNextEntry(new ZipEntry(e.getKey()));
                out.write(e.getValue());
                out.closeEntry();
            }
        }
        return p;
    }

    private static String lettersOf(LegacyVersion version, String readable) {
        UnaryOperator<String> names = names(version);
        for (char a = 'a'; a <= 'z'; a++) {
            for (String s : new String[] {"", "a", "b", "c", "d", "e", "f", "g", "h", "i", "j", "k", "l", "m", "n", "o", "p", "q", "r", "s", "t", "u", "v", "w", "x", "y", "z"}) {
                if (readable.equals(names.apply(a + s))) return a + s;
                for (char c = 'a'; c <= 'z'; c++) if (readable.equals(names.apply(a + s + c))) return a + s + c;
            }
        }
        return null;
    }

    private static UnaryOperator<String> names(LegacyVersion version) {
        LegacyJar jar = new LegacyJar(Path.of("x.zip"));
        jar.version = version;
        return BundledLibraries.gameClassNames(jar);
    }

    @Test
    void aCallByTheGamesLettersIsSeen() throws IOException {
        for (LegacyVersion version : new LegacyVersion[] {LegacyVersion.VB1_7_3, LegacyVersion.V1_4_7, LegacyVersion.V1_5_2}) {
            if (version == LegacyVersion.VB1_7_3) org.junit.jupiter.api.Assumptions.assumeFalse(BetaMappings.get().isEmpty(), "built without the Beta table");
            String factories = lettersOf(version, "argo/jdom/JsonNodeFactories");
            assertNotNull(factories, version.id());
            assertTrue(BundledLibraries.callsGameArgo(jar(Map.of("Mod.class", cls("Mod", factories))), names(version)), version.id());
            assertFalse(BundledLibraries.callsGameArgo(jar(Map.of("Mod.class", cls("Mod", "other/Thing"))), names(version)), version.id());
            assertFalse(BundledLibraries.callsGameArgo(jar(Map.of("Mod.class", cls("Mod", factories), factories + ".class", cls(factories, "other/Thing"))), names(version)),
                    version.id() + ": the mod's own class of that name");
        }
    }

    @Test
    void laterVersionsNameTheLibraryItself() {
        assertNull(names(LegacyVersion.V1_6_4));
        assertNull(names(LegacyVersion.V1_7_10));
        assertNull(names(LegacyVersion.V1_12_2));
    }
}
