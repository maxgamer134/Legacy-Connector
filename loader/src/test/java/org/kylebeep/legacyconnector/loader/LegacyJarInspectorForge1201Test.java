package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.kylebeep.legacyconnector.loader.meta.ModMetadataGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Regression coverage for Forge 1.20.1 TOML dependency metadata. */
class LegacyJarInspectorForge1201Test {

    @Test
    void preservesDependenciesWhenSingleModUsesForgeTemplateOwner(@TempDir Path tempDir) throws Exception {
        Path jarPath = tempDir.resolve("alienevo.jar");
        String modsToml = """
                modLoader="javafml"
                loaderVersion="[43,)"
                license="All rights reserved"

                [[mods]]
                modId="alienevo"
                version="1.5.0-dev.24"
                displayName="AlienEvo"

                [[dependencies.examplemod]]
                modId="forge"
                mandatory=true
                versionRange="[43,)"
                ordering="NONE"
                side="BOTH"

                [[dependencies.examplemod]]
                modId="minecraft"
                mandatory=true
                versionRange="[1.19.2,)"
                ordering="NONE"
                side="BOTH"

                [[dependencies.examplemod]]
                modId="palladium"
                mandatory=true
                versionRange="[1.20.1-4.2.0,)"
                ordering="AFTER"
                side="BOTH"

                [[dependencies.examplemod]]
                modId="terrablender"
                mandatory=true
                versionRange="[3.0.0.0,)"
                ordering="AFTER"
                side="BOTH"
                """;

        try (ZipOutputStream output = new ZipOutputStream(Files.newOutputStream(jarPath))) {
            output.putNextEntry(new ZipEntry("META-INF/mods.toml"));
            output.write(modsToml.getBytes(StandardCharsets.UTF_8));
            output.closeEntry();
        }

        LegacyJar inspected;
        try (ZipFile zip = new ZipFile(jarPath.toFile())) {
            inspected = LegacyJarInspector.inspectForge1201(zip, jarPath);
        }

        assertNotNull(inspected);
        assertEquals(1, inspected.mods.size());
        LegacyModDecl mod = inspected.mods.get(0);
        assertEquals("alienevo", mod.legacyId);
        assertTrue(mod.parsedDependencies().contains(
                new LegacyModDecl.Dependency("palladium", true, "AFTER", "[1.20.1-4.2.0,)")));
        assertTrue(mod.parsedDependencies().stream()
                .anyMatch(dependency -> dependency.legacyId().equals("forge") && dependency.required()));
        assertTrue(mod.parsedDependencies().stream()
                .anyMatch(dependency -> dependency.legacyId().equals("minecraft") && dependency.required()));
        assertTrue(mod.parsedDependencies().contains(
                new LegacyModDecl.Dependency("terrablender", true, "AFTER", "[3.0.0.0,)")));

        ModMetadataGenerator.setLoadedMods(List.of("alienevo", "palladium", "terrablender"));
        try {
            String generated = new String(ModMetadataGenerator.modsToml(inspected), StandardCharsets.UTF_8);
            assertTrue(generated.contains("[[dependencies.alienevo]]"));
            assertTrue(generated.contains("modId=\"palladium\"\ntype=\"required\"\nversionRange=\"*\"\nordering=\"AFTER\""));
        } finally {
            ModMetadataGenerator.setLoadedMods(List.of());
        }
    }

