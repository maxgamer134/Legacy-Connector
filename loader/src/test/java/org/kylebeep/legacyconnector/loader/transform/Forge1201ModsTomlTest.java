package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class Forge1201ModsTomlTest {
    /** A one-line string broken over lines (Twilight Forest 1.16's authors): FML 4 rejects it, so the break becomes an escape. */
    @Test
    void aOneLineStringBrokenOverLinesIsJoined() {
        String toml = "modLoader=\"javafml\"\n[[mods]]\nmodId=\"m\"\nauthors=\"a, b\n\" #optional\nnote='x\ny'\n"
                + "description='''\nkeep\nthis'''\n# don't \"touch\nlogo=\"l.png\"\n";
        String joined = Forge1201Transformer.joinBrokenStrings(toml);
        assertTrue(joined.contains("authors=\"a, b\\n\" #optional"), joined);
        assertTrue(joined.contains("note='x y'"), joined);
        assertTrue(joined.contains("description='''\nkeep\nthis'''"), joined);
        assertTrue(joined.contains("# don't \"touch\nlogo=\"l.png\""), joined);
    }

    @Test
    void associatesAlienEvoDependencyTablesWithItsDeclaredModId() {
        String input = """
                modLoader="javafml"
                loaderVersion="[43,)"
                [[mods]]
                modId="alienevo"
                version="1.1.2"
                [[dependencies.examplemod]]
                modId="forge"
                mandatory=true
                versionRange="[43,)"
                [[dependencies.examplemod]]
                modId="palladium"
                mandatory=true
                versionRange="[1.20.1-4.2.0,)"
                """;
        String migrated = Forge1201Transformer.modsToml(input);
        assertTrue(migrated.contains("[[dependencies.alienevo]]"), migrated);
        assertFalse(migrated.contains("[[dependencies.examplemod]]"), migrated);
        assertTrue(migrated.contains("modId=\"neoforge\""), migrated);
        assertTrue(migrated.contains("modId=\"palladium\""), migrated);
    }

    /** {@code mods.alias.<id>}: NeoForge itself checks the dependency table, so the installed mod's id has to stand in it. */
    @Test
    void anAliasedDependencyNamesTheInstalledMod() {
        org.kylebeep.legacyconnector.loader.LibraryBridges.addDefaultAlias("aliased_library_of_this_test", "installed_library");
        String input = "modLoader=\"javafml\"\nloaderVersion=\"[47,)\"\n[[mods]]\nmodId=\"m\"\nversion=\"1.0\"\n"
                + "[[dependencies.m]]\nmodId=\"aliased_library_of_this_test\"\nmandatory=true\nversionRange=\"[0.3.31,)\"\n"
                + "[[dependencies.m]]\nmodId=\"other\"\nmandatory=true\nversionRange=\"[1,)\"\n";
        String migrated = Forge1201Transformer.modsToml(input);
        assertTrue(migrated.contains("modId=\"installed_library\""), migrated);
        assertFalse(migrated.contains("aliased_library_of_this_test"), migrated);
        assertTrue(migrated.contains("modId=\"other\""), migrated);
        assertFalse(migrated.contains("0.3.31"), migrated);
    }

    /** "[0,)" rejected a library at 0.0.0-beta.1.4 (a Maven pre-release sorts below 0) and stopped the whole pack in FML's dependency check. */
    @Test
    void opensOtherModsRangesToEveryVersionIncludingPreReleases() throws Exception {
        String input = """
                modLoader="javafml"
                loaderVersion="[40,)"
                [[mods]]
                modId="reactor"
                version="1.0"
                [[dependencies.reactor]]
                modId="library"
                mandatory=true
                versionRange="[0,)"
                """;
        String migrated = Forge1201Transformer.modsToml(input);
        assertTrue(migrated.contains("versionRange=\"*\""), migrated);
        assertFalse(migrated.contains("[0,)"), migrated);
        Class<?> range;
        try {
            range = Class.forName("org.apache.maven.artifact.versioning.VersionRange");
        } catch (ClassNotFoundException e) {
            return;   // FML's Maven classes are not on this test classpath: the text check above stands
        }
        Class<?> version = Class.forName("org.apache.maven.artifact.versioning.DefaultArtifactVersion");
        Class<?> artifactVersion = Class.forName("org.apache.maven.artifact.versioning.ArtifactVersion");
        Object any = range.getMethod("createFromVersionSpec", String.class).invoke(null, "*");
        Object beta = version.getConstructor(String.class).newInstance("0.0.0-beta.1.4");
        assertTrue((Boolean) range.getMethod("containsVersion", artifactVersion).invoke(any, beta));
    }

    @Test
    void retargetsTheInlineDependencyForm() {
        String input = """
                modLoader="javafml"
                [[mods]]
                modId="repurposed_structures"
                version="7.1.19"

                [dependencies]
                "repurposed_structures" = [
                    { modId = "forge", mandatory = true, versionRange = "[46.0.1,)", ordering = "NONE", side = "BOTH" },
                    { modId = "minecraft", mandatory = true, versionRange = "[1.20.1,1.21)", ordering = "NONE", side = "BOTH" },
                ]
                """;
        String migrated = Forge1201Transformer.modsToml(input);
        assertTrue(migrated.contains("[[dependencies.repurposed_structures]]"), migrated);
        assertTrue(migrated.contains("modId=\"neoforge\"") || migrated.contains("modId = \"neoforge\""), migrated);
        assertFalse(migrated.contains("[1.20.1,1.21)"), migrated);
        assertFalse(migrated.contains("modId = \"forge\""), migrated);
    }

    @Test
    void leavesMultiModDependencyOwnersUntouched() {
        String input = """
                [[mods]]
                modId="first"
                [[mods]]
                modId="second"
                [[dependencies.examplemod]]
                modId="optional"
                mandatory=false
                versionRange="[1,)"
                """;
        String migrated = Forge1201Transformer.modsToml(input);
        assertTrue(migrated.contains("[[dependencies.examplemod]]"), migrated);
        assertFalse(migrated.contains("[[dependencies.first]]"), migrated);
    }

    /** FML 4 takes only versions that start with a digit; Forge 36 to 47 took any (found in a 1.16.5 server run: six mods stopped the launch). */
    @Test
    void modVersionsAreMadeValidForFml4() {
        assertNull(Forge1201Transformer.modVersion("1.0.2", null));
        assertEquals("1.1", Forge1201Transformer.modVersion("v1.1", null));
        assertEquals("1.0.2", Forge1201Transformer.modVersion("${version}", "1.0.2"));
        assertEquals("0.0.0-legacy", Forge1201Transformer.modVersion("${version}", null));
        assertNull(Forge1201Transformer.modVersion("${file.jarVersion}", "2.6.1"));
        assertEquals("1.9", Forge1201Transformer.modVersion("${file.jarVersion}", "v1.9"));
        assertEquals("0-beta_2", Forge1201Transformer.modVersion("beta 2", null));

        String migrated = Forge1201Transformer.modsToml("""
                modLoader="javafml"
                loaderVersion="[35,)"
                license="MIT"
                [[mods]]
                modId="example"
                version="v1.1" # the mod's own comment
                [[dependencies.example]]
                modId="minecraft"
                mandatory=true
                versionRange="[1.16,1.17]"
                """, java.util.List.of(), null);
        assertTrue(migrated.contains("version=\"1.1\""), migrated);
        // the mod's code still reads the version it declared (Forge's IModInfo.getVersion(): "v1.1" parsed as a qualifier)
        assertTrue(migrated.contains(Forge1201Transformer.LEGACY_VERSION_KEY + "=\"v1.1\""), migrated);
        assertTrue(migrated.contains("versionRange="), migrated);
    }

    /** #726: SoniCraft Demons X-Tras names itself in styled letters, each written as two escapes, which NeoForge's TOML reader refuses. */
    @org.junit.jupiter.api.Test
    void styledLettersWrittenAsTwoEscapesAreReadable() {
        String toml = "[[mods]]\nmodId=\"a\"\ndescription=\"\\u0372\\uD835\\uDC21\\uD835\\uDE26 x \\uD835 y \\\\uD835\"\n";
        String out = Forge1201Transformer.modsToml(toml);
        String letters = new String(Character.toChars(0x1D421)) + new String(Character.toChars(0x1D626));
        org.junit.jupiter.api.Assertions.assertTrue(out.contains("description=\"\\u0372" + letters + " x \uFFFD y \\\\uD835\""), out);
        org.junit.jupiter.api.Assertions.assertEquals("no escape", Forge1201Transformer.surrogateEscapes("no escape"));
    }

    /** Tables written in one line are rewritten like the usual ones: a config the manifest names too is registered once, the dependencies get NeoForge's keys. */
    @Test
    void tablesInOneLineAreRewrittenToo() {
        String toml = Forge1201Transformer.modsToml("modLoader = 'javafml'\nloaderVersion = '*'\nlicense = 'MIT'\n"
                + "mods = [{modId = 'first', version = '1.0', displayTest = 'NONE', description = \"One, {two}\\n\"}, {modId = 'second', version = '2.0'}]\n"
                + "dependencies.first = [{modId = 'second', mandatory = true, versionRange = '*', ordering = 'AFTER', side = 'BOTH'}, "
                + "{modId = 'minecraft', mandatory = true, versionRange = '1.17.x', ordering = 'NONE', side = 'BOTH'}]\n"
                + "mixins = [{config = 'a.mixins.json'}, {config = 'b.mixins.json'}]\n", List.of("a.mixins.json", "c.mixins.json"), "1.0");
        assertEquals(List.of("first", "second"), org.kylebeep.legacyconnector.loader.ModsToml.modIds(toml), toml);
        for (String config : List.of("a", "b", "c")) assertEquals(2, toml.split(config + "\\.mixins\\.json", -1).length, config + " in " + toml);
        assertEquals(java.util.Map.of("second", true, "minecraft", true), org.kylebeep.legacyconnector.loader.ModsToml.dependencies(toml), toml);
        assertFalse(toml.contains("mandatory"), toml);
        assertFalse(toml.contains("1.17.x"), toml);
        assertFalse(toml.contains("displayTest"), toml);
    }
}
