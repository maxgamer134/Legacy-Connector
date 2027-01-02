package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Declared dependency strings of legacy mods and the check for required ones that are not installed. */
class LegacyDependenciesTest {
    private static LegacyJar jar(String id, String name, String version, String deps) {
        LegacyJar jar = new LegacyJar(Path.of(id + ".jar"));
        LegacyModDecl m = new LegacyModDecl();
        m.legacyId = id;
        m.name = name;
        m.version = version;
        m.dependencies = deps;
        jar.mods.add(m);
        return jar;
    }

    @Test
    void parsesRealDependencyStrings() {
        var deps = LegacyDependencies.parse("required-after:forge@[14.23.5.2768,);required-after:cofhcore@[4.6.0,4.7.0);");
        assertEquals(2, deps.size());
        assertEquals("forge", deps.get(0).id());
        assertEquals("[14.23.5.2768,)", deps.get(0).range());
        assertEquals("cofhcore", deps.get(1).id());
        assertEquals("[4.6.0,4.7.0)", deps.get(1).range());
        assertTrue(deps.get(1).required());

        var opt = LegacyDependencies.parse("after:jei");
        assertEquals(1, opt.size());
        assertFalse(opt.get(0).required());
        assertEquals("", opt.get(0).range());

        var mixed = LegacyDependencies.parse("required-after:Forge@[10.13.4.1558,);required-after:CodeChickenCore@[1.0.7,);before:NotEnoughItems;required-client:bar;garbage");
        assertEquals(List.of("Forge", "CodeChickenCore", "NotEnoughItems", "bar"), mixed.stream().map(LegacyDependencies.Dep::id).toList());
        assertTrue(mixed.get(3).required());
        assertFalse(mixed.get(2).required());
        assertTrue(LegacyDependencies.parse("").isEmpty());
        assertTrue(LegacyDependencies.parse(null).isEmpty());
    }

    @Test
    void splitsInstructionsWrittenWithCommas() {
        // loaded on 1.12.2; a version range's comma stays inside its entry
        var deps = LegacyDependencies.parse("required-after:ebwizardry@[4.2,), after:extraalchemy, after:potioncore");
        assertEquals(3, deps.size());
        assertEquals("ebwizardry", deps.get(0).id());
        assertEquals("[4.2,)", deps.get(0).range());
        assertEquals("extraalchemy", deps.get(1).id());
        assertEquals("potioncore", deps.get(2).id());
    }

    @Test
    void reportsMissingRequiredDependencyInPlainWords() {
        LegacyJar te = jar("thermalexpansion", "Thermal Expansion", "5.5.7.1",
                "required-after:forge@[14.23.5.2768,);required-after:codechickenlib@[3.2.3,);required-after:cofhcore@[4.6.0,4.7.0);after:jei");
        LegacyJar core = jar("cofhcore", "CoFH Core", "4.6.6.1", "required-after:forge@[14.23.5.2768,)");
        Set<String> present = LegacyDependencies.presentIds(List.of(te, core), List.of(), Set.of(), List.of());
        var problems = LegacyDependencies.check(List.of(te, core), present, List.of(), true);
        assertEquals(1, problems.size());
        assertTrue(problems.get(0).fatal());
        assertEquals("Thermal Expansion requires codechickenlib ([3.2.3,)), which is not installed", problems.get(0).message());
    }

    @Test
    void theLoaderItselfIsAlwaysInstalled() {
        // what a NeoForge 1.20.2 mod declares: the loader it asks for is the one running
        LegacyJar mod = jar("a", "A", "1.0", "required-none:neoforge@[20.2,);required-none:minecraft@[1.20.2,1.20.3);required-none:java@[17,)");
        assertEquals(List.of(), LegacyDependencies.check(List.of(mod), LegacyDependencies.presentIds(List.of(mod), List.of(), Set.of(), List.of()), List.of(), true));
    }

