package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** libraries.tsv columns and the dependency reading behind the "needs library X" report notes. */
class NativeLibraries1201PolicyTest {
    @Test
    void flagsAreCommaOrSpaceSeparatedAndCaseInsensitive() {
        assertEquals(Set.of("sidebyside", "nativeonly"), NativeLibraries1201.flags("sideBySide, nativeOnly"));
        assertEquals(Set.of(), NativeLibraries1201.flags(""));
    }

    @Test
    void tableCarriesTheFlags() {
        assertFalse(NativeLibraries1201.table().get("citadel").preferSideBySide(), "Citadel has mixins and entity data: a second copy would define them twice (#519)");
        NativeLibraries1201.Library pehkui = NativeLibraries1201.table().get("pehkui");
        assertNotNull(pehkui);
        assertTrue(pehkui.nativeOnly(), "the translated Pehkui cannot start (mixin plugin loads game classes early)");
        assertFalse(NativeLibraries1201.table().get("geckolib").nativeOnly());
    }

    /** AeroBlender's 1.21.1 build moved to another package: a mod of 1.20.1 finds none of its classes there, so the report must not suggest it (#768). */
    @Test
    void aBuildWithOtherClassesIsNotSuggested(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        assertTrue(NativeLibraries1201.table().get("aeroblender").otherApi());
        assertFalse(NativeLibraries1201.table().get("terrablender").otherApi());
        java.nio.file.Path mod = dir.resolve("addon.jar");
        try (var z = new java.util.zip.ZipOutputStream(java.nio.file.Files.newOutputStream(mod))) {
            entry(z, "META-INF/mods.toml", ("modLoader=\"javafml\"\n[[mods]]\nmodId=\"addon\"\n[[dependencies.addon]]\nmodId=\"aeroblender\"\nmandatory=true\n"
                    + "[[dependencies.addon]]\nmodId=\"terrablender\"\nmandatory=true\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        LegacyJar jar = new LegacyJar(mod);
        jar.version = LegacyVersion.V1_20_1;
        LegacyModDecl decl = new LegacyModDecl();
        decl.legacyId = "addon";
        jar.mods.add(decl);
        String note = NativeLibraries1201.dependencyNotes(java.util.List.of(jar), Set.of()).get(jar);
        assertTrue(note.contains("MISSING dependency AeroBlender: install its 1.20.1 jar"), note);
        assertTrue(note.contains("MISSING dependency TerraBlender: install the NeoForge 1.21.1 build"), note);
        assertFalse(NativeLibraries1201.dependencyNotes(java.util.List.of(jar), Set.of("aeroblender", "terrablender")).get(jar).contains("AeroBlender is the installed"));
    }

    /** A library the mod carries in META-INF/jarjar, at any depth, is installed: neither reported missing in the notes nor as a dependency. */
    @Test
    void aNestedModMeetsTheDependency(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        byte[] inner = zip("META-INF/mods.toml", "[[mods]]\nmodId=\"deeplib\"\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        var bytes = new java.io.ByteArrayOutputStream();
        try (var z = new java.util.zip.ZipOutputStream(bytes)) {
            entry(z, "META-INF/mods.toml", "[[mods]]\nmodId=\"nestedlib\"\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            entry(z, "META-INF/jarjar/deep.jar", inner);
        }
        java.nio.file.Path mod = dir.resolve("host.jar");
        try (var z = new java.util.zip.ZipOutputStream(java.nio.file.Files.newOutputStream(mod))) {
            entry(z, "META-INF/mods.toml", ("modLoader=\"javafml\"\n[[mods]]\nmodId=\"host\"\n[[dependencies.host]]\nmodId=\"nestedlib\"\nmandatory=true\n"
                    + "[[dependencies.host]]\nmodId=\"deeplib\"\nmandatory=true\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
            entry(z, "META-INF/jarjar/lib.jar", bytes.toByteArray());
        }
        LegacyJar jar = new LegacyJar(mod);
        jar.version = LegacyVersion.V1_20_1;
        LegacyModDecl decl = new LegacyModDecl();
        decl.legacyId = "host";
        jar.mods.add(decl);
        assertEquals(Set.of("nestedlib", "deeplib"), NativeLibraries1201.nestedModIds(jar));
        assertEquals(null, NativeLibraries1201.dependencyNotes(java.util.List.of(jar), Set.of()).get(jar));
        assertTrue(LegacyDependencies.presentIds(java.util.List.of(jar), java.util.List.of(), Set.of(), java.util.List.of()).containsAll(Set.of("nestedlib", "deeplib")));
    }

    private static byte[] zip(String name, byte[] content) throws java.io.IOException {
        var bytes = new java.io.ByteArrayOutputStream();
        try (var z = new java.util.zip.ZipOutputStream(bytes)) {
            entry(z, name, content);
        }
        return bytes.toByteArray();
    }

    @Test
    void everyRowHasNameAndUrl() {
        for (NativeLibraries1201.Library l : NativeLibraries1201.table().values()) {
            assertFalse(l.name().isBlank(), l.modId());
            assertTrue(l.url().startsWith("https://"), l.modId());
        }
    }

    @Test
    void dependenciesReadMandatoryAndTypeAndSkipThePlatform() {
        String toml = """
                modLoader="javafml"
                [[mods]]
                modId="ownmod"
                [[dependencies.ownmod]]
                modId="forge"
                mandatory=true
                versionRange="[47,)"
                [[dependencies.ownmod]]
                modId="GeckoLib"
                mandatory=true
                versionRange="[4.4,)"
                [[dependencies.ownmod]]
                modId="jei"
                mandatory=false
                [[dependencies.ownmod]]
                modId="curios"
                type="required"
                """;
        Map<String, Boolean> out = new LinkedHashMap<>();
        NativeLibraries1201.parseDependencies(toml, null, out);
        assertEquals(Map.of("geckolib", true, "jei", false, "curios", true), out);
    }

    /** Architectury's build puts a library into META-INF/jars/, Forge's into META-INF/jarjar/: a copy in either is translated with its mod. */
    @Test
    void aLibraryNestedInEitherFolderKeepsItsOwnApi(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        for (String folder : java.util.List.of("META-INF/jarjar/", "META-INF/jars/")) {
            java.io.ByteArrayOutputStream lib = new java.io.ByteArrayOutputStream();
            try (var z = new java.util.zip.ZipOutputStream(lib)) {
                entry(z, "META-INF/mods.toml", "modLoader=\"javafml\"\n[[mods]]\nmodId=\"architectury\"\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
                entry(z, "dev/architectury/networking/NetworkManager.class", new byte[0]);
            }
            java.nio.file.Path mod = dir.resolve(folder.replace('/', '_') + "mod.jar");
            try (var z = new java.util.zip.ZipOutputStream(java.nio.file.Files.newOutputStream(mod))) {
                entry(z, "META-INF/mods.toml", ("modLoader=\"javafml\"\nloaderVersion=\"[47,)\"\n[[mods]]\nmodId=\"ownmod\"\nversion=\"1\"\n[[dependencies.ownmod]]\n"
                        + "modId=\"minecraft\"\nmandatory=true\nversionRange=\"[1.20.1]\"\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
                entry(z, folder + "lib.jar", lib.toByteArray());
            }
            LegacyJar jar = LegacyJarInspector.inspectNested(mod);
            assertNotNull(jar, folder);
            assertEquals(Set.of("dev/architectury/networking/"), NativeLibraries1201.fallbackRoots(java.util.List.of(jar), Set.of()), folder);
            assertEquals(Set.of(), NativeLibraries1201.fallbackRoots(java.util.List.of(jar), Set.of("architectury")), folder);
        }
    }

    /** GeckoLib 4 carries mclib in a jar of its own: a mod that brings GeckoLib brings both, and both keep their own names. */
    @Test
    void theJarsANestedLibraryCarriesItselfKeepTheirOwnApiToo(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        byte[] mclib = jar("com/eliotlash/mclib/math/Variable.class", new byte[0]);
        java.io.ByteArrayOutputStream gecko = new java.io.ByteArrayOutputStream();
        try (var z = new java.util.zip.ZipOutputStream(gecko)) {
            entry(z, "META-INF/mods.toml", "modLoader=\"javafml\"\n[[mods]]\nmodId=\"geckolib\"\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            entry(z, "software/bernie/geckolib/GeckoLib.class", new byte[0]);
            entry(z, "META-INF/jarjar/mclib-20.jar", mclib);
        }
        java.nio.file.Path mod = dir.resolve("mod.jar");
        try (var z = new java.util.zip.ZipOutputStream(java.nio.file.Files.newOutputStream(mod))) {
            entry(z, "META-INF/mods.toml", ("modLoader=\"javafml\"\nloaderVersion=\"[47,)\"\n[[mods]]\nmodId=\"ownmod\"\nversion=\"1\"\n[[dependencies.ownmod]]\n"
                    + "modId=\"minecraft\"\nmandatory=true\nversionRange=\"[1.20.1]\"\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
            entry(z, "META-INF/jarjar/geckolib.jar", gecko.toByteArray());
        }
        LegacyJar jar = LegacyJarInspector.inspectNested(mod);
        assertNotNull(jar);
        assertEquals(Set.of("software/bernie/geckolib/", "com/eliotlash/mclib/"), NativeLibraries1201.fallbackRoots(java.util.List.of(jar), Set.of()));
        assertEquals(Set.of(), NativeLibraries1201.fallbackRoots(java.util.List.of(jar), Set.of("geckolib")));
    }

    private static byte[] jar(String name, byte[] data) throws java.io.IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        try (var z = new java.util.zip.ZipOutputStream(out)) {
            entry(z, name, data);
        }
        return out.toByteArray();
    }

    private static void entry(java.util.zip.ZipOutputStream z, String name, byte[] data) throws java.io.IOException {
        z.putNextEntry(new java.util.zip.ZipEntry(name));
        z.write(data);
        z.closeEntry();
    }
}