    /** MagicLib asks for malilib with {@code side = 'CLIENT'}: a server without it lacks nothing. */
    @Test
    void theSideOfADependencyIsKept(@TempDir Path tempDir) throws Exception {
        Path jarPath = tempDir.resolve("sided.jar");
        StringBuilder toml = new StringBuilder("modLoader=\"javafml\"\nloaderVersion=\"[47,)\"\nlicense=\"MIT\"\n[[mods]]\nmodId=\"sided\"\nversion=\"1\"\n");
        for (String side : List.of("CLIENT", "SERVER", "BOTH"))
            toml.append("[[dependencies.sided]]\nmodId=\"lib").append(side.toLowerCase(java.util.Locale.ROOT)).append("\"\nmandatory=true\nversionRange=\"[1,)\"\nordering=\"")
                    .append(side.equals("BOTH") ? "NONE" : "AFTER").append("\"\nside='").append(side).append("'\n");
        try (ZipOutputStream output = new ZipOutputStream(Files.newOutputStream(jarPath))) {
            output.putNextEntry(new ZipEntry("META-INF/mods.toml"));
            output.write(toml.toString().getBytes(StandardCharsets.UTF_8));
            output.closeEntry();
        }
        LegacyJar jar;
        try (ZipFile zip = new ZipFile(jarPath.toFile())) {
            jar = LegacyJarInspector.inspectForge1201(zip, jarPath);
        }
        assertNotNull(jar);
        assertTrue(jar.mods.get(0).parsedDependencies().contains(new LegacyModDecl.Dependency("libclient", true, "AFTER", "[1,)")));
        for (boolean client : new boolean[] {true, false}) {
            List<LegacyDependencies.Problem> missing = LegacyDependencies.check(List.of(jar), java.util.Set.of("sided"), List.of(), client);
            assertEquals(2, missing.size(), missing.toString());
            assertTrue(missing.toString().contains(client ? "libclient" : "libserver"), missing.toString());
            assertTrue(missing.toString().contains("libboth"), missing.toString());
        }
    }

    @Test
    void doesNotGuessPlaceholderOwnerForMultiModJar(@TempDir Path tempDir) throws Exception {
        Path jarPath = tempDir.resolve("multi-mod.jar");
        String modsToml = """
                modLoader="javafml"
                loaderVersion="[43,)"

                [[mods]]
                modId="firstmod"
                version="1.0"
                displayName="First"

                [[mods]]
                modId="secondmod"
                version="1.0"
                displayName="Second"

                [[dependencies.examplemod]]
                modId="palladium"
                mandatory=true
                versionRange="[1.20.1-4.2.0,)"
                ordering="AFTER"
                side="BOTH"
                """;

        try (ZipOutputStream output = new ZipOutputStream(Files.newOutputStream(jarPath))) {
            output.putNextEntry(new ZipEntry("META-INF/mods.toml"));
            output.write(modsToml.getBytes(StandardCharsets.UTF_8));
            output.closeEntry();
        }

        LegacyJar inspected;
        try (ZipFile zip = new ZipFile(jarPath.toFile())) {
            inspected = LegacyJarInspector.inspectForge1201(zip, jarPath);
        }

        assertNotNull(inspected);
        assertEquals(2, inspected.mods.size());
        assertTrue(inspected.mods.stream().allMatch(mod -> mod.dependencies.isEmpty()),
                "An ambiguous placeholder owner must not assign the dependency to either mod");
    }

    /** The one-line form of the tables: only the entries of {@code mods} are mods of the jar, those of {@code dependencies.x} are what they need. */
    @Test
    void inlineTablesKeepModsAndDependenciesApart(@TempDir Path tempDir) throws Exception {
        Path jarPath = tempDir.resolve("inline.jar");
        String modsToml = """
                modLoader = 'javafml'
                loaderVersion = '[47,)'
                license = 'LGPL-3'
                mods = [{modId = 'first', version = '1.0', displayName = 'First', description = "One, {two} [three] \\"four\\".\\n"}, {modId = 'second', version = '2.0', displayName = 'Second'}]
                dependencies.first = [{modId = 'second', mandatory = true, versionRange = '*', ordering = 'AFTER', side = 'CLIENT'}, {modId = 'library', mandatory = true, versionRange = '[1.2,2)', ordering = 'AFTER', side = 'CLIENT'}, {modId = 'minecraft', mandatory = true, versionRange = '[1.20.1]', ordering = 'NONE', side = 'CLIENT'}]
                dependencies.second = [ # it doesn't need ] more
                    {modId = 'minecraft', mandatory = true, versionRange = '[1.20.1]', ordering = 'NONE', side = 'BOTH'}
                ]
                mixins = [{config = 'inline.mixins.json'}]
                """;

        try (ZipOutputStream output = new ZipOutputStream(Files.newOutputStream(jarPath))) {
            output.putNextEntry(new ZipEntry("META-INF/mods.toml"));
            output.write(modsToml.getBytes(StandardCharsets.UTF_8));
            output.closeEntry();
        }

        LegacyJar inspected;
        try (ZipFile zip = new ZipFile(jarPath.toFile())) {
            inspected = LegacyJarInspector.inspectForge1201(zip, jarPath);
        }

        assertNotNull(inspected);
        assertEquals(java.util.List.of("first", "second"), inspected.mods.stream().map(mod -> mod.legacyId).toList());
        assertEquals("1.0", inspected.mods.get(0).version);
        assertEquals("Second", inspected.mods.get(1).name);
        assertEquals("required-after-client:second;required-after-client:library@[1.2,2);required-none-client:minecraft@[1.20.1]", inspected.mods.get(0).dependencies);
        assertEquals("required-none:minecraft@[1.20.1]", inspected.mods.get(1).dependencies);
    }