    @Test
    void warnsOnlyWhenAPresentDependencyIsOlder() {
        LegacyJar a = jar("a", "A", "1.0", "required-after:b@[2.0,)");
        LegacyJar b = jar("b", "B", "1.5", "");
        var problems = LegacyDependencies.check(List.of(a, b), LegacyDependencies.presentIds(List.of(a, b), List.of(), Set.of(), List.of()), List.of(), true);
        assertEquals(1, problems.size());
        assertFalse(problems.get(0).fatal());
        assertTrue(LegacyDependencies.tooOld("1.5", "[2.0,)"));
        assertFalse(LegacyDependencies.tooOld("2.0.1", "[2.0,)"));
        assertFalse(LegacyDependencies.tooOld("${version}", "[2.0,)"));
    }

    @Test
    void comparesOnlyACopyOfTheSameLegacyVersion() {
        // a 1.12.2 add-on whose endercore a native mod provides is not checked against the 1.7.10 copy of endercore
        LegacyJar addon = jar("enderio", "Ender IO", "5.3.72", "required-after:endercore@[1.12.2-0.5.78,)");
        addon.version = LegacyVersion.V1_12_2;
        LegacyJar old = jar("endercore", "EnderCore", "1.7.10-0.2.0.40_beta", "");
        old.version = LegacyVersion.V1_7_10;
        Set<String> present = LegacyDependencies.presentIds(List.of(addon, old), List.of(), Set.of("endercore"), List.of());
        assertTrue(LegacyDependencies.check(List.of(addon, old), present, List.of(), true).isEmpty());
        // the same version still warns
        LegacyJar older = jar("endercore", "EnderCore", "1.12.2-0.5.70", "");
        older.version = LegacyVersion.V1_12_2;
        var problems = LegacyDependencies.check(List.of(addon, older), LegacyDependencies.presentIds(List.of(addon, older), List.of(), Set.of(), List.of()), List.of(), true);
        assertEquals(1, problems.size());
        assertFalse(problems.get(0).fatal());
    }

    @Test
    void bridgedObsoleteAndSideDependenciesAreHandled() {
        LegacyJar m = jar("m", "M", "1", "required-after:Baubles;required-after:fastcraft;required-client:clientlib;required-after:*");
        // Baubles not bridged (no Curios): missing, and the message names the modern mod
        var none = LegacyDependencies.check(List.of(m), LegacyDependencies.presentIds(List.of(m), List.of(), Set.of(), List.of()), List.of(), false);
        assertEquals(1, none.size());
        assertTrue(none.get(0).message().contains("Baubles") && none.get(0).message().contains("curios"), none.get(0).message());
        // the bridge is active, and on the client the client-only dependency counts
        var bridged = LegacyDependencies.check(List.of(m), LegacyDependencies.presentIds(List.of(m), LibraryBridges.KNOWN, Set.of(), List.of()), LibraryBridges.KNOWN, true);
        assertEquals(1, bridged.size());
        assertTrue(bridged.get(0).message().contains("clientlib"));
    }

    @Test
    void buildsTheLoadingWarningText() {
        LegacyJar te = jar("thermalexpansion", "Thermal Expansion", "5.5.7.1", "required-after:codechickenlib@[3.2.3,);required-after:Baubles");
        var problems = LegacyDependencies.check(List.of(te), LegacyDependencies.presentIds(List.of(te), List.of(), Set.of(), List.of()), List.of(), true);
        assertEquals(2, problems.size());
        String plain = java.text.MessageFormat.format(LegacyDependencies.issueKey(problems.get(0)), LegacyDependencies.issueArgs(problems.get(0), "1.12.2"));
        assertEquals("Thermal Expansion (1.12.2) requires codechickenlib [3.2.3,), which is not installed. Put its jar for Minecraft 1.12.2 into mods/1.12.2/. Thermal Expansion may fail to load or miss features without it.", plain);
        String bridged = java.text.MessageFormat.format(LegacyDependencies.issueKey(problems.get(1)), LegacyDependencies.issueArgs(problems.get(1), "1.12.2"));
        assertEquals("Thermal Expansion (1.12.2) requires Baubles (provided on 1.21.1 by curios): install curios. Thermal Expansion may fail to load or miss features without it.", bridged);
    }

