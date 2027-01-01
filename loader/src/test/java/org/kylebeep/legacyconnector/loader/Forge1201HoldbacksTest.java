package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 1.20.1 jars NeoForge would stop the launch on: a missing language loader or a missing mandatory dependency. */
class Forge1201HoldbacksTest {
    @TempDir
    Path dir;

    private static byte[] zip(String... nameThenContent) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream o = new ZipOutputStream(bytes)) {
            for (int i = 0; i < nameThenContent.length; i += 2) {
                o.putNextEntry(new ZipEntry(nameThenContent[i]));
                o.write(nameThenContent[i + 1].getBytes(StandardCharsets.ISO_8859_1));
                o.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    private Path write(String name, byte[] data) throws Exception {
        Path p = dir.resolve(name);
        Files.write(p, data);
        return p;
    }

    private static String toml(String loader, String modId, String... requiredThenSide) {
        StringBuilder sb = new StringBuilder("modLoader=\"" + loader + "\"\nloaderVersion=\"[47,)\"\n[[mods]]\nmodId=\"" + modId + "\"\nversion=\"1\"\n");
        sb.append("[[dependencies.").append(modId).append("]]\nmodId=\"minecraft\"\nmandatory=true\nversionRange=\"[1.20.1,1.21)\"\nside=\"BOTH\"\n");
        for (int i = 0; i < requiredThenSide.length; i += 2) {
            sb.append("[[dependencies.").append(modId).append("]]\nmodId=\"").append(requiredThenSide[i]).append("\"\nmandatory=true\nversionRange=\"*\"\nside=\"")
                    .append(requiredThenSide[i + 1]).append("\"\n");
        }
        return sb.toString();
    }

    private LegacyJar legacy(String modId, String toml) throws Exception {
        LegacyJar j = new LegacyJar(write(modId + ".jar", zip("META-INF/mods.toml", toml)));
        j.version = LegacyVersion.V1_20_1;
        LegacyModDecl d = new LegacyModDecl();
        d.legacyId = modId;
        d.name = modId;
        d.version = "1";
        d.mainClass = "";
        j.mods.add(d);
        return j;
    }

    @Test
    void sideOfADependencyCounts() {
        String t = toml("javafml", "a", "jei", "CLIENT", "lib", "BOTH", "srv", "SERVER");
        assertEquals(List.of("jei", "lib"), Forge1201Holdbacks.requiredIds(t, true));
        assertEquals(List.of("lib", "srv"), Forge1201Holdbacks.requiredIds(t, false));
    }

    @Test
    void languageProvidersAreFoundByServiceModuleOrClassName() throws Exception {
        String service = Forge1201Holdbacks.LANGUAGE_SERVICE;
        // a provider that names its language only in the module name (Scala: class com.kotori316.scala_lib.ScalaLanguageProvider)
        Path scala = write("scala.jar", zip("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\r\nAutomatic-Module-Name: kotori_scala\r\n\r\n",
                service, "com.kotori316.scala_lib.ScalaLanguageProvider\n"));
        // a library jar whose loader is nested (Kotlin for Forge 5)
        String lang = new String(zip(service, "thedarkcolour.kotlinforforge.neoforge.KotlinLanguageLoader\n"), StandardCharsets.ISO_8859_1);
        Path kotlin = write("kff.jar", zip("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\r\nFMLModType: LIBRARY\r\n\r\n", "META-INF/jarjar/lang.jar", lang));
        // a jar that only mentions the name without being a provider
        Path other = write("other.jar", zip("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\r\nAutomatic-Module-Name: scalaforge\r\n\r\n"));
        Set<String> tokens = Forge1201Holdbacks.languageTokens(List.of(scala, kotlin, other));
        assertTrue(Forge1201Holdbacks.provided("kotori_scala", tokens));
        assertTrue(Forge1201Holdbacks.provided("kotlinforforge", tokens));
        assertFalse(Forge1201Holdbacks.provided("scalaforge", tokens));
    }

    @Test
    void missingLanguageHoldsTheJarBack() throws Exception {
        LegacyJar kotlinMod = legacy("kmod", toml("kotlinforforge", "kmod"));
        LegacyJar javaMod = legacy("jmod", toml("javafml", "jmod"));
        Map<LegacyJar, String> out = Forge1201Holdbacks.missingLanguage(List.of(kotlinMod, javaMod), List.of());
        assertNotNull(out.get(kotlinMod));
        assertTrue(out.get(kotlinMod).contains("kotlinforforge"));
        assertNull(out.get(javaMod));
    }

    @Test
    void aNestedModsMissingDependencyHoldsTheOuterJarBack() throws Exception {
        // a jetpack mod carrying a Kotlin flight library: NeoForge loads the nested mod and stopped the game on its missing dependency
        String lib = new String(zip("META-INF/mods.toml", toml("javafml", "flightlib", "kotlinforforge", "BOTH", "jetpack", "BOTH")), StandardCharsets.ISO_8859_1);
        String other = new String(zip("META-INF/mods.toml", toml("javafml", "helper", "jetpack", "BOTH")), StandardCharsets.ISO_8859_1);
        LegacyJar j = new LegacyJar(write("jetpack.jar", zip("META-INF/mods.toml", toml("javafml", "jetpack", "flightlib", "BOTH"),
                "META-INF/jarjar/flightlib.jar", lib, "META-INF/jarjar/helper.jar", other)));
        j.version = LegacyVersion.V1_20_1;
        LegacyModDecl d = new LegacyModDecl();
        d.legacyId = "jetpack";
        d.name = "jetpack";
        d.version = "1";
        d.mainClass = "";
        j.mods.add(d);
        // the nested library's own need counts; what the jar and its nested mods provide themselves does not
        assertEquals(List.of("kotlinforforge"), Forge1201Holdbacks.requiredIds(j, true));
        assertNotNull(Forge1201Holdbacks.unmetRequired(List.of(j), x -> true, Set.of(), x -> Set.of("flightlib", "helper"), true).get(j));
    }

    @Test
    void missingMandatoryDependenciesHoldBackTheirChain() throws Exception {
        LegacyJar addon = legacy("shaderaddon", toml("javafml", "shaderaddon", "oculus", "BOTH")); // an engine mod: never loaded here
        LegacyJar onAddon = legacy("onaddon", toml("javafml", "onaddon", "shaderaddon", "BOTH")); // left out once its dependency is
        LegacyJar onNative = legacy("onnative", toml("javafml", "onnative", "nativemod", "BOTH"));
        LegacyJar onLegacy = legacy("onlegacy", toml("javafml", "onlegacy", "onnative", "BOTH"));
        LegacyJar clientOnly = legacy("clientonly", toml("javafml", "clientonly", "absentclientmod", "CLIENT"));
        List<LegacyJar> all = List.of(addon, onAddon, onNative, onLegacy, clientOnly);
        Map<LegacyJar, String> out = Forge1201Holdbacks.unmetRequired(all, j -> true, Set.of("nativemod"), j -> Set.of(), false);
        assertTrue(out.get(addon).contains("engine mod"), out.get(addon));
        assertNotNull(out.get(onAddon));
        assertNull(out.get(onNative));
        assertNull(out.get(onLegacy));
        assertNull(out.get(clientOnly), "a CLIENT dependency does not count on a dedicated server");
        assertNotNull(Forge1201Holdbacks.unmetRequired(all, j -> true, Set.of("nativemod"), j -> Set.of(), true).get(clientOnly));

        Map<LegacyJar, Forge1201Holdbacks.Missing> details = Forge1201Holdbacks.unmetRequiredDetails(all, j -> true, Set.of("nativemod"), j -> Set.of(), false);
        assertEquals("oculus", details.get(addon).depId());
        assertFalse(details.get(addon).transitive(), "direct missing dependency is reported on the Forge error screen");
        assertEquals("shaderaddon", details.get(onAddon).depId());
        assertTrue(details.get(onAddon).transitive(), "transitive holdback does not clutter the error screen");
    }

    /** AeroBlender's 1.21.1 build moved its classes: a mod for the 1.20.1 one failed on the first of them, so only the 1.20.1 build satisfies it. */
    @Test
    void aNativeBuildWithOtherClassesDoesNotSatisfyTheDependency() throws Exception {
        LegacyJar addon = legacy("skyaddon", toml("javafml", "skyaddon", "aeroblender", "BOTH"));
        LegacyJar library = legacy("aeroblender", toml("javafml", "aeroblender"));
        String reason = Forge1201Holdbacks.unmetRequired(List.of(addon), j -> true, Set.of("aeroblender"), j -> Set.of(), true).get(addon);
        assertNotNull(reason);
        assertTrue(reason.contains("1.20.1 build"), reason);
        assertNull(Forge1201Holdbacks.unmetRequired(List.of(addon, library), j -> true, Set.of(), j -> Set.of(), true).get(addon));
    }

    @Test
    void modsOfTheClassPathCountInDevelopmentRunsOnly() throws Exception {
        Path lib = write("biomelib.jar", zip("META-INF/neoforge.mods.toml", "modLoader=\"javafml\"\nloaderVersion=\"[4,)\"\n[[mods]]\nmodId=\"biomelib\"\nversion=\"4\"\n"));
        Path plain = write("plain.jar", zip("a.txt", "a"));
        assertEquals(Set.of("biomelib"), Forge1201Holdbacks.developmentMods(false, List.of(lib, plain, dir.resolve("absent.jar"))));
        assertEquals(Set.of(), Forge1201Holdbacks.developmentMods(true, List.of(lib)));
    }

    @Test
    void nestedModsOfANativeLibraryJarCountAsInstalled() throws Exception {
        Path mods = Files.createDirectories(dir.resolve("mods"));
        String nestedMod = new String(zip("META-INF/neoforge.mods.toml", "modLoader=\"kotlinforforge\"\nloaderVersion=\"[5,)\"\n[[mods]]\nmodId=\"kotlinforforge\"\nversion=\"5\"\n"),
                StandardCharsets.ISO_8859_1);
        Files.write(mods.resolve("kff-all.jar"), zip("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\r\nFMLModType: LIBRARY\r\n\r\n", "META-INF/jarjar/kffmod.jar", nestedMod));
        assertTrue(LibraryBridges.modernModIds(mods).contains("kotlinforforge"));
    }

    @Test
    void warningScreenSendsNativeOnlyLibrariesToTheirNeoForgeBuild() {
        LegacyModDecl mod = new LegacyModDecl();
        mod.legacyId = "addon";
        mod.name = "Addon";
        LegacyDependencies.Problem p = new LegacyDependencies.Problem(mod, new LegacyDependencies.Dep("required", "kotlinforforge", "[4,)"), "x", true);
        assertTrue(LegacyDependencies.issueKey(p).contains("install the NeoForge 1.21.1 build of {4}"));
        assertEquals("Kotlin for Forge", LegacyDependencies.issueArgs(p, "1.20.1")[4]);
    }
}
