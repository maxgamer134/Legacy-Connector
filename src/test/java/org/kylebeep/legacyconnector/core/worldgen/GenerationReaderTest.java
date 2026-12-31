package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;

/** What was read of a jar counts until the jar, or an answer about another one, is a different one. */
class GenerationReaderTest {
    interface IWorldGenerator {}

    /** Another mod's code a generator calls. */
    static class Helper {
        static int kept;

        int help(int x) {
            return x + 1;
        }
    }

    /** The same class in another build of that mod. */
    static class HelperCounts {
        static int kept;

        int help(int x) {
            return kept += x;
        }
    }

    /** A third mod's. */
    static class Below extends Helper {
        @Override
        int help(int x) {
            return kept += x;
        }
    }

    static class Asks implements IWorldGenerator {
        void generate(java.util.Random random, int x, int z, Helper helper) {
            helper.help(x);
        }
    }

    @TempDir
    Path dir;

    private static String name(Class<?> c) {
        return c.getName().replace('.', '/');
    }

    private GenerationReader.Jar jar(String file, Map<String, String> renamed, Class<?>... classes) throws IOException {
        Path path = dir.resolve(file);
        Map<String, String> parents = new LinkedHashMap<>();
        Map<String, List<String>> interfaces = new HashMap<>();
        Map<String, String> names = new HashMap<>(Map.of(name(Helper.class), "called/Helper", name(Below.class), "third/Below", name(Asks.class), "asks/Asks"));
        names.putAll(renamed);
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(path))) {
            for (Class<?> c : classes) {
                ClassWriter w = new ClassWriter(0);
                try (var in = c.getClassLoader().getResourceAsStream(name(c) + ".class")) {
                    new ClassReader(in).accept(new ClassRemapper(w, new SimpleRemapper(names)), 0);
                }
                ClassReader made = new ClassReader(w.toByteArray());
                parents.put(made.getClassName(), made.getSuperName());
                interfaces.put(made.getClassName(), List.of(made.getInterfaces()));
                out.putNextEntry(new ZipEntry(made.getClassName() + ".class"));
                out.write(w.toByteArray());
            }
        }
        return new GenerationReader.Jar(file, path, parents, interfaces);
    }

    private static GenerationReader.Set set(GenerationReader.Jar... jars) {
        return new GenerationReader.Set(List.of(jars), GenerationReaderTest.class.getClassLoader(), "test");
    }

    private static String line(Path folder) throws IOException {
        try (var files = Files.list(folder)) {
            return Files.readAllLines(files.toList().get(0)).stream().filter(l -> l.startsWith("g\t")).findFirst().orElseThrow();
        }
    }

    /** Under other rules nothing that was kept counts. */
    @Test
    void theRulesArePartOfWhatIsKept() throws IOException {
        assertTrue(GenerationReader.rules().matches("[0-9a-f]{16}"));
        assertEquals(GenerationReader.rules(), GenerationReader.rules());
        Path kept = dir.resolve("kept");
        var asks = jar("asks.jar", Map.of(name(IWorldGenerator.class), "legacyconnector/v1_7_10/cpw/mods/fml/common/IWorldGenerator"), Asks.class);
        var helper = jar("helper.jar", Map.of(), Helper.class);
        GenerationReader.read(set(asks, helper), asks, kept);
        assertTrue(GenerationReader.known(set(asks, helper), asks, kept));
        assertFalse(GenerationReader.known(new GenerationReader.Set(List.of(asks, helper), GenerationReaderTest.class.getClassLoader(), "other rules"), asks, kept));
    }

    @Test
    void theFileCountsWhileEveryAnswerIsTheSame() throws IOException {
        Path kept = dir.resolve("kept");
        String api = "legacyconnector/v1_7_10/cpw/mods/fml/common/IWorldGenerator";
        var asks = jar("asks.jar", Map.of(name(IWorldGenerator.class), api), Asks.class);
        var helper = jar("helper.jar", Map.of(), Helper.class);
        var alone = set(asks, helper);
        assertFalse(GenerationReader.known(alone, asks, kept));
        GenerationReader.read(alone, asks, kept);
        assertTrue(line(kept).contains("\tfree\t"), line(kept));
        assertTrue(GenerationReader.known(set(asks, helper), asks, kept));
        // a mod nobody asked about
        assertTrue(GenerationReader.known(set(asks, helper, jar("else.jar", Map.of(), IWorldGenerator.class)), asks, kept));
        // the jar under another name
        assertTrue(GenerationReader.known(set(jar("renamed.jar", Map.of(name(IWorldGenerator.class), api), Asks.class), helper),
                jar("renamed.jar", Map.of(name(IWorldGenerator.class), api), Asks.class), kept));
        // a third mod that overrides what is called
        var third = set(asks, helper, jar("third.jar", Map.of(), Below.class));
        assertFalse(GenerationReader.known(third, asks, kept));
        Path again = dir.resolve("again");
        GenerationReader.read(third, asks, again);
        assertTrue(line(again).contains("\tturn\t"), line(again));
        // another build of the mod that is called, and none
        var other = set(asks, jar("helper2.jar", Map.of(name(HelperCounts.class), "called/Helper"), HelperCounts.class));
        assertFalse(GenerationReader.known(other, asks, kept));
        Path newer = dir.resolve("newer");
        GenerationReader.read(other, asks, newer);
        assertTrue(line(newer).contains("\tturn\t"), line(newer));
        assertFalse(GenerationReader.known(set(asks), asks, kept));
        assertEquals(1, Files.list(kept).count());
    }
}
