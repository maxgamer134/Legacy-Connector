package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.loader.transform.NativeClasses1201;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/** A native jar that only wraps its mod (a locator of its own, the real jar in a folder of its own): a translated mod links against the mod's classes. */
class CarriedModsTest {
    private static final String LOCATOR = "META-INF/services/net.neoforged.neoforgespi.locating.IModFileCandidateLocator";
    private static final String TOML = "META-INF/neoforge.mods.toml";

    @TempDir Path game;

    @AfterEach
    void forget() {
        NativeClasses1201.setJars(List.of());
    }

    @Test
    void theClassesAndAssetsOfAWrappedModAreKnown() throws IOException {
        byte[] library = jar(Map.of(TOML, toml("innerlib")));
        byte[] real = jar(Map.of(TOML, toml("wrapped"), "author/wrapped/Registers.class", cls("author/wrapped/Registers"),
                "assets/wrapped/models/a.json", new byte[] {1}, "META-INF/jarjar/lib.jar", library));
        Path mods = mods("wrapped.jar", jar(Map.of(TOML, toml("wrapped"), LOCATOR, bytes("author.shell.Locator"), "author/shell/Locator.class", cls("author/shell/Locator"),
                "META-INF/shell/mod/wrapped.jar", real, "META-INF/shell/engine.jar", jar(Map.of("author/engine/E.class", cls("author/engine/E"))))));

        assertEquals(Set.of("wrapped", "innerlib"), new TreeSet<>(LibraryBridges.modernModIds(mods)));
        assertEquals(Boolean.TRUE, NativeClasses1201.presence("author/wrapped/Registers"), "the mod's class is in this game");
        assertEquals(Set.of("assets/wrapped/models/a.json"), LibraryBridges.nativeAssetPaths("wrapped"));
    }

    @Test
    void theUnpackedJarFollowsTheInstalledOne() throws IOException {
        Path mods = mods("wrapped.jar", wrapping("a"));
        LibraryBridges.modernModIds(mods);
        List<Path> first = stored(mods);
        LibraryBridges.modernModIds(mods);
        assertEquals(first, stored(mods), "an unchanged mod keeps its jar: its name is part of the key of the translations made against it");
        mods("wrapped.jar", wrapping("another content"));
        LibraryBridges.modernModIds(mods);
        List<Path> second = stored(mods);
        assertEquals(1, second.size());
        assertTrue(!second.equals(first), "an updated mod is another jar");
        Files.delete(mods.resolve("wrapped.jar"));
        LibraryBridges.modernModIds(mods);
        assertEquals(List.of(), stored(mods), "a removed mod leaves nothing behind");
    }

    @Test
    void onlyTheOneJarOfTheDeclaredModIsTaken() throws IOException {
        byte[] real = jar(Map.of(TOML, toml("wrapped")));
        byte[] other = jar(Map.of(TOML, toml("another")));
        assertOwn(jar(Map.of(TOML, toml("wrapped"), "META-INF/shell/wrapped.jar", real)), "no locator of its own: nothing loads that jar");
        assertOwn(jar(Map.of(TOML, toml("wrapped"), LOCATOR, bytes("x"), "META-INF/shell/other.jar", other)), "the jar of another mod");
        assertOwn(jar(Map.of(TOML, toml("wrapped"), LOCATOR, bytes("x"), "META-INF/a/wrapped.jar", real, "META-INF/b/wrapped.jar", real)), "two builds: the locator chooses");
        assertOwn(jar(Map.of(TOML, toml("wrapped"), LOCATOR, bytes("x"), "META-INF/jarjar/wrapped.jar", real)), "NeoForge itself reads jarjar");
    }

    @Test
    void aJarCutOffBeforeItsMetadataLeavesTheModAsDeclared() throws IOException {
        byte[] real = jar(Map.of("A.class", noise(), TOML, toml("cutearly")));
        assertDamaged("cutearly", Arrays.copyOf(real, 2000));
    }

    @Test
    void aJarCutOffAfterItsMetadataIsNamedInTheReportAndItsModIsStillKnown() throws IOException {
        byte[] real = jar(Map.of(TOML, toml("cutlate"), "author/wrapped/Registers.class", noise()));
        assertDamaged("cutlate", Arrays.copyOf(real, real.length - 2000));
    }

