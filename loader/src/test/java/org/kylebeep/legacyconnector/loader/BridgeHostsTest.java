package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.loader.transform.LegacyJarTransformer;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/** A library bridge serves the versions whose shim has its API: elsewhere the library's own jar and the references to it are left alone. */
class BridgeHostsTest {
    @TempDir
    Path dir;

    @AfterEach
    void reset() {
        LegacyVersion.setBridgedRoots(List.of());
    }

    /** A jar whose first class extends the second: {@code classes} are "name super" pairs. */
    private LegacyJar jar(LegacyVersion version, LegacyVersion source, String id, String dependencies, String... classes) throws IOException {
        Path path = dir.resolve(version.id() + "-" + id + "-" + classes.length + ".jar");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(path))) {
            for (String c : classes) {
                String[] names = c.split(" ");
                ClassWriter w = new ClassWriter(0);
                w.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, names[0], null, names.length > 1 ? names[1] : "java/lang/Object", null);
                zip.putNextEntry(new ZipEntry(names[0] + ".class"));
                zip.write(w.toByteArray());
                zip.closeEntry();
            }
        }
        LegacyJar jar = new LegacyJar(path);
        jar.version = version;
        jar.sourceVersion = source;
        LegacyModDecl mod = new LegacyModDecl();
        mod.legacyId = id;
        mod.dependencies = dependencies;
        jar.mods.add(mod);
        return jar;
    }

    private Path modsWith(String id) throws IOException {
        Path mods = Files.createDirectories(dir.resolve("mods-" + id));
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(mods.resolve(id + ".jar")))) {
            zip.putNextEntry(new ZipEntry("META-INF/neoforge.mods.toml"));
            zip.write(("modLoader=\"javafml\"\n[[mods]]\nmodId = \"" + id + "\"\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return mods;
    }

    /** EMI alone shows the recipes of old mods too: without the bridge their plugins kept the calls to an API that is not there. */
    @Test
    void aRecipeViewerIsJeiOrEmi() throws IOException {
        for (String key : List.of("jei1122", "nei")) {
            assertTrue(LibraryBridges.active(modsWith("jei")).stream().anyMatch(b -> key.equals(b.configKey()) && b.legacyModId() != null), key + " with JEI");
            assertTrue(LibraryBridges.active(modsWith("emi")).stream().anyMatch(b -> key.equals(b.configKey()) && b.legacyModId() != null), key + " with EMI");
            assertFalse(LibraryBridges.active(modsWith("other")).stream().anyMatch(b -> key.equals(b.configKey()) && b.legacyModId() != null), key + " without either");
        }
        assertFalse(LibraryBridges.standsIn("curios", Set.of("emi")));
    }

    private static LibraryBridges.Bridge bridgeOf(LegacyJar jar) {
        return LibraryBridges.bridgedBy(jar, LibraryBridges.KNOWN);
    }

    private static boolean shimHas(String version, String root) throws IOException {
        Path shim = Path.of("..", "src", "main", "java", "legacyconnector", version);
        assertTrue(Files.isDirectory(shim), shim.toAbsolutePath().toString());
        if (!root.endsWith("/")) return Files.isRegularFile(shim.resolve(root + ".java"));
        if (!Files.isDirectory(shim.resolve(root))) return false;
        try (Stream<Path> files = Files.walk(shim.resolve(root))) {
            return files.anyMatch(f -> f.toString().endsWith(".java"));
        }
    }

    @Test
    void aBridgeClaimsTheVersionsWhoseShimHasItsApi() throws IOException {
        for (LibraryBridges.Bridge b : LibraryBridges.KNOWN) {
            // no mod is replaced (the API is only shaded into others), or no API is offered
            if (b.legacyModId() == null || b.apiRoot().contains("__bridged__")) continue;
            assertEquals(shimHas("v1_7_10", b.apiRoot()), b.serves(LegacyVersion.V1_7_10), b + " on 1.7.10");
            assertEquals(shimHas("v1_12_2", b.apiRoot()), b.serves(LegacyVersion.V1_12_2), b + " on 1.12.2");
        }
    }

    /** NEI 1.4.0.5 for Minecraft 1.3.2 is a coremod whose container is still called mod_NotEnoughItems: it loaded beside JEI, half of its classes on the bridge's. */
    @Test
    void aCoremodContainerWithTheModLoaderIdIsTheLibrary() throws IOException {
        for (LegacyVersion source : new LegacyVersion[] {LegacyVersion.V1_3_2, null}) {
            LegacyJar nei = jar(LegacyVersion.V1_4_7, source, "mod_NotEnoughItems", null, "codechicken/nei/api/API");
            nei.mods.clear();
            assertNull(bridgeOf(nei), "no id at all");
            nei.containerModIds.add("mod_NotEnoughItems");
            assertNotNull(bridgeOf(nei));
        }
        // the ModLoader build before that is a mod with a class of this name, and stays hosted with an API of its own
        assertNull(bridgeOf(jar(LegacyVersion.V1_4_7, LegacyVersion.V1_2_5, "mod_NotEnoughItems", null, "codechicken/nei/api/API")));
    }

    @Test
    void aBuildForAnotherVersionIsNotReplaced() throws IOException {
        assertNotNull(bridgeOf(jar(LegacyVersion.V1_7_10, null, "Forestry", null, "forestry/api/core/ForestryAPI")));
        assertNotNull(bridgeOf(jar(LegacyVersion.V1_6_4, null, "Forestry", null, "forestry/api/core/ForestryAPI", "forestry/A")));
        assertNull(bridgeOf(jar(LegacyVersion.V1_12_2, null, "forestry", null, "forestry/api/core/ForestryAPI")));
        assertNotNull(bridgeOf(jar(LegacyVersion.V1_7_10, null, "MineTweaker3", null, "minetweaker/MineTweakerAPI")));
        assertNull(bridgeOf(jar(LegacyVersion.V1_12_2, LegacyVersion.V1_10_2, "MineTweaker3", null, "minetweaker/MineTweakerAPI")));
        // Forge 1.20.1 jars have no shim: as before
        assertNotNull(bridgeOf(jar(LegacyVersion.V1_20_1, null, "jei", null, "mezz/jei/common/Internal")));
        assertNotNull(bridgeOf(jar(LegacyVersion.V1_20_1, null, "crafttweaker", null, "com/blamejared/crafttweaker/CraftTweakerCommon")));
    }

    @Test
    void theSameLibraryUnderItsLaterModIdIsReplacedToo() throws IOException {
        assertNotNull(bridgeOf(jar(LegacyVersion.V1_7_10, null, "NotEnoughItems", null, "codechicken/nei/NEIActions")));
        assertNotNull(bridgeOf(jar(LegacyVersion.V1_12_2, null, "nei", null, "codechicken/nei/NEIActions")));
    }

    @Test
    void anEarlierLibraryOfTheSameIdAndAnotherApiIsNotReplaced() throws IOException {
        assertNotNull(bridgeOf(jar(LegacyVersion.V1_12_2, null, "crafttweaker", null, "crafttweaker/CraftTweakerAPI")));
        assertNull(bridgeOf(jar(LegacyVersion.V1_12_2, LegacyVersion.V1_11_2, "crafttweaker", null, "minetweaker/MineTweakerAPI", "minetweaker/A")));
    }

    @Test
    void onlyTheServedVersionsLinkToTheShim() {
        LegacyVersion.setBridges(LibraryBridges.KNOWN);
        assertTrue(LegacyVersion.V1_7_10.relocatesRoot("forestry/api/core/ForestryAPI"));
        assertTrue(LegacyVersion.V1_4_7.relocatesRoot("forestry/api/core/ForestryAPI"));
        assertFalse(LegacyVersion.V1_12_2.relocatesRoot("forestry/api/core/ForestryAPI"));
        assertTrue(LegacyVersion.V1_12_2.relocatesRoot("mezz/jei/api/IModPlugin"));
        assertFalse(LegacyVersion.V1_7_10.relocatesRoot("mezz/jei/api/IModPlugin"));
        assertTrue(LegacyVersion.V1_7_10.relocatesRoot("baubles/api/IBauble") && LegacyVersion.V1_12_2.relocatesRoot("baubles/api/IBauble"));
        assertTrue(LegacyVersion.V1_12_2.relocatesRoot("net/minecraft/block/Block"));
    }

    @Test
    void theBridgedModCountsAsPresentForItsVersionsOnly() {
        List<String> present = List.of("Botania", "1.7.10:Forestry", "1.12.2:jei");
        assertEquals(List.of("Botania", "Forestry"), LegacyJarTransformer.presentFor(present, LegacyVersion.V1_6_4));
        assertEquals(List.of("Botania", "jei"), LegacyJarTransformer.presentFor(present, LegacyVersion.V1_12_2));
    }

    /** Baubles Expanded has two mod ids; its second one counts as loaded only in a pack that has or requires that edition. */
    @Test
    void theOtherEditionsIdIsThereOnlyWhenAskedFor() throws IOException {
        List<LibraryBridges.Bridge> active = LibraryBridges.active(modsWith("curios"));
        LegacyJar plain = jar(LegacyVersion.V1_7_10, null, "Baubles", null, "baubles/api/IBauble");
        LegacyJar expanded = jar(LegacyVersion.V1_7_10, null, "Baubles", null, "baubles/api/IBauble", "baubles/api/expanded/IBaubleExpanded");
        LegacyModDecl second = new LegacyModDecl();
        second.legacyId = "Baubles|Expanded";
        expanded.mods.add(second);
        LegacyJar needs = jar(LegacyVersion.V1_7_10, null, "needs", "required-after:Baubles|Expanded", "a/Needs");
        java.util.function.Function<List<LegacyJar>, List<String>> ids = jars -> LibraryBridges.withoutOutgrown(jars, active, (v, c) -> true).stream()
                .map(LibraryBridges.Bridge::taggedId).filter(i -> i != null && i.toLowerCase(java.util.Locale.ROOT).contains("baubles")).distinct().sorted().toList();
        assertEquals(List.of("Baubles"), ids.apply(List.of(plain)));
        assertEquals(List.of("1.7.10:Baubles|Expanded", "Baubles"), ids.apply(List.of(expanded)));
        assertEquals(List.of("1.7.10:Baubles|Expanded", "Baubles"), ids.apply(List.of(plain, needs)));
        assertNotNull(LibraryBridges.bridgedBy(expanded, active));
    }

    @Test
    void aBridgeWithPartOfAnApiStandsDownForAModThatNeedsMore() throws IOException {
        LibraryBridges.Bridge part = new LibraryBridges.Bridge("biglib", "x/biglib/", "biglib", "x", LegacyVersion.V1_12_2, true);
        LibraryBridges.Bridge whole = new LibraryBridges.Bridge("biglib", "x/biglib/", "biglib", "x", LegacyVersion.V1_12_2);
        LegacyJar library = jar(LegacyVersion.V1_12_2, null, "biglib", null, "x/biglib/Items", "x/biglib/Model");
        LegacyJar small = jar(LegacyVersion.V1_12_2, null, "small", "required-after:biglib", "a/Small x/biglib/Items");
        LegacyJar large = jar(LegacyVersion.V1_12_2, null, "large", "required-after:biglib", "a/Large x/biglib/Model");
        LegacyJar optional = jar(LegacyVersion.V1_12_2, null, "optional", "after:biglib", "a/Optional x/biglib/Model");
        java.util.function.BiPredicate<LegacyVersion, String> shim = (v, c) -> v == LegacyVersion.V1_12_2 && Set.of("x/biglib/Items").contains(c);

        assertEquals(List.of(part), LibraryBridges.withoutOutgrown(List.of(library, small, optional), List.of(part), shim));
        assertEquals(List.of(), LibraryBridges.withoutOutgrown(List.of(library, small, large), List.of(part), shim));
        assertTrue(large.notes.stream().anyMatch(n -> n.contains("x.biglib.Model")), large.notes.toString());
        assertEquals(List.of(part), LibraryBridges.withoutOutgrown(List.of(small, large), List.of(part), shim), "nothing to take the bridge's place");
        assertEquals(List.of(whole), LibraryBridges.withoutOutgrown(List.of(library, large), List.of(whole), shim));
    }

    /** The layer has six classes of Player API: an add-on that asks for another one of the installed jar keeps that jar, whatever the package is called. */
    @Test
    void theInstalledPlayerApiServesAnAddOnThatNeedsMoreOfIt() throws IOException {
        List<LibraryBridges.Bridge> active = org.kylebeep.legacyconnector.loader.compat.CompatLibraryBridges.BRIDGES.stream().filter(b -> b.configKey().equals("playerapi")).toList();
        Set<String> here = active.stream().map(LibraryBridges.Bridge::apiRoot).collect(java.util.stream.Collectors.toSet());
        java.util.function.BiPredicate<LegacyVersion, String> shim = (v, c) -> v == LegacyVersion.V1_7_10 && here.contains(c);
        LegacyJar library = jar(LegacyVersion.V1_7_10, null, "PlayerAPI", null, "api/player/client/ClientPlayerBase", "api/player/client/IClientPlayer");
        LegacyJar small = jar(LegacyVersion.V1_7_10, null, "small", "required-after:PlayerAPI", "a/Small api/player/client/ClientPlayerBase");
        LegacyJar large = jar(LegacyVersion.V1_7_10, null, "large", "required-after:PlayerAPI@[1.3,)", "a/Base api/player/client/ClientPlayerBase", "a/Large api/player/client/IClientPlayer");

        assertEquals(6, active.size());
        assertEquals(active, LibraryBridges.withoutOutgrown(List.of(library, small), active, shim));
        assertEquals(active, LibraryBridges.withoutOutgrown(List.of(small, large), active, shim), "no jar to take the bridge's place");
        assertEquals(List.of(), LibraryBridges.withoutOutgrown(List.of(library, small, large), active, shim));
        assertEquals(1, large.notes.size(), large.notes.toString());
        assertTrue(large.notes.get(0).contains("api.player.client.IClientPlayer"), large.notes.toString());
    }

    /** With the raised limits announced to every pack, mods would take ids that packs without the library do not have. */
    @Test
    void theRaisedIdLimitsCountOnlyBesideTheirJar() throws IOException {
        List<LibraryBridges.Bridge> limits = LibraryBridges.KNOWN.stream().filter(b -> "endlessids".equals(b.configKey())).toList();
        assertEquals(1, limits.size());
        LegacyJar library = jar(LegacyVersion.V1_7_10, null, "endlessids", null, "com/falsepattern/endlessids/EndlessIDs");
        LegacyJar other = jar(LegacyVersion.V1_7_10, null, "other", null, "a/Other");
        assertEquals(limits, LibraryBridges.withoutOutgrown(List.of(library, other), limits, (v, c) -> true));
        assertEquals(List.of(), LibraryBridges.withoutOutgrown(List.of(other), limits, (v, c) -> true));
        assertEquals(limits.getFirst(), LibraryBridges.bridgedBy(library, limits), "the jar itself is not loaded");
    }

    @Test
    void anInstalledEngineFixLibraryIsPresentToOtherMods() throws IOException {
        List<LibraryBridges.Bridge> bridges = LibraryBridges.KNOWN.stream().filter(b -> b.apiRoot().startsWith("com/mitchej123/hodgepodge/")).toList();
        LegacyJar library = jar(LegacyVersion.V1_7_10, null, "hodgepodge", null, "com/mitchej123/hodgepodge/Hodgepodge");
        LegacyJar other = jar(LegacyVersion.V1_7_10, null, "other", null, "a/Other");
        assertEquals(2, LibraryBridges.withoutOutgrown(List.of(library, other), bridges, (v, c) -> true).size());
        assertEquals(List.of("com/mitchej123/hodgepodge/textures/"), LibraryBridges.withoutOutgrown(List.of(other), bridges, (v, c) -> true).stream()
                .map(LibraryBridges.Bridge::apiRoot).toList(), "without the jar only the marker interfaces are there");
    }
}