    @Test
    void commaSeparatedInstructionsAreSeparateEntries() {
        LegacyModDecl m = new LegacyModDecl();
        m.dependencies = "required-after:wizardry, after:alchemy, after:potions;required-after:forge@[14.23,)";
        List<LegacyModDecl.Dependency> deps = m.parsedDependencies();
        assertEquals(List.of("wizardry", "alchemy", "potions", "forge"), deps.stream().map(LegacyModDecl.Dependency::legacyId).toList());
        assertTrue(deps.get(0).required());
        assertFalse(deps.get(1).required());
        assertEquals("[14.23,)", deps.get(3).versionRange());
    }

    @Test
    void buildsStandardForgeMissingDependencyErrorIssue() {
        LegacyJar te = jar("thermalexpansion", "Thermal Expansion", "5.5.7.1", "required-after:codechickenlib@[3.2.3,);required-after:Baubles");
        te.version = LegacyVersion.V1_12_2;
        var problems = LegacyDependencies.check(List.of(te), LegacyDependencies.presentIds(List.of(te), List.of(), Set.of(), List.of()), List.of(), true);
        assertEquals(2, problems.size());

        var issue = LegacyDependencies.missingDependencyIssue(problems.get(0), te);
        assertEquals(net.neoforged.fml.ModLoadingIssue.Severity.WARNING, issue.severity());
        assertEquals("fml.modloadingissue.missingdependency", issue.translationKey());
        assertEquals("codechickenlib", issue.translationArgs().get(0));
        assertEquals("Thermal Expansion", issue.translationArgs().get(1));
        assertEquals("[3.2.3,)", issue.translationArgs().get(2).toString());
        assertEquals("null", issue.translationArgs().get(3).toString());
        assertEquals(java.util.Optional.of("Put its jar for Minecraft 1.12.2 into mods/1.12.2/"), issue.translationArgs().get(4));
        assertEquals(te.path, issue.affectedPath());

        var bridgedIssue = LegacyDependencies.missingDependencyIssue(problems.get(1), te);
        assertEquals(net.neoforged.fml.ModLoadingIssue.Severity.WARNING, bridgedIssue.severity());
        assertEquals("Baubles", bridgedIssue.translationArgs().get(0));
        assertEquals(java.util.Optional.of("Provided on 1.21.1 by curios (install curios)"), bridgedIssue.translationArgs().get(4));

        // Malformed legacy ranges fall back to unbounded instead of throwing
        assertEquals("null", LegacyDependencies.missingDependencyIssue("dep", "Mod", "${version}", "", null).translationArgs().get(3).toString());
    }

