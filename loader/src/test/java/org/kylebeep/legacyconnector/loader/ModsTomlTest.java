package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ModsTomlTest {
    private static final String TOML = """
            modLoader = "javafml" #mandatory
            # modId = "commentedout"
            [[mods]] #mandatory
            modId = "citadel" # the id
            displayName='Citadel'
            description = '''
            [[mods]]
            modId = "inside_a_description"
            '''
            [[mods]]\t
              "modId"   =   'second'
            [[dependencies.citadel]]   # trailing
            modId="neoforge"
            type = "required"
            versionRange = [
              "[4,)",
              "[[x]]"
            ]
            [[dependencies.citadel]]
            modId = "jade" # optional one
            type = "optional"
            [[dependencies.second]]
            modId = "forgeish"
            mandatory = true
            """;

    @Test
    void modsAreFoundDespiteCommentsQuotesAndSpacing() {
        assertEquals(List.of("citadel", "second"), ModsToml.modIds(TOML));
    }

    @Test
    void dependenciesKnowMandatoryAndRequired() {
        assertEquals(Map.of("neoforge", true, "jade", false, "forgeish", true), ModsToml.dependencies(TOML));
        assertEquals(List.of("neoforge", "jade", "forgeish"), ModsToml.dependencyIds(TOML));
    }

    @Test
    void aDependencyOfTheOtherSideIsNotMandatoryHere() {
        String toml = "[[dependencies.m]]\nmodId = \"ui\"\nmandatory = true\nside = 'CLIENT'\n[[dependencies.m]]\nmodId = \"data\"\ntype = \"required\"\nside = \"SERVER\"\n"
                + "[[dependencies.m]]\nmodId = \"base\"\nmandatory = true\nside = \"BOTH\"\n";
        assertEquals(Map.of("ui", true, "data", false, "base", true), ModsToml.dependencies(toml, true));
        assertEquals(Map.of("ui", false, "data", true, "base", true), ModsToml.dependencies(toml, false));
        assertEquals(Map.of("ui", true, "data", true, "base", true), ModsToml.dependencies(toml));
    }

    @Test
    void allIdsSkipCommentedOutKeysAndStringBodies() {
        assertEquals(List.of("citadel", "second", "neoforge", "jade", "forgeish"), ModsToml.allModIds(TOML));
    }

    /** The ways of writing the same file that TOML allows: either quotes, any spacing, comments, one-line tables, an owner in quotes. */
    static final List<String> WAYS = List.of("""
            modLoader="scorge"
            loaderVersion="[36,)"
            [[mods]]
            modId="addon"
            entryClass="a.b.Addon"
            [[dependencies.addon]]
            modId="library"
            versionRange="[2,)"
            side="BOTH"
            [[dependencies.addon]]
            modId="minecraft"
            versionRange="[1.16.5]"
            side="CLIENT"
            """, """
            modLoader = 'scorge' # Scala
            loaderVersion   =   '[36,)'
            [[ mods ]] # mandatory
              modId   =   'addon' # the id
              entryClass = 'a.b.Addon'
            [[ dependencies."addon" ]]   # one
              modId = 'library'
              versionRange = '[2,)'
              side = 'BOTH'
            [[dependencies.'addon']]
              modId = 'minecraft' # "forge"
              versionRange = '[1.16.5]' # "[1.20.1]"
              side = 'CLIENT'
            """, """
            modLoader = 'scorge'
            loaderVersion = '[36,)'
            mods = [{modId = 'addon', entryClass = 'a.b.Addon'}]
            dependencies.addon = [{modId = 'library', versionRange = '[2,)', side = 'BOTH'}, {modId = 'minecraft', versionRange = '[1.16.5]', side = 'CLIENT'}]
            """);

    @Test
    void everyWayOfWritingAFileReadsTheSame() {
        for (String toml : WAYS) {
            for (List<ModsToml.Table> tables : List.of(ModsToml.parse(toml), ModsToml.parseTolerant(toml))) {
                assertEquals(List.of("addon", "addon"), tables.stream().map(ModsToml::dependencyOwner).filter(java.util.Objects::nonNull).toList(), toml);
                assertEquals(List.of("addon", "library", "minecraft"), tables.stream().map(t -> t.values().get("modId")).filter(java.util.Objects::nonNull).toList(), toml);
            }
            assertEquals("scorge", ModsToml.value(toml, "modLoader"), toml);
            assertEquals(36, LegacyJarInspector.loaderLowerBound(toml), toml);
            assertEquals("[1.16.5]", LegacyJarInspector.dependencyRange(toml, "minecraft"), toml);
            assertEquals("[2,)", LegacyJarInspector.dependencyRange(toml, "library"), toml);
            assertEquals(null, LegacyJarInspector.dependencyRange(toml, "addon"), toml);
        }
    }

    /** Two owners name the same mod: the first table of the file counts, whatever the owners are called. */
    @Test
    void tablesKeepTheOrderOfTheFile() {
        for (String[] owners : new String[][] {{"zeta", "alpha"}, {"alpha", "zeta"}, {"m1", "a2"}, {"b", "a"}}) {
            String toml = "[[dependencies." + owners[0] + "]]\nmodId='minecraft'\nversionRange='[1]'\n[[dependencies." + owners[1] + "]]\nmodId='minecraft'\nversionRange='[2]'\n";
            assertEquals("[1]", LegacyJarInspector.dependencyRange(toml, "minecraft"), toml);
        }
    }
}
