package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.ModsToml;

/** The passes that read a mods.toml take single quotes, spaces, comments and one-line tables like the usual form. */
class ModsTomlReadersTest {
    private static final String SPACED = """
            modLoader = 'scorge' # Scala
            loaderVersion = '[36,)'
            license = 'MIT'
            [[ mods ]] # mandatory
              modId = 'addon' # the id
              version = '1.0'
              entryClass = 'a.b.Addon'
            [[ dependencies.'addon' ]] # one
              modId = 'minecraft'
              mandatory = true
              side = 'CLIENT'
            [[ mixins ]]
              config = 'addon.mixins.json' # own
            """;
    private static final String ONE_LINE = """
            modLoader = 'scorge'
            loaderVersion = '[36,)'
            license = 'MIT'
            mods = [{modId = 'addon', version = '1.0', entryClass = 'a.b.Addon'}]
            dependencies.addon = [{modId = 'minecraft', mandatory = true, side = 'CLIENT'}]
            mixins = [{config = 'addon.mixins.json'}]
            """;

    @Test
    void bothFormsAreRead() {
        for (String toml : List.of(SPACED, ONE_LINE)) {
            assertTrue(ScorgeEntries1201.isScorge(toml), toml);
            assertEquals(Map.of("a/b/Addon", "addon"), ScorgeEntries1201.entries(toml), toml);
            assertTrue(ClientOnlyMods1201.clientOnly(toml), toml);
            assertFalse(ClientOnlyMods1201.clientOnly(toml.replace("CLIENT", "BOTH")), toml);
            assertEquals("addon", EnumExtensions1201.firstModId(toml), toml);
        }
    }

    @Test
    void theWrittenFileNamesTheSameModsAndEachMixinConfigOnce() {
        for (String toml : List.of(SPACED, ONE_LINE)) {
            String out = Forge1201Transformer.modsToml(toml, List.of("addon.mixins.json", "other.mixins.json"));
            assertEquals(List.of("addon"), ModsToml.modIds(out), out);
            assertEquals(Map.of("minecraft", true), ModsToml.dependencies(out), out);
            assertEquals(List.of("addon"), ModsToml.parse(out).stream().map(ModsToml::dependencyOwner).filter(java.util.Objects::nonNull).toList(), out);
            assertEquals(List.of("addon.mixins.json", "other.mixins.json"), ModsToml.parse(out).stream().map(t -> t.values().get("config")).filter(java.util.Objects::nonNull).toList(), out);
            assertEquals("javafml", ModsToml.value(out, "modLoader"), out);
            assertTrue(EnumExtensions1201.withDeclaration(out).contains("enumExtensions="), out);
        }
    }
}