    @Test
    void aDamagedUnpackedCopyIsUnpackedAgain() throws IOException {
        Path mods = mods("wrapped.jar", wrapping("a"));
        LibraryBridges.modernModIds(mods);
        Path copy = stored(mods).get(0);
        Files.write(copy, new byte[(int) Files.size(copy)]); // the computer went off while it was written: the right size, no content
        // another time of the same jar: asked anew, as in the next start
        Files.setLastModifiedTime(mods.resolve("wrapped.jar"), java.nio.file.attribute.FileTime.fromMillis(1_000_000_000_000L));
        assertEquals(copy, CarriedMods.real(mods.resolve("wrapped.jar"), CarriedMods.store(mods)));
        try (ZipFile zip = new ZipFile(copy.toFile())) {
            assertNotNull(zip.getEntry("data.txt"));
        }
    }

    /** The mod {@code id} stays known from the jar around the damaged one, and the report names both files, once. */
    private void assertDamaged(String id, byte[] damaged) throws IOException {
        String name = id + "-1.0.jar", inner = "META-INF/shell/mod/" + id + ".jar";
        Path mods = mods(name, jar(Map.of(TOML, toml(id), LOCATOR, bytes("x"), "assets/" + id + "/a.json", new byte[] {1}, inner, damaged)));
        ByteArrayOutputStream console = new ByteArrayOutputStream(); // the unit tests' logger writes there
        PrintStream err = System.err;
        System.setErr(new PrintStream(console, true, StandardCharsets.UTF_8));
        try {
            assertEquals(Set.of(id), LibraryBridges.modernModIds(mods), "the jar around it declares the mod");
            LibraryBridges.modernModIds(mods);
        } finally {
            System.setErr(err);
        }
        List<String> log = console.toString(StandardCharsets.UTF_8).lines().filter(l -> l.contains(name)).toList();
        assertEquals(1, log.size(), "said once: " + log);
        assertTrue(log.get(0).contains(inner), log.get(0));
        assertEquals(Set.of("assets/" + id + "/a.json"), LibraryBridges.nativeAssetPaths(id), "read as the jar it is");
        assertEquals(List.of(), Files.isDirectory(CarriedMods.store(mods)) ? stored(mods) : List.of(), "no damaged copy is kept");

        LegacyModLocator.writeReport(game, Map.of(), null);
        List<String> said = Files.readAllLines(game.resolve("logs/legacyconnector-report.txt")).stream().filter(l -> l.contains(name)).toList();
        assertEquals(1, said.size(), said.toString());
        assertTrue(said.get(0).contains(inner), said.get(0));

        mods(name, jar(Map.of(TOML, toml(id), LOCATOR, bytes("x"), inner, jar(Map.of(TOML, toml(id))))));
        LibraryBridges.modernModIds(mods);
        assertTrue(CarriedMods.damaged().stream().noneMatch(l -> l.contains(name)), "a good download is not reported");
    }

    /** Bytes that do not compress: the jar is cut inside them. */
    private static byte[] noise() {
        byte[] b = new byte[10_000];
        new java.util.Random(1).nextBytes(b);
        return b;
    }

    private void assertOwn(byte[] jar, String why) throws IOException {
        Path p = Files.write(game.resolve("own" + System.identityHashCode(jar) + ".jar"), jar);
        assertEquals(p, CarriedMods.real(p, game.resolve("store")), why);
    }

    private static byte[] wrapping(String content) throws IOException {
        return jar(Map.of(TOML, toml("wrapped"), LOCATOR, bytes("x"), "META-INF/shell/mod/wrapped.jar", jar(Map.of(TOML, toml("wrapped"), "data.txt", bytes(content)))));
    }

    private Path mods(String name, byte[] jar) throws IOException {
        Path mods = Files.createDirectories(game.resolve("mods"));
        Files.write(mods.resolve(name), jar);
        return mods;
    }

    private static List<Path> stored(Path mods) throws IOException {
        try (Stream<Path> files = Files.list(CarriedMods.store(mods))) {
            return files.sorted().toList();
        }
    }

    private static byte[] toml(String id) {
        return bytes("modLoader=\"javafml\"\n[[mods]]\nmodId = \"" + id + "\"\n");
    }

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] cls(String name) {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        cw.visitEnd();
        return cw.toByteArray();
    }

    private static byte[] jar(Map<String, byte[]> files) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (var e : new TreeMap<>(files).entrySet()) {
                zip.putNextEntry(new ZipEntry(e.getKey()));
                zip.write(e.getValue());
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }
}