    @Test
    void aDependencyInstalledOnlyForAnotherVersionWhoseApiDiffersIsMissing() {
        // EnderIO 1.12.2 needs EnderCore 1.12.2; only EnderCore 1.7.10 is installed (a different API)
        LegacyJar enderio = jar("enderio", "Ender IO", "5.3.72", "required-after:endercore@[0.5.76,)");
        enderio.version = LegacyVersion.V1_12_2;
        LegacyJar core1710 = jar("endercore", "EnderCore", "0.2.0.40", "");
        core1710.version = LegacyVersion.V1_7_10;
        List<LegacyJar> jars = List.of(enderio, core1710);
        // check() counts the id as present: the dependent then fails on the library's missing classes
        assertTrue(LegacyDependencies.check(jars, Set.of("enderio", "endercore"), List.of(), false).isEmpty());
        // the fit found EnderIO's calls into EnderCore missing in the 1.7.10 copy
        var problems = LegacyDependencies.otherVersionOnly(jars, Set.of("1.12.2:endercore"), Set.of(), false);
        assertEquals(1, problems.size());
        assertTrue(problems.get(0).fatal());
        assertTrue(problems.get(0).message().contains("endercore") && problems.get(0).message().contains("for Minecraft 1.12.2")
                && problems.get(0).message().contains("1.7.10") && problems.get(0).message().contains("mods/1.12.2/"), problems.get(0).message());
        // the other version's copy links, or no code links to it (a dependency used by data only): not judged
        assertTrue(LegacyDependencies.otherVersionOnly(jars, Set.of(), Set.of(), false).isEmpty());
        // a modern mod or bridge provides the id
        assertTrue(LegacyDependencies.otherVersionOnly(jars, Set.of("1.12.2:endercore"), Set.of("endercore"), false).isEmpty());
        // the dependent's own version has a copy
        LegacyJar core1122 = jar("endercore", "EnderCore", "0.5.78", "");
        core1122.version = LegacyVersion.V1_12_2;
        assertTrue(LegacyDependencies.otherVersionOnly(List.of(enderio, core1710, core1122), Set.of("1.12.2:endercore"), Set.of(), false).isEmpty());
        // a 1.7.2 or 1.6.4 dependent is in the 1.7.10 family: a 1.7.10 copy is its own version's
        LegacyJar addon172 = jar("addon", "Addon", "1", "required-after:endercore");
        addon172.version = LegacyVersion.V1_7_10;
        assertTrue(LegacyDependencies.otherVersionOnly(List.of(addon172, core1710), Set.of("1.7.10:endercore"), Set.of(), false).isEmpty());
        // the fit's notes name the pairs
        var fitResult = new org.kylebeep.legacyconnector.loader.transform.CrossVersionFit.Result(Set.of(), java.util.Map.of(),
                List.of("1.12.2 mods do not see endercore (1.7.10): its API differs, com.enderio.core.common.BlockEnder.<init> with 1 parameter(s) is missing",
                        "cross-version gap: something"), Set.of(), org.kylebeep.legacyconnector.loader.transform.CrossVersionFit.Result.NONE.classes(), java.util.Map.of());
        assertEquals(Set.of("1.12.2:endercore"), fitResult.unfit());
    }

    /** FML 1.12.2 split an instruction into its words: Just Enough Reactors writes after-required, Chisel required-after-client. */
    @Test
    void theWordsOfAnInstructionComeInAnyOrder() {
        LegacyModDecl m = new LegacyModDecl();
        m.dependencies = "after-required:jei;required-after-client:ctm;client-required-before:a;required:b, after-client:c;after:*";
        var deps = m.parsedDependencies();
        assertEquals(List.of("jei AFTER true", "ctm AFTER true", "a BEFORE true", "b NONE true", "c AFTER false"),
                deps.stream().map(d -> d.legacyId() + " " + d.ordering() + " " + d.required()).toList());

        var parsed = LegacyDependencies.parse("after-required:jei;required-client-after:ctm;server-required:x;none:y");
        assertEquals(List.of("jei", "ctm", "x"), parsed.stream().map(LegacyDependencies.Dep::id).toList());
        assertTrue(parsed.stream().allMatch(LegacyDependencies.Dep::required));
        LegacyJar mod = jar("mod", "Mod", "1.0", "required-client-after:ctm;server-required:x");
        Set<String> present = LegacyDependencies.presentIds(List.of(mod), List.of(), Set.of(), List.of());
        assertEquals(List.of("ctm"), LegacyDependencies.check(List.of(mod), present, List.of(), true).stream().map(p -> p.dep().id()).toList());
        assertEquals(List.of("x"), LegacyDependencies.check(List.of(mod), present, List.of(), false).stream().map(p -> p.dep().id()).toList());
    }
}
