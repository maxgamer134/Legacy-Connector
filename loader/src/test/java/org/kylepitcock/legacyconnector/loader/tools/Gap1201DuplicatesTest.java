package org.kylepitcock.legacyconnector.loader.tools;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The gap survey loads what the game loads: of two copies of one mod only the newer (LegacyModLocator's duplicate rule), and of a library several mods
 * carry as jar-in-jar only the newest version (NeoForge's jar-in-jar, from {@code META-INF/jarjar/metadata.json}).
 */
class Gap1201DuplicatesTest {
    @TempDir
    Path dir;

    private Path jar(String name, String modId, String version, String... nested) throws IOException {
        Path p = dir.resolve(name);
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(p))) {
            z.putNextEntry(new ZipEntry("META-INF/mods.toml"));
            z.write(("modLoader=\"javafml\"\n[[mods]]\nmodId=\"" + modId + "\"\nversion=\"" + version + "\"\n").getBytes(StandardCharsets.UTF_8));
            z.closeEntry();
            if (nested.length > 0) {
                StringBuilder json = new StringBuilder("{\"jars\":[");
                for (int i = 0; i < nested.length; i += 2) {
                    if (i > 0) json.append(',');
                    json.append("{\"identifier\":{\"group\":\"com.example\",\"artifact\":\"lib\"},\"version\":{\"range\":\"[1,)\",\"artifactVersion\":\"")
                            .append(nested[i + 1]).append("\"},\"path\":\"META-INF/jarjar/").append(nested[i]).append("\",\"isObfuscated\":false}");
                }
                z.putNextEntry(new ZipEntry("META-INF/jarjar/metadata.json"));
                z.write(json.append("]}").toString().getBytes(StandardCharsets.UTF_8));
                z.closeEntry();
            }
        }
        return p;
    }

    @Test
    void versionsCompareByTheirNumbers() {
        assertTrue(Gap1201.compareVersions("1.116.1", "1.113.1") > 0);
        assertTrue(Gap1201.compareVersions("1.3.10", "1.3.9") > 0);
        assertTrue(Gap1201.compareVersions("1.3", "1.3.0") < 0);
        assertEquals(0, Gap1201.compareVersions("2.0.6", "2.0.6"));
    }

    @Test
    void theOlderCopyOfAModIsLeftOut() throws IOException {
        Path older = jar("cc-tweaked-1.20.1-forge-1.113.1.jar", "computercraft", "1.113.1");
        Path newer = jar("cc-tweaked-1.20.1-forge-1.116.1.jar", "computercraft", "1.116.1");
        Path other = jar("other.jar", "othermod", "1.0");
        assertEquals(List.of(newer, other), Gap1201.dropOlderDuplicates(List.of(older, newer, other)));
    }

    @Test
    void aTemplatedVersionFallsBackToTheFileName() throws IOException {
        Path p = jar("somemod-1.20.1-2.4.7.jar", "somemod", "${file.jarVersion}");
        assertEquals("2.4.7", Gap1201.declaredVersion(p));
    }

    @Test
    void onlyTheNewestNestedCopyOfALibraryIsLoaded() throws IOException {
        Path a = jar("a.jar", "amod", "1", "lib-1.3.3.jar", "1.3.3");
        Path b = jar("b.jar", "bmod", "1", "lib-1.3.9.jar", "1.3.9");
        Gap1201.chooseNested(List.of(a, b));
        assertTrue(Gap1201.nestedListed.contains(a + "!META-INF/jarjar/lib-1.3.3.jar"));
        assertFalse(Gap1201.nestedChosen.contains(a + "!META-INF/jarjar/lib-1.3.3.jar"));
        assertTrue(Gap1201.nestedChosen.contains(b + "!META-INF/jarjar/lib-1.3.9.jar"));
    }

    @Test
    void aDependencyIsNoDeclaredMod() throws IOException {
        String toml = "modLoader=\"javafml\"\n[[mods]]\nmodId=\"ae2things\"\nversion=\"1.2.1\"\n"
                + "[[dependencies.ae2things]]\n    modId=\"ae2\"\n    mandatory=true\n";
        assertEquals(java.util.Set.of("ae2things"), Gap1201.declaredModIds(toml));
        Path addon = dir.resolve("AE2-Things-1.2.1.jar");
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(addon))) {
            z.putNextEntry(new ZipEntry("META-INF/mods.toml"));
            z.write(toml.getBytes(StandardCharsets.UTF_8));
            z.closeEntry();
        }
        Path ae2 = jar("appliedenergistics2-forge-15.4.9.jar", "ae2", "15.4.9");
        assertEquals(List.of(addon, ae2), Gap1201.dropOlderDuplicates(List.of(addon, ae2)), "an addon depending on a mod is no copy of it");
    }

    @Test
    void engineModsAreLeftOutLikeTheLoaderDoes() throws IOException {
        String id = org.kylepitcock.legacyconnector.loader.LibraryBridges.engineMods().keySet().iterator().next();
        Path engine = jar("engine.jar", id, "1.0");
        Path content = jar("content.jar", "somecontentmod", "1.0");
        assertEquals(List.of(content), Gap1201.dropEngineMods(List.of(engine, content)));
    }

    /** A 1.20.1 mod whose native build the game runs (a mod the layer requires, on the runtime class path) is left out like the loader leaves it out. */
    @Test
    void aModWhoseNativeBuildRunsIsLeftOut() throws IOException {
        // a mod, and a library of the table (replaced by its native build, as the loader does) that is not marked to run beside it
        String library = org.kylepitcock.legacyconnector.loader.NativeLibraries1201.table().values().stream().filter(l -> !l.preferSideBySide())
                .map(l -> l.modId()).findFirst().orElseThrow();
        Path legacy = jar("biomeapi-1.20.1.jar", "somebiomeapi", "3.0");
        Path legacyLibrary = jar("library-1.20.1.jar", library, "3.0");
        Path content = jar("content.jar", "somecontentmod", "1.0");
        Path nativeBuild = dir.resolve("biomeapi-neoforge-1.21.1.jar");
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(nativeBuild))) {
            z.putNextEntry(new ZipEntry("META-INF/neoforge.mods.toml"));
            z.write(("modLoader=\"javafml\"\n[[mods]]\nmodId=\"somebiomeapi\"\nversion=\"4.1\"\n[[mods]]\nmodId=\"" + library + "\"\nversion=\"4.1\"\n")
                    .getBytes(StandardCharsets.UTF_8));
            z.closeEntry();
        }
        Path list = dir.resolve("runtime.txt");
        Files.writeString(list, nativeBuild + "\n");
        String before = System.getProperty("gap.runtimeClasspath");
        System.setProperty("gap.runtimeClasspath", list.toString());
        try {
            assertEquals(List.of(content), Gap1201.dropNativeWins(List.of(legacy, legacyLibrary, content)));
        } finally {
            if (before == null) System.clearProperty("gap.runtimeClasspath");
            else System.setProperty("gap.runtimeClasspath", before);
        }
    }

    /** A member a set class inherits from a mod that is not in the set counts with that mod (Flux Networks' widgets extend Modern UI's View). */
    @Test
    void aMemberInheritedFromAnAbsentModCountsWithThatMod() {
        java.util.Map<String, List<String>> supers = java.util.Map.of(
                "flux/client/ColorButton", List.of("flux/client/Widget"),
                "flux/client/Widget", List.of("ui/lib/View"),
                "flux/client/Plain", List.of("net/minecraft/client/gui/Screen"),
                "net/minecraft/client/gui/Screen", List.of("java/lang/Object"));
        java.util.Set<String> provided = java.util.Set.of("flux/client/", "net/minecraft/");
        assertEquals("ui/lib/", Gap1201.absentSuperRoot("flux/client/ColorButton", supers::get, provided));
        assertEquals(null, Gap1201.absentSuperRoot("flux/client/Plain", supers::get, provided), "a gap of something present stays a gap");
        assertEquals("flux/client/ColorButton", Gap1201.ownerOf("flux/client/ColorButton.dp(F)I"));
        assertEquals("flux/client/ColorButton", Gap1201.ownerOf("flux/client/ColorButton.width:I"));
    }

    /** References made from a data generator (or a class nested in one) never run in a pack and are listed apart. */
    @Test
    void dataGeneratorsAreRecognisedThroughTheirSupertypes() {
        java.util.Map<String, List<String>> supers = java.util.Map.of(
                "tc/data/TagProvider", List.of("lib/data/GenericDataProvider"),
                "lib/data/GenericDataProvider", List.of("java/lang/Object", "net/minecraft/data/DataProvider"),
                "tc/block/Anvil", List.of("net/minecraft/world/level/block/Block"));
        assertTrue(Gap1201.dataProvider("tc/data/TagProvider", supers::get));
        assertTrue(Gap1201.dataProvider("tc/data/TagProvider$Builder", supers::get), "nested in a data generator");
        assertFalse(Gap1201.dataProvider("tc/block/Anvil", supers::get));
        assertTrue(Gap1201.dataProvider("tc/data/Lang", java.util.Map.of("tc/data/Lang", List.of("net/minecraftforge/common/data/LanguageProvider"))::get),
                "a Forge 1.20.1 data generator as the jar names it");
    }
}
