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
}
