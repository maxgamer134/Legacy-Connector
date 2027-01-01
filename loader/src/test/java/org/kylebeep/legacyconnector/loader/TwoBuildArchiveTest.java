package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.loader.mapping.BetaMappings;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/** Archives from before Minecraft 1.3 that hold a mod's client and server build, in the two layouts IndustrialCraft 8.55 and Portal Gun 5 for Beta 1.7.3 came in. */
class TwoBuildArchiveTest {
    @TempDir
    Path temp;

    private static byte[] zip(Map<String, byte[]> files) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream out = new ZipOutputStream(bytes)) {
            for (var e : files.entrySet()) {
                out.putNextEntry(new ZipEntry(e.getKey()));
                out.write(e.getValue());
                out.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    /** A class with a field of its own name's build, to tell the copies apart. */
    private static byte[] cls(String name, String build) {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC, name, null, "BaseMod", null);
        cw.visitField(Opcodes.ACC_PUBLIC, build, "I", null, null).visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    private Path archive(String file, Map<String, byte[]> entries) throws IOException {
        Path p = temp.resolve(file);
        Files.write(p, zip(entries));
        return p;
    }

    private static Set<String> names(Path jar) throws IOException {
        try (ZipFile z = new ZipFile(jar.toFile())) {
            Set<String> out = new TreeSet<>();
            z.stream().forEach(e -> out.add(e.getName()));
            return out;
        }
    }

    private static byte[] entry(Path jar, String name) throws IOException {
        try (ZipFile z = new ZipFile(jar.toFile()); var in = z.getInputStream(z.getEntry(name))) {
            return in.readAllBytes();
        }
    }

    private static final byte[] TEXT = "x".getBytes(StandardCharsets.UTF_8);

    private Path folders() throws IOException {
        Map<String, byte[]> f = new LinkedHashMap<>();
        f.put("settings.txt", TEXT);
        f.put("Better Pickaxe/au.class", cls("au", "optional"));
        f.put("minecraft/mod_X.class", cls("mod_X", "client"));
        f.put("minecraft/Machine.class", cls("Machine", "client"));
        f.put("minecraft/sprites/a.png", TEXT);
        f.put("resources/mod/sound/a.ogg", TEXT);
        f.put("server/mod_X.class", cls("mod_X", "server"));
        f.put("server/Machine.class", cls("Machine", "server"));
        return archive("X_v8.55_02.zip", f);
    }

    @Test
    void twoFoldersAreTwoBuilds() throws IOException {
        List<Path> builds = TwoBuildArchive.split(folders(), temp.resolve("nested"));
        assertEquals(List.of("X_v8.55_02-build1.jar", "X_v8.55_02-build2.jar"), builds.stream().map(p -> p.getFileName().toString()).toList());
        assertEquals(Set.of("mod_X.class", "Machine.class", "sprites/a.png", "settings.txt", "resources/mod/sound/a.ogg"), names(builds.get(0)), "the optional edit is in no build");
        assertArrayEquals(cls("Machine", "client"), entry(builds.get(0), "Machine.class"));
        assertEquals(Set.of("mod_X.class", "Machine.class", "settings.txt", "resources/mod/sound/a.ogg"), names(builds.get(1)));
        assertArrayEquals(cls("Machine", "server"), entry(builds.get(1), "Machine.class"));
    }

    @Test
    void aFolderThatGoesIntoNoBuildIsNamed() {
        assertEquals(List.of("Better Pickaxe/"), TwoBuildArchive.leftOut(Map.of("Better Pickaxe/", Set.of(), "minecraft/", Set.of("mod_X"), "server/", Set.of("mod_X"))));
    }

    @Test
    void theSameBytesEachStart() throws IOException {
        Path archive = folders();
        byte[] first = Files.readAllBytes(TwoBuildArchive.split(archive, temp.resolve("nested")).get(0));
        assertArrayEquals(first, Files.readAllBytes(TwoBuildArchive.split(archive, temp.resolve("again")).get(0)));
    }

    @Test
    void aBuildInAnArchiveInsideCountsAndAnAddOnBesideItDoesNot() throws IOException {
        Map<String, byte[]> f = new LinkedHashMap<>();
        byte[] client = zip(Map.of("mod_X.class", cls("mod_X", "client")));
        f.put("Client/extra/addon.zip", zip(Map.of("mod_Extra.class", cls("mod_Extra", "client"))));
        f.put("Client/place in mods/x.zip", client);
        f.put("Server/Bukkit/net/minecraft/server/mod_X.class", cls("net/minecraft/server/mod_X", "bukkit"));
        f.put("Server/Vanilla/mod_X.class", cls("mod_X", "server"));
        List<Path> builds = TwoBuildArchive.split(archive("x.zip", f), temp.resolve("nested"));
        assertEquals(2, builds.size());
        assertEquals(Set.of("mod_X.class"), names(builds.get(0)));
        assertArrayEquals(cls("mod_X", "server"), entry(builds.get(0), "mod_X.class"));
        assertArrayEquals(client, Files.readAllBytes(builds.get(1)));
    }

    @Test
    void otherArchivesAreLeftToTheOldRules() throws IOException {
        Path nested = temp.resolve("nested");
        assertEquals(List.of(), TwoBuildArchive.split(archive("normal.jar", Map.of("mod_X.class", cls("mod_X", "a"), "b/mod_X.class", cls("b/mod_X", "a"))), nested));
        assertEquals(List.of(), TwoBuildArchive.split(archive("one.zip", Map.of("minecraft/mod_X.class", cls("mod_X", "a"), "readme.txt", TEXT)), nested), "one folder is unwrapped");
        assertEquals(List.of(), TwoBuildArchive.split(archive("tools.zip", Map.of("a/One.class", cls("One", "a"), "b/Two.class", cls("Two", "a"))), nested), "no mod in it");
    }

    @Test
    @SuppressWarnings("unchecked")
    void eachSideLoadsItsOwnBuild() throws Exception {
        List<Path> builds = TwoBuildArchive.split(folders(), temp.resolve("nested"));
        var field = BetaJars.class.getDeclaredField("SIDES");
        field.setAccessible(true);
        var sides = (Map<Path, BetaMappings.Side>) field.get(null);
        List<LegacyJar> jars = builds.stream().map(p -> {
            LegacyJar j = new LegacyJar(p);
            j.version = LegacyVersion.VB1_7_3;
            LegacyModDecl d = new LegacyModDecl();
            d.legacyId = "X";
            d.mainClass = "mod_X";
            d.version = "0.0.0-legacy";
            j.mods.add(d);
            return j;
        }).toList();
        sides.put(builds.get(1), BetaMappings.Side.SERVER);
        try {
            for (String side : new String[] {"CLIENT", "SERVER"}) {
                LegacyModLocator.dropDuplicateMods(jars, true, side);
                var other = LegacyModLocator.otherSideBuilds(jars, side);
                List<Path> loaded = jars.stream().filter(j -> !LegacyModLocator.isDuplicate(j) && !other.containsKey(j)).map(j -> j.path).toList();
                assertEquals(List.of(builds.get(side.equals("CLIENT") ? 0 : 1)), loaded, side);
            }
        } finally {
            sides.remove(builds.get(1));
        }
    }

    @Test
    void theShownNameGoesWithoutTheSuffix() {
        assertEquals("IndustrialCraft", BetaJars.displayName(Path.of("IndustrialCraft_v8.55_02-build1.jar"), "IndustrialCraft").split(" ")[0]);
        assertFalse(BetaJars.displayName(Path.of("IndustrialCraft_v8.55_02-build1.jar"), "IndustrialCraft").contains("build"));
        assertFalse(BetaJars.displayName(Path.of("PlasticCraft _v2.1.3_-unwrapped.jar"), "PlasticCraft").contains("unwrapped"));
    }
}
