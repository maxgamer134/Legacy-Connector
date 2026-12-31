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
            return Files.readAllLines(files.filter(f -> f.toString().endsWith(".tsv")).findFirst().orElseThrow()).stream().filter(l -> l.startsWith("g\t")).findFirst().orElseThrow();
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

    /** Sets up its table once; other mods can reach both fields. */
    static class SetsUp implements IWorldGenerator {
        public static boolean ready;
        public static int[] table;
        public int left;

        void generate(java.util.Random random, int x, int z) {
            if (!ready) {
                table = new int[] {1, 2, 3};
                ready = true;
            }
            left = x;
            left += table[0];
        }
    }

    /** An add-on's handlers. */
    static class Empties {
        void onWorldLoad() {
            SetsUp.ready = false;
        }
    }

    static class LooksAtIt extends SetsUp {
        int command() {
            return left;
        }
    }

    static class LooksAtNothing {
        boolean command() {
            return SetsUp.ready;
        }
    }

    @Test
    void whatAnotherModDoesWithTheFieldsCounts() throws IOException {
        Map<String, String> names = Map.of(name(IWorldGenerator.class), "legacyconnector/v1_7_10/cpw/mods/fml/common/IWorldGenerator", name(SetsUp.class), "main/SetsUp", name(Empties.class), "addon/Empties",
                name(LooksAtIt.class), "addon/LooksAtIt", name(LooksAtNothing.class), "addon/LooksAtNothing");
        var main = jar("main.jar", names, SetsUp.class);
        Path alone = dir.resolve("alone");
        GenerationReader.read(set(main), main, alone);
        assertTrue(line(alone).contains("\tfree\t"), line(alone));
        assertTrue(GenerationReader.known(set(main), main, alone));
        var harmless = set(main, jar("harmless.jar", names, LooksAtNothing.class));
        Path more = dir.resolve("more");
        GenerationReader.read(harmless, main, more);
        assertTrue(line(more).contains("\tfree\t"), "reads what is set up, empties nothing: " + line(more));
        for (Class<?> other : List.of(Empties.class, LooksAtIt.class)) {
            var set = set(main, jar(other.getSimpleName() + ".jar", names, other));
            assertFalse(GenerationReader.known(set, main, alone), "an add-on came: " + other);
            Path both = dir.resolve(other.getSimpleName());
            GenerationReader.read(set, main, both);
            assertTrue(line(both).contains("\tturn\t") && line(both).contains("of another mod"), line(both));
            assertTrue(line(both).endsWith("\t" + set.jars.get(1).parents().keySet().iterator().next()), "and whose: " + line(both));
            assertTrue(GenerationReader.known(set(set.jars.toArray(new GenerationReader.Jar[0])), main, both), "from the kept uses");
            assertFalse(GenerationReader.known(set(main), main, both));
        }
    }

    /** A mod's table, which its own code may forget again. */
    static class Tables {
        public static boolean ready;
        public static int[] table;
        public int left;

        void setUp() {
            if (!ready) {
                table = new int[] {1, 2, 3};
                ready = true;
            }
        }
    }

    static class Forgets {
        void onWorldLoad() {
            Tables.ready = false;
        }
    }

    static class CallsTables implements IWorldGenerator {
        void generate(java.util.Random random, int x, int z) {
            new Tables().setUp();
        }
    }

    static class ExtendsTables extends Tables implements IWorldGenerator {
        void generate(java.util.Random random, int x, int z) {
            left = x;
            left += z;
        }
    }

    @Test
    void aFieldOfAnotherModIsNotTheGeneratorsOwn() throws IOException {
        for (Class<?> generator : List.of(CallsTables.class, ExtendsTables.class)) {
            Map<String, String> names = Map.of(name(IWorldGenerator.class), "legacyconnector/v1_7_10/cpw/mods/fml/common/IWorldGenerator", name(Tables.class), "main/Tables", name(Forgets.class), "main/Forgets",
                    name(generator), "addon/Generator");
            String of = generator.getSimpleName();
            var one = jar(of + "-one.jar", names, generator, Tables.class);
            GenerationReader.read(set(one), one, dir.resolve(of + "-one"));
            assertTrue(line(dir.resolve(of + "-one")).contains("\tfree\t"), "all in one mod: " + line(dir.resolve(of + "-one")));
            var addon = jar(of + "-addon.jar", names, generator);
            for (var main : List.of(jar(of + "-main.jar", names, Tables.class, Forgets.class), jar(of + "-quiet.jar", names, Tables.class))) {
                Path kept = dir.resolve(main.name() + "-kept");
                GenerationReader.read(set(addon, main), addon, kept);
                assertTrue(line(kept).contains("\tturn\t") && line(kept).contains("in a field of another mod"), line(kept));
                assertTrue(line(kept).endsWith("\tmain/Tables"), "and whose: " + line(kept));
            }
        }
    }

    /** A coremod's or a library's code counts like a mod's: as the one that empties a mod's table, and as the one whose table a generator sets up. */
    @Test
    void aLibraryTakesPartWithoutAModOfItsOwn() throws IOException {
        Map<String, String> names = Map.of(name(IWorldGenerator.class), "legacyconnector/v1_7_10/cpw/mods/fml/common/IWorldGenerator", name(SetsUp.class), "main/SetsUp", name(Empties.class), "library/Empties",
                name(Tables.class), "library/Tables", name(CallsTables.class), "main/CallsTables");
        var sets = jar("sets.jar", names, SetsUp.class);
        GenerationReader.read(set(sets, GenerationReader.plain(jar("empties.jar", names, Empties.class).path())), sets, dir.resolve("emptied"));
        assertTrue(line(dir.resolve("emptied")).contains("\tturn\t") && line(dir.resolve("emptied")).contains("written by the code of another mod"), line(dir.resolve("emptied")));
        var calls = jar("calls.jar", names, CallsTables.class);
        GenerationReader.read(set(calls, GenerationReader.plain(jar("tables.jar", names, Tables.class).path())), calls, dir.resolve("called"));
        assertTrue(line(dir.resolve("called")).contains("\tturn\t") && line(dir.resolve("called")).contains("in a field of another mod"), line(dir.resolve("called")));
    }

    /** Sets a value for the chunk it is called for, in a static field and in itself. */
    static class SetsForTheChunk implements IWorldGenerator {
        public static final SetsForTheChunk ONE = new SetsForTheChunk();
        public static int current;
        public int mine;
        public static int setting = 3;

        void generate(java.util.Random random, int x, int z) {
            current = x;
            mine = z;
        }

        void onConfig(int x) {
            setting = x;
        }
    }

    static class ReadsStatic implements IWorldGenerator {
        int generate(java.util.Random random, int x, int z) {
            return SetsForTheChunk.current + x;
        }
    }

    static class ReadsItsOwn implements IWorldGenerator {
        int generate(java.util.Random random, int x, int z) {
            return SetsForTheChunk.ONE.mine + x;
        }
    }

    /** What is written, but by no generator: the file of settings is read. */
    static class ReadsASetting implements IWorldGenerator {
        int generate(java.util.Random random, int x, int z) {
            return SetsForTheChunk.setting + x;
        }
    }

    /** An add-on's generator reads what another mod's generator sets anew for each chunk. */
    @Test
    void whatAnotherModsGeneratorSetsIsNotOnlyRead() throws IOException {
        for (Class<?> reads : List.of(ReadsStatic.class, ReadsItsOwn.class, ReadsASetting.class)) {
            Map<String, String> names = Map.of(name(IWorldGenerator.class), "legacyconnector/v1_7_10/cpw/mods/fml/common/IWorldGenerator", name(SetsForTheChunk.class), "main/SetsForTheChunk", name(reads), "addon/Reads");
            var addon = jar(reads.getSimpleName() + ".jar", names, reads);
            var main = jar("main.jar", names, SetsForTheChunk.class);
            Path kept = dir.resolve(reads.getSimpleName());
            GenerationReader.read(set(addon, main), addon, kept);
            boolean setting = reads == ReadsASetting.class;
            assertEquals(setting, line(kept).contains("\tfree\t"), line(kept));
            if (!setting) assertTrue(line(kept).contains("written by another mod's main/SetsForTheChunk.generate"), line(kept));
            assertTrue(line(kept).endsWith(setting ? "\t" : "\tmain/SetsForTheChunk"), "and whose: " + line(kept));
            // kept with the other mod's writes: until those are kept too the answer is not known, and after that nothing has to be read
            assertEquals(false, GenerationReader.known(set(addon, main), addon, kept));
            GenerationReader.read(set(addon, main), main, kept);
            assertTrue(GenerationReader.known(set(addon, main), addon, kept));
            assertTrue(GenerationReader.known(set(addon, main), main, kept));
            // the other mod is gone or another build
            assertFalse(GenerationReader.known(set(addon), addon, kept));
        }
    }

    /** What is in an argument has no field's name; the question must not end the reading of the jar. */
    @Test
    void whatIsNoFieldNobodyElseTouches() throws IOException {
        var one = set(jar("one.jar", Map.of(), Asks.class), jar("two.jar", Map.of(), Helper.class));
        for (String field : List.of("[]", "[]{}", "{}")) {
            assertEquals("", one.touched(field));
            assertEquals("", one.writtenBy(one.jars.get(0), field, false));
            assertEquals("", new FieldUse.Index().of(field, n -> null));
        }
    }

    /** The same with both generators in one jar: the one that sets it takes turns as well, a copy of its own would keep the value from the reader. */
    @Test
    void aGeneratorsOwnFieldThatAnotherReadsIsShared() throws IOException {
        Map<String, String> names = Map.of(name(IWorldGenerator.class), "legacyconnector/v1_7_10/cpw/mods/fml/common/IWorldGenerator");
        var one = jar("both.jar", names, SetsForTheChunk.class, ReadsItsOwn.class);
        GenerationReader.read(set(one), one, dir.resolve("both"));
        try (var files = Files.list(dir.resolve("both"))) {
            List<String> rows = Files.readAllLines(files.filter(f -> f.toString().endsWith(".tsv")).findFirst().orElseThrow()).stream().filter(l -> l.startsWith("g\t")).toList();
            assertEquals(2, rows.size());
            for (String row : rows) assertTrue(row.contains("\tturn\t") && row.contains("SetsForTheChunk.mine ("), row);
        }
    }

    static class BiomeGenBase {
        public int topBlock;
    }

    static class Swamp extends BiomeGenBase {
        private int mine;

        void genTerrainBlocks(java.util.Random random, int x) {
            topBlock = random.nextInt(2);
            mine = topBlock + x;
            mine++;
        }
    }

    static class Meadow extends BiomeGenBase {
        private int mine;

        void genTerrainBlocks(java.util.Random random, int x) {
            mine = topBlock + x;
            mine++;
        }
    }

    /** A biome's top block is read by everybody who asks the world for the biome: a call with a copy of the biome would leave another value there. */
    @Test
    void whatABiomeShowsTheWorldIsNoScratch() throws IOException {
        Map<String, String> names = Map.of(name(BiomeGenBase.class), "legacyconnector/v1_7_10/net/minecraft/world/biome/BiomeGenBase", name(Swamp.class), "main/Swamp", name(Meadow.class), "main/Meadow");
        var swamp = jar("swamp.jar", names, Swamp.class);
        GenerationReader.read(set(swamp), swamp, dir.resolve("swamp"));
        assertTrue(line(dir.resolve("swamp")).contains("\tturn\t") && line(dir.resolve("swamp")).contains("BiomeGenBase.topBlock (a biome's"), line(dir.resolve("swamp")));
        var meadow = jar("meadow.jar", names, Meadow.class);
        GenerationReader.read(set(meadow), meadow, dir.resolve("meadow"));
        assertTrue(line(dir.resolve("meadow")).contains("\tfree\t"), line(dir.resolve("meadow")));
    }

    /** A library or a coremod: no mod of the game's list, found by the loader's own. */
    @Test
    void aJarWithoutAModIsReadToo() throws IOException {
        Map<String, String> names = Map.of(name(SetsUp.class), "main/SetsUp", name(Empties.class), "library/Empties");
        var library = jar("library.jar", names, Empties.class);
        assertEquals(library.parents(), GenerationReader.plain(library.path()).parents());
        assertEquals(library.interfaces(), GenerationReader.plain(library.path()).interfaces());
        assertEquals(null, set(library).unreadable());
        // a file that is no class is no code; the rest of its jar counts
        Path odd = dir.resolve("odd.jar");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(odd))) {
            out.putNextEntry(new ZipEntry("a/Odd.class"));
            out.write(new byte[] {1, 2, 3});
            out.putNextEntry(new ZipEntry("library/Empties.class"));
            try (var zip = new java.util.zip.ZipFile(library.path().toFile()); var in = zip.getInputStream(zip.getEntry("library/Empties.class"))) {
                in.transferTo(out);
            }
        }
        assertEquals(library.parents(), GenerationReader.plain(odd).parents());
        Path broken = Files.writeString(dir.resolve("broken.jar"), "no zip");
        assertEquals("broken.jar", set(library, GenerationReader.plain(broken)).unreadable());
    }

    /** A jar of the set that cannot be read: nobody knows what it does with the fields. */
    @Test
    void whileOneJarCannotBeAskedNothingIsFree() throws IOException {
        Map<String, String> names = Map.of(name(IWorldGenerator.class), "legacyconnector/v1_7_10/cpw/mods/fml/common/IWorldGenerator", name(SetsUp.class), "main/SetsUp");
        var main = jar("main.jar", names, SetsUp.class);
        var gone = new GenerationReader.Jar("gone.jar", dir.resolve("gone.jar"), Map.of(), Map.of());
        Path kept = dir.resolve("kept");
        GenerationReader.read(set(main, gone), main, kept);
        assertFalse(GenerationReader.known(set(main, gone), main, kept));
        GenerationReader.read(set(main), main, kept);
        assertTrue(GenerationReader.known(set(main), main, kept));
        assertFalse(GenerationReader.known(set(main, gone), main, kept));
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
        assertEquals(1, Files.list(kept).filter(f -> f.toString().endsWith(".tsv")).count());
    }
}
