package org.kylebeep.legacyconnector.mixinplugin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class LegacyMixinPluginTest {
    @Test
    void allowsAlienEvoMixinToTargetPalladiumWhenDependencyIsDeclared() {
        String metadata = """
                [[dependencies.alienevo]]
                modId="forge"
                type="required"
                ordering="NONE"
                versionRange="[43,)"

                [[dependencies.alienevo]]
                modId="palladium"
                type="required"
                ordering="AFTER"
                versionRange="*"
                """;

        Map<String, Set<String>> dependencies =
                LegacyMixinPlugin.parseDeclaredDependencies(metadata, Set.of("alienevo"));

        assertEquals(Set.of("forge", "palladium"), dependencies.get("alienevo"));
        assertTrue(LegacyMixinPlugin.declaresDependency(
                Set.of("alienevo"), Set.of("palladium"), dependencies));
    }

    /** A mod writes its ids in either kind of quotes (MagicLib's one-line tables use single ones), and may put the owner in quotes too. */
    @Test
    void readsIdsInEitherKindOfQuotes() {
        String metadata = """
                [[dependencies.addon]]
                modId = 'library'
                mandatory = true

                [[dependencies."addon"]]
                modId = 'minecraft'

                [[dependencies.'addon']]
                modId = "other"
                """;

        assertEquals(Map.of("addon", Set.of("library", "minecraft", "other")), LegacyMixinPlugin.parseDeclaredDependencies(metadata, Set.of("addon")));
    }

    @Test
    void doesNotAllowCrossModMixinWithoutDeclaredDependency() {
        String metadata = """
                [[dependencies.alienevo]]
                modId="forge"
                type="required"
                ordering="NONE"
                versionRange="[43,)"
                """;

        Map<String, Set<String>> dependencies =
                LegacyMixinPlugin.parseDeclaredDependencies(metadata, Set.of("alienevo"));

        assertFalse(LegacyMixinPlugin.declaresDependency(
                Set.of("alienevo"), Set.of("palladium"), dependencies));
    }

    @Test
    void doesNotGuessPlaceholderDependencyOwnerInMultiModJar() {
        String metadata = """
                [[dependencies.examplemod]]
                modId="palladium"
                type="required"
                ordering="AFTER"
                versionRange="*"
                """;

        Map<String, Set<String>> dependencies =
                LegacyMixinPlugin.parseDeclaredDependencies(metadata, Set.of("alienevo", "fisktag"));

        assertEquals(Map.of(), dependencies);
        assertFalse(LegacyMixinPlugin.declaresDependency(
                Set.of("alienevo", "fisktag"), Set.of("palladium"), dependencies));
    }

    @Test
    void dependencyOfAnotherModInSameJarDoesNotAuthorizeAlienEvoMixin() {
        String metadata = """
                [[dependencies.fisktag]]
                modId="palladium"
                type="required"
                ordering="AFTER"
                versionRange="*"
                """;

        Map<String, Set<String>> dependencies =
                LegacyMixinPlugin.parseDeclaredDependencies(metadata, Set.of("alienevo", "fisktag"));

        assertFalse(LegacyMixinPlugin.declaresDependency(
                Set.of("alienevo"), Set.of("palladium"), dependencies));
        assertTrue(LegacyMixinPlugin.declaresDependency(
                Set.of("fisktag"), Set.of("palladium"), dependencies));
    }

    /** Every dropped injection, injection point and class of a translated jar's mixin-dropped.txt is a problem of its mod; neutralised members and rerouted shadows are not. */
    @org.junit.jupiter.api.Test
    void droppedEntriesAreTheLinesAfterTheSummaryExceptNeutralisedMembers() {
        String text = "2 mixin injection(s), 0 injection point(s) and 1 mixin class(es) were dropped at translation (...)\n"
                + "m.A.onCreate createPackForMod return type changed\n"
                + "m.B.onTick tick gone\n"
                + "class m/C\n"
                + "neutralised m.D.x answers a default\n"
                + "rerouted Mixin m.E: shadow field f (retyped in 1.21.1) goes through the migration helpers\n"
                + "3 member(s)/class(es) mention a class that does not exist at run time (...)\n";
        org.junit.jupiter.api.Assertions.assertEquals(java.util.List.of("m.A.onCreate createPackForMod return type changed", "m.B.onTick tick gone", "class m/C"),
                LegacyMixinPlugin.droppedEntries(text));
    }
    @Test
    void aDeclaredDependencyCoversTheLibrariesNestedInItsJar() {
        // a library jar-in-jar inside the declared mod's jar ships with it: the mod's mixin on a library class applies, as on Forge 1.20.1
        String outer = "union:/cache/host-1.0.jar%23216!/";
        String nested = "union:/cache/host-1.0.jar%23216_/META-INF/jarjar/lib-2.0.jar%23255!/";
        String deeper = "union:/cache/host-1.0.jar%23216_/META-INF/jarjar/lib-2.0.jar%23255_/META-INF/jarjar/inner-3.0.jar%23300!/";
        Map<String, Set<String>> ids = Map.of(outer, Set.of("host"), nested, Set.of("lib"), deeper, Set.of("inner"));
        Map<String, Set<String>> dependencies = Map.of("addon", Set.of("host"));
        assertTrue(LegacyMixinPlugin.declaresDependency(Set.of("addon"), LegacyMixinPlugin.shippedWith(nested, ids), dependencies));
        assertTrue(LegacyMixinPlugin.declaresDependency(Set.of("addon"), LegacyMixinPlugin.shippedWith(deeper, ids), dependencies));
        assertEquals(Set.of("lib", "host"), LegacyMixinPlugin.shippedWith(nested, ids));
        // an add-on's library names only the add-on; a cycle ends
        Map<String, Set<String>> chain = Map.of("fix", Set.of("addon"), "addon", Set.of("host", "fix"), "host", Set.of("minecraft"));
        assertTrue(LegacyMixinPlugin.declaresDependency(Set.of("fix"), Set.of("host"), chain));
        assertFalse(LegacyMixinPlugin.declaresDependency(Set.of("host"), Set.of("addon"), chain));
        assertFalse(LegacyMixinPlugin.declaresDependency(Set.of("fix"), Set.of("other"), chain));
        // a jar of its own is not covered by another mod's dependency, nor is the outer jar by a dependency on its library
        assertFalse(LegacyMixinPlugin.declaresDependency(Set.of("addon"),
                LegacyMixinPlugin.shippedWith("union:/cache/other-1.0.jar%23217!/", Map.of("union:/cache/other-1.0.jar%23217!/", Set.of("other"))), dependencies));
        assertFalse(LegacyMixinPlugin.declaresDependency(Set.of("addon"), LegacyMixinPlugin.shippedWith(outer, ids), Map.of("addon", Set.of("lib"))));
    }

    private static final String HOSTED = "union:/cache/old-1.0.jar%23216!/", HOSTED_LIBRARY = "union:/cache/old-1.0.jar%23216_/META-INF/jarjar/lib.jar%23255!/";
    private static final String HOSTED_1201 = "union:/cache/forge-2.0.jar%23217!/", NATIVE = "union:/mods/addon.jar%23300!/";
    private static final Map<String, Set<String>> HOSTED_IDS = Map.of(HOSTED, Set.of("oldmod"), HOSTED_1201, Set.of("forgemod"));

    private static boolean applies(String target, String toml) {
        return LegacyMixinPlugin.writtenForHosted(NATIVE, target, Map.of(NATIVE, LegacyMixinPlugin.nativeDependencies(LegacyMixinPlugin.toml(toml))), HOSTED_IDS);
    }

    private static String dependency(String owner, String id, String type) {
        return "[[dependencies." + owner + "]] # a comment\nmodId = '" + id + "'\n" + (type == null ? "" : "type=\"" + type + "\"\n");
    }

    /** A native mod's mixins apply to a hosted 1.7.10 or 1.20.1 class only when its mod depends on the layer and on the hosted mod. */
    @Test
    void aNativeModDeclaresTheLayerAndTheHostedMod() {
        String mod = "[[mods]]\nmodId=\"addon\"\nversion=\"${file.jarVersion}\"\n";
        for (String[] host : new String[][] {{HOSTED, "oldmod"}, {HOSTED_LIBRARY, "oldmod"}, {HOSTED_1201, "forgemod"}}) {
            String layer = dependency("addon", "legacyconnector", "required"), hosted = dependency("addon", host[1], "optional");
            assertTrue(applies(host[0], mod + layer + hosted));
            assertTrue(applies(host[0], mod + dependency("addon", host[1], null) + dependency("addon", "legacyconnector", "OPTIONAL")));
            assertFalse(applies(host[0], mod + hosted)); // an add-on of the modern port names this id too
            assertFalse(applies(host[0], mod + layer));
            assertFalse(applies(host[0], mod));
            assertFalse(applies(host[0], mod + layer + dependency("addon", "othermod", "required")));
            assertFalse(applies(host[0], mod + layer + dependency("addon", host[1], "incompatible")));
            assertFalse(applies(host[0], mod + dependency("addon", "legacyconnector", "discouraged") + hosted));
            // one mod of the jar says both; a table for an id the jar does not hold says nothing
            String second = "[[mods]]\nmodId=\"second\"\n";
            assertFalse(applies(host[0], mod + second + layer + dependency("second", host[1], "required")));
            assertFalse(applies(host[0], mod + dependency("missing", "legacyconnector", "required") + dependency("missing", host[1], "required")));
        }
    }

    /** A native mod nested in another jar speaks for itself: its own declaration counts, that of the jar around it does not. */
    @Test
    void aNestedNativeModSpeaksForItself() {
        String nested = "union:/mods/addon.jar%23300_/META-INF/jarjar/inner.jar%23301!/";
        Map<String, Set<String>> both = LegacyMixinPlugin.nativeDependencies(LegacyMixinPlugin.toml(
                "[[mods]]\nmodId=\"inner\"\n" + dependency("inner", "legacyconnector", "required") + dependency("inner", "oldmod", "required")));
        assertTrue(LegacyMixinPlugin.writtenForHosted(nested, HOSTED, Map.of(nested, both), HOSTED_IDS));
        assertFalse(LegacyMixinPlugin.writtenForHosted(nested, HOSTED, Map.of(NATIVE, both), HOSTED_IDS));
        assertFalse(LegacyMixinPlugin.writtenForHosted(NATIVE, HOSTED, Map.of(nested, both), HOSTED_IDS));
    }

    /** A mod that loads as {@code <id>_legacy} because some jar names its id is still meant by the plain id, unless a native mod has that id. */
    @Test
    void aRenamedModIsKnownByItsOwnId() {
        // the file as the loader writes it, not a copy of its format
        assertEquals(org.kylebeep.legacyconnector.loader.meta.ModMetadataGenerator.LEGACY_JSON, LegacyMixinPlugin.LEGACY_MODS);
        String described = described("OldMod", "other");
        Set<String> loads = Set.of("oldmod_legacy", "other");
        Map<String, String> renamed = LegacyMixinPlugin.renamedIds(described, loads);
        assertEquals(Map.of("oldmod_legacy", "oldmod"), renamed);
        assertEquals(Map.of("oldmod_legacy2", "oldmod"), LegacyMixinPlugin.renamedIds(described, Set.of("oldmod_legacy2")));
        assertEquals(Map.of(), LegacyMixinPlugin.renamedIds(described("ComputerCraft"), Set.of("computercraft_legacy"))); // its name for good
        assertEquals(Map.of(), LegacyMixinPlugin.renamedIds(described, Set.of("oldmod_legacy_addon")));
        Set<String> names = LegacyMixinPlugin.hostedNames(loads, renamed, Set.of("somemod"));
        assertEquals(Set.of("oldmod_legacy", "oldmod", "other"), names);
        assertEquals(loads, LegacyMixinPlugin.hostedNames(loads, renamed, Set.of("oldmod"))); // the native port is installed: the id is its own
        String line = LegacyMixinPlugin.skippedMessage("addon.mixins.json", "old/mod/Thing", Set.of("oldmod_legacy", "oldmod"), true);
        assertTrue(line.contains("\"oldmod\"") && !line.contains("oldmod_legacy"), line);
        assertTrue(LegacyMixinPlugin.skippedMessage("addon.mixins.json", "old/mod/Thing", Set.of("oldmod_legacy"), true).contains("\"oldmod_legacy\""));
    }

    /** What the loader writes into a translated 1.7.10 jar about its mods. */
    private static String described(String... legacyIds) {
        var jar = new org.kylebeep.legacyconnector.loader.LegacyJar(java.nio.file.Path.of("old.jar"));
        jar.version = org.kylebeep.legacyconnector.loader.LegacyVersion.V1_7_10;
        for (String id : legacyIds) {
            var mod = new org.kylebeep.legacyconnector.loader.LegacyModDecl();
            mod.legacyId = id;
            mod.mainClass = "old/mod/" + id;
            jar.mods.add(mod);
        }
        return new String(org.kylebeep.legacyconnector.loader.meta.ModMetadataGenerator.legacyJson(jar), java.nio.charset.StandardCharsets.UTF_8);
    }

    /** The log line names the config, the class and what to declare. */
    @Test
    void theSkipLineSaysWhatToDeclare() {
        String line = LegacyMixinPlugin.skippedMessage("addon.mixins.json", "old/mod/Thing", Set.of("oldmod"), true);
        for (String part : new String[] {"addon.mixins.json", "old.mod.Thing", "\"legacyconnector\" and \"oldmod\"", "neoforge.mods.toml"}) assertTrue(line.contains(part), line);
        assertFalse(LegacyMixinPlugin.skippedMessage("old.mixins.json", "old/mod/Thing", Set.of("oldmod"), false).contains("legacyconnector"));
    }

    /** The degraded report keeps 200 characters: the dropped-injection summary leads with the counts and the examples, not the explanation. */
    @Test
    void dropSummaryKeepsCountsAndExamples() {
        String line = "5 mixin injection(s), 0 injection point(s) and 0 mixin class(es) were dropped at translation (their 1.20.1 target no longer exists "
                + "or changed shape in 1.21.1); that part of the mod does nothing, e.g. net/minecraft/A.b()V, net/minecraft/C.d";
        assertEquals("5 mixin injection(s), 0 injection point(s) and 0 mixin class(es) dropped; e.g. net/minecraft/A.b()V, net/minecraft/C.d",
                LegacyMixinPlugin.compactDropSummary(line));
        assertEquals("0 mixin injection(s), 0 injection point(s) and 2 mixin class(es) dropped",
                LegacyMixinPlugin.compactDropSummary("0 mixin injection(s), 0 injection point(s) and 2 mixin class(es) were dropped at translation (their "
                        + "1.20.1 target no longer exists or changed shape in 1.21.1); that part of the mod does nothing"));
        assertEquals("something else", LegacyMixinPlugin.compactDropSummary("something else"));
    }
}