    /** A malformed Minecraft range without brackets that names 1.20.1 ("1.19,1.20.1,"): Forge accepted it, the jar is a 1.20.1 mod. */
    @Test
    void bareCommaListNaming1201IsA1201Jar() {
        int[] v1201 = {1, 20, 1};
        assertTrue(LegacyJarInspector.rangeContains("1.19,1.20.1,", v1201));
        assertTrue(LegacyJarInspector.rangeContains("1.20.1", v1201));
        assertTrue(LegacyJarInspector.rangeContains("[1.20,1.21)", v1201));
        org.junit.jupiter.api.Assertions.assertFalse(LegacyJarInspector.rangeContains("1.19,1.19.2", v1201));
        org.junit.jupiter.api.Assertions.assertFalse(LegacyJarInspector.rangeContains("[1.19,1.20)", v1201));
    }

    // --- multi-loader jars: a neoforge.mods.toml without a Minecraft pin (C9) ---

    private static byte[] modClass(String name, String annotationDesc, String referencedInternalName) {
        var cw = new org.objectweb.asm.ClassWriter(0);
        cw.visit(org.objectweb.asm.Opcodes.V17, org.objectweb.asm.Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        cw.visitAnnotation(annotationDesc, true).visitEnd();
        var mv = cw.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_STATIC, "x", "()V", null, null);
        mv.visitCode();
        mv.visitTypeInsn(org.objectweb.asm.Opcodes.NEW, referencedInternalName);
        mv.visitInsn(org.objectweb.asm.Opcodes.POP);
        mv.visitInsn(org.objectweb.asm.Opcodes.RETURN);
        mv.visitMaxs(1, 0);
        mv.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    private static Path jar(Path dir, String neoToml, byte[] cls) throws Exception {
        Path p = dir.resolve("multi.jar");
        try (ZipOutputStream o = new ZipOutputStream(Files.newOutputStream(p))) {
            o.putNextEntry(new ZipEntry("META-INF/mods.toml"));
            o.write(("modLoader=\"javafml\"\nloaderVersion=\"*\"\n[[mods]]\nmodId=\"multi\"\nversion=\"1\"\n"
                    + "[[dependencies.multi]]\nmodId=\"forge\"\nmandatory=true\nversionRange=\"*\"\nordering=\"NONE\"\nside=\"BOTH\"\n").getBytes(StandardCharsets.UTF_8));
            o.closeEntry();
            o.putNextEntry(new ZipEntry("META-INF/neoforge.mods.toml"));
            o.write(neoToml.getBytes(StandardCharsets.UTF_8));
            o.closeEntry();
            o.putNextEntry(new ZipEntry("multi/Entry.class"));
            o.write(cls);
            o.closeEntry();
        }
        return p;
    }

    private static final String NEO_UNPINNED = "modLoader=\"javafml\"\nloaderVersion=\"*\"\n[[mods]]\nmodId=\"multi\"\nversion=\"1\"\n"
            + "[[dependencies.multi]]\nmodId=\"neoforge\"\nmandatory=true\nversionRange=\"*\"\nordering=\"NONE\"\nside=\"BOTH\"\n";

    @Test
    void forgeBuildWithUnpinnedNeoForgeTomlIsTranslated(@TempDir Path dir) throws Exception {
        Path p = jar(dir, NEO_UNPINNED, modClass("multi/Entry", "Lnet/minecraftforge/fml/common/Mod;", "net/minecraftforge/fml/ModList"));
        LegacyJar j = LegacyJarInspector.inspect(p);
        assertNotNull(j);
        assertEquals(LegacyVersion.V1_20_1, j.version);
    }

    @Test
    void realNeoForgeJarWithLeftoverModsTomlIsNotTranslated(@TempDir Path dir) throws Exception {
        Path p = jar(dir, NEO_UNPINNED, modClass("multi/Entry", "Lnet/neoforged/fml/common/Mod;", "net/neoforged/fml/ModList"));
        assertEquals(null, LegacyJarInspector.inspect(p));
    }

    @Test
    void unpinnedJarWithoutAnyForgeEntryIsLeftAlone(@TempDir Path dir) throws Exception {
        Path p = jar(dir, NEO_UNPINNED, modClass("multi/Entry", "Ljava/lang/Deprecated;", "java/lang/Object"));
        assertEquals(null, LegacyJarInspector.inspect(p));
    }

    /** A 1.20.1 Forge jar that ships the metadata of its author's 1.20.6 NeoForge build beside its own (The Man From The Fog 1.4): the code decides. */
    @Test
    void forgeJarBesideMetadataOf1206IsHosted(@TempDir Path dir) throws Exception {
        String neo = "modLoader=\"javafml\"\nloaderVersion=\"[2,)\"\n[[mods]]\nmodId=\"multi\"\nversion=\"1\"\n"
                + "[[dependencies.multi]]\nmodId=\"minecraft\"\ntype=\"required\"\nversionRange=\"[1.20.6]\"\nordering=\"AFTER\"\nside=\"BOTH\"\n";
        LegacyJar hosted = LegacyJarInspector.inspect(twoBuilds(dir, toml("[47,)", "forge", "[47,)", "[1.20.1]"), neo, modClass("multi/Entry", "Lnet/minecraftforge/fml/common/Mod;", "net/minecraftforge/common/MinecraftForge")));
        assertNotNull(hosted);
        assertEquals(LegacyVersion.V1_20_1, hosted.version);
        // with a NeoForge entry class the code is the 1.20.6 NeoForge mod the file names
        LegacyJar neoForge = LegacyJarInspector.inspect(twoBuilds(dir, toml("[47,)", "forge", "[47,)", "[1.20.1]"), neo, modClass("multi/Entry", "Lnet/neoforged/fml/common/Mod;", "net/neoforged/neoforge/common/NeoForge")));
        assertEquals("1.20.6", neoForge.release);
    }

    // --- a Forge jar that packs the NeoForge metadata template unfilled (Neruina 2.1.2 for 1.18.2) ---

    private static final String NEO_TEMPLATE = "modLoader = \"javafml\"\nloaderVersion = \"${loader_version}\"\n[[mods]]\nmodId = \"multi\"\nversion = \"${version}\"\n"
            + "[[dependencies.multi]]\nmodId = \"minecraft\"\ntype = \"required\"\nversionRange = \"${minecraft_dependency}\"\nordering = \"NONE\"\nside = \"BOTH\"\n";

    private static Path templateJar(Path dir, byte[] cls) throws Exception {
        return twoBuilds(dir, toml("[40,)", "forge", "[40,)", "[1.18.2,)"), NEO_TEMPLATE, cls);
    }

    private static Path twoBuilds(Path dir, String forgeToml, String neoToml, byte[] cls) throws Exception {
        Path p = dir.resolve("template.jar");
        try (ZipOutputStream o = new ZipOutputStream(Files.newOutputStream(p))) {
            o.putNextEntry(new ZipEntry("META-INF/mods.toml"));
            o.write(forgeToml.replace("ranges", "multi").getBytes(StandardCharsets.UTF_8));
            o.closeEntry();
            o.putNextEntry(new ZipEntry("META-INF/neoforge.mods.toml"));
            o.write(neoToml.getBytes(StandardCharsets.UTF_8));
            o.closeEntry();
            o.putNextEntry(new ZipEntry("multi/Entry.class"));
            o.write(cls);
            o.closeEntry();
        }
        return p;
    }

    @Test
    void anUnfilledNeoForgeTemplateLeavesTheForgeMetadataInCharge(@TempDir Path dir) throws Exception {
        Path p = templateJar(dir, modClass("multi/Entry", "Lnet/minecraftforge/fml/common/Mod;", "net/minecraft/network/chat/TextComponent"));
        LegacyJar j = LegacyJarInspector.inspect(p);
        assertNotNull(j, "a Forge 1.18.2 jar, not a native one");
        assertEquals(LegacyVersion.V1_18_2, j.sourceVersion);
    }

    @Test
    void anUnfilledTemplateNextToNeoForgeCodeStaysNative(@TempDir Path dir) throws Exception {
        Path p = templateJar(dir, modClass("multi/Entry", "Lnet/neoforged/fml/common/Mod;", "net/neoforged/fml/ModList"));
        assertEquals(null, LegacyJarInspector.inspect(p));
    }

    // --- minecraft ranges that name no version ("*", or no Maven range at all) ---

    private static Path tomlJar(Path dir, String toml) throws Exception {
        Path p = dir.resolve("ranges.jar");
        try (ZipOutputStream o = new ZipOutputStream(Files.newOutputStream(p))) {
            o.putNextEntry(new ZipEntry("META-INF/mods.toml"));
            o.write(toml.getBytes(StandardCharsets.UTF_8));
            o.closeEntry();
            o.putNextEntry(new ZipEntry("ranges/Entry.class"));
            o.write(modClass("ranges/Entry", "Lnet/minecraftforge/fml/common/Mod;", "net/minecraftforge/fml/ModList"));
            o.closeEntry();
        }
        return p;
    }

    private static String toml(String loaderVersion, String platformId, String platformRange, String minecraftRange) {
        return "modLoader=\"javafml\"\nloaderVersion=\"" + loaderVersion + "\"\n[[mods]] #mandatory\nmodId=\"ranges\" #mandatory\nversion=\"1\"\n"
                + "[[dependencies.ranges]]\nmodId=\"" + platformId + "\"\nmandatory=true\nversionRange=\"" + platformRange + "\"\nordering=\"NONE\"\nside=\"BOTH\"\n"
                + "[[dependencies.ranges]]\nmodId=\"minecraft\"\nmandatory=true\nversionRange=\"" + minecraftRange + "\"\nordering=\"NONE\"\nside=\"BOTH\"\n";
    }

    private static LegacyJar inspectToml(Path dir, String toml) throws Exception {
        Path p = tomlJar(dir, toml);
        try (ZipFile zip = new ZipFile(p.toFile())) {
            return LegacyJarInspector.inspectForge1201(zip, p);
        }
    }

    @Test
    void anyMinecraftVersionLeavesTheDecisionToTheForgeRange(@TempDir Path dir) throws Exception {
        LegacyJar j = inspectToml(dir, toml("[38,)", "forge", "*", "*"));
        assertNotNull(j);
        assertEquals(LegacyVersion.V1_20_1, j.version);
    }

    @Test
    void malformedMinecraftRangeLeavesTheDecisionToTheForgeRange(@TempDir Path dir) throws Exception {
        LegacyJar j = inspectToml(dir, toml("[45, 48,)", "forge", "[45, 48,)", "1.19,1.20.1,"));
        assertNotNull(j);
        assertEquals(LegacyVersion.V1_20_1, j.version);
    }

    @Test
    void neoForge20ModsTomlWithAnyMinecraftVersionGoesByItsNeoForgeBound(@TempDir Path dir) throws Exception {
        assertEquals("1.20.4", inspectToml(dir, toml("[2,)", "neoforge", "[20.4,)", "*")).release);
    }

    @Test
    void declaredOtherMinecraftVersionStillRefuses(@TempDir Path dir) throws Exception {
        // 1.16.5 is a source version of its own too (Mc1165Jars): refused only with its switch off
        System.setProperty(LoaderFlags.MC1165.property(), "false");
        try {
            assertEquals(null, inspectToml(java.nio.file.Files.createDirectories(dir.resolve("a")), toml("[36,)", "forge", "[36,)", "[1.16.5,1.17)")));
        } finally {
            System.clearProperty(LoaderFlags.MC1165.property());
        }
        assertEquals(LegacyVersion.V1_16_5, inspectToml(java.nio.file.Files.createDirectories(dir.resolve("a2")), toml("[36,)", "forge", "[36,)", "[1.16.5,1.17)")).sourceVersion);
        // 1.18.2 is a source version of its own (Mc1182Jars); with its switch off such a jar is refused as before
        System.setProperty(LoaderFlags.MC1182.property(), "false");
        try {
            assertEquals(null, inspectToml(java.nio.file.Files.createDirectories(dir.resolve("b")), toml("[40,)", "forge", "[40,)", "[1.18.2,1.19)")));
        } finally {
            System.clearProperty(LoaderFlags.MC1182.property());
        }
        assertEquals(LegacyVersion.V1_18_2, inspectToml(java.nio.file.Files.createDirectories(dir.resolve("c")), toml("[40,)", "forge", "[40,)", "[1.18.2,1.19)")).sourceVersion);
    }

    @Test
    void namesNoVersionRecognisesWildcardsAndMalformedRanges() {
        assertTrue(LegacyJarInspector.namesNoVersion("*"));
        assertTrue(LegacyJarInspector.namesNoVersion(""));
        assertTrue(LegacyJarInspector.namesNoVersion("1.19,1.20.1,"));
        assertTrue(LegacyJarInspector.namesNoVersion("${minecraft_version_range}"));
        assertEquals(false, LegacyJarInspector.namesNoVersion("[1.20.1,1.21)"));
        assertEquals(false, LegacyJarInspector.namesNoVersion("1.20.1"));
    }

    @Test
    void readsNeoForgesFormOfARequiredDependency(@TempDir Path tempDir) throws Exception {
        Path jarPath = tempDir.resolve("typed.jar");
        String modsToml = """
                modLoader="javafml"
                loaderVersion="[2,)"
                license="MIT"

                [[mods]]
                modId="typed"
                version="1.0"

                [[dependencies.typed]]
                modId="minecraft"
                type="required"
                versionRange="[1.20.4,1.21)"

                [[dependencies.typed]]
                modId="library"
                type="required"
                ordering="AFTER"

                [[dependencies.typed]]
                modId="extra"
                type="optional"
                """;
        try (ZipOutputStream output = new ZipOutputStream(Files.newOutputStream(jarPath))) {
            output.putNextEntry(new ZipEntry("META-INF/mods.toml"));
            output.write(modsToml.getBytes(StandardCharsets.UTF_8));
            output.closeEntry();
        }

        LegacyJar inspected;
        try (ZipFile zip = new ZipFile(jarPath.toFile())) {
            inspected = LegacyJarInspector.inspectForge1201(zip, jarPath);
        }

        assertNotNull(inspected);
        List<LegacyModDecl.Dependency> deps = inspected.mods.get(0).parsedDependencies();
        assertTrue(deps.contains(new LegacyModDecl.Dependency("library", true, "AFTER", null)), deps.toString());
        assertTrue(deps.stream().anyMatch(d -> d.equals(new LegacyModDecl.Dependency("extra", false, "NONE", null))), deps.toString());
    }
}
