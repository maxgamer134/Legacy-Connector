package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Recognition of Forge 1.18.2 jars ({@link Mc1182Jars}): source version 1.18.2, hosted as 1.20.1 after forward stages B and C. */
class Mc1182JarsTest {
    @TempDir
    Path dir;

    @AfterEach
    void clearSwitch() {
        System.clearProperty(LoaderFlags.MC1182.property());
    }

    private static String toml(String loaderVersion, String forgeRange, String mcRange) {
        StringBuilder sb = new StringBuilder();
        sb.append("modLoader=\"javafml\"\n");
        if (loaderVersion != null) sb.append("loaderVersion=\"").append(loaderVersion).append("\"\n");
        sb.append("license=\"MIT\"\n[[mods]]\nmodId=\"examplemod\"\nversion=\"1.0\"\ndisplayName=\"Example\"\n");
        if (forgeRange != null) sb.append("[[dependencies.examplemod]]\nmodId=\"forge\"\nmandatory=true\nversionRange=\"").append(forgeRange).append("\"\n");
        if (mcRange != null) sb.append("[[dependencies.examplemod]]\nmodId=\"minecraft\"\nmandatory=true\nversionRange=\"").append(mcRange).append("\"\n");
        return sb.toString();
    }

    private Path jar(String name, String toml, String classRef) throws IOException {
        Path p = dir.resolve(name);
        Files.createDirectories(p.getParent());
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(p))) {
            out.putNextEntry(new ZipEntry("META-INF/mods.toml"));
            out.write(toml.getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
            out.putNextEntry(new ZipEntry("example/Example.class"));
            // not a real class: the inspector only looks for names in the bytes (constant pool)
            out.write(("Êþº¾ " + (classRef == null ? "net/minecraft/world/item/Item" : classRef)).getBytes(StandardCharsets.ISO_8859_1));
            out.closeEntry();
        }
        return p;
    }

    private static LegacyJar inspect(Path p) throws IOException {
        try (ZipFile zip = new ZipFile(p.toFile())) {
            return LegacyJarInspector.inspectForge1201(zip, p);
        }
    }

    @Test
    void minecraftRangeOf1182IsA1182Jar() throws IOException {
        LegacyJar j = inspect(jar("a.jar", toml("[40,)", "[40,)", "[1.18.2,1.19)"), null));
        assertNotNull(j);
        assertEquals(LegacyVersion.V1_20_1, j.version);
        assertEquals(LegacyVersion.V1_18_2, j.sourceVersion);
        assertTrue(j.versionEvidence.startsWith("Minecraft 1.18.2, mods.toml depends on minecraft [1.18.2,1.19)"), j.versionEvidence);
        assertEquals(LegacyVersion.V1_18_2, inspect(jar("b.jar", toml("[40,)", null, "[1.18.2]"), null)).sourceVersion);
        assertEquals(LegacyVersion.V1_18_2, inspect(jar("c.jar", toml("[39,)", null, "[1.18,1.19)"), null)).sourceVersion);
    }

    /**
     * A small mod with a template's metadata (only loaderVersion [36,): no forge or minecraft dependency) and one SRG id 1.19 dropped among ids all in 1.18.2's table
     * (the SRG ids of XNetGases 3.0.1): built against 1.18.2. An id 1.18.2's table lacks (a 1.19.2 one) takes that evidence away.
     */
    @Test
    void oneSrgIdOnly1182HasAmongIdsAll1182IsEnough() throws IOException {
        String ids = "f_41583_ m_128344_ m_128365_ m_128379_ m_128405_ m_128441_ m_128445_ m_128451_ m_128469_ m_128471_ m_142300_ m_150930_ "
                + "m_41619_ m_41656_ m_41712_ m_41739_ m_5456_ m_7702_ net/minecraft/world/item/ItemStack";   // Mojang names: not a 1.16 jar
        LegacyJar j = inspect(jar("gases.jar", toml("[36,)", null, null), ids));
        assertEquals(LegacyVersion.V1_18_2, j.sourceVersion, j.versionEvidence);
        assertTrue(j.versionEvidence.contains("m_142300_"), j.versionEvidence);
        assertNotNull(j);
        LegacyJar mixed = inspect(jar("mixed.jar", toml("[36,)", null, null), ids + " m_108943_"));
        assertTrue(mixed == null || mixed.sourceVersion != LegacyVersion.V1_18_2, mixed == null ? "" : mixed.versionEvidence);
    }

    @Test
    void preservesExact118SourcePatchWhenDeclared() throws IOException {
        assertEquals("1.18.1", Mc1182Jars.sourceVersionDetail("[1.18.1,1.18.2)"));
        assertEquals("1.18.2", Mc1182Jars.sourceVersionDetail("[1.18.2,1.19)"));
        assertNull(Mc1182Jars.sourceVersionDetail("(1.18.1,1.19)"));
        assertNull(Mc1182Jars.sourceVersionDetail("[1.18.20,1.19)"));
        LegacyJar j = inspect(jar("early.jar", toml("[39,)", null, "[1.18.1,1.18.2)"), null));
        assertEquals("1.18.1", j.sourceVersionDetail);
        var provenance = com.google.gson.JsonParser.parseString(new String(Provenance.json(j, "test", 1), StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals("1.18.1", provenance.get("sourceVersionDetail").getAsString());
        assertFalse(provenance.has("modLoader"), "a Forge jar");
    }

    @Test
    void dependencyCommentsDoNotHideSourceVersion() throws IOException {
        String text = toml("[39,)", null, "[1.18,1.18.2)")
                .replace("modId=\"minecraft\"", "modId=\"minecraft\" # dependency")
                .replace("versionRange=\"[1.18,1.18.2)\"", "versionRange=\"[1.18,1.18.2)\" # range");
        assertEquals("1.18.0", inspect(jar("comments.jar", text, null)).sourceVersionDetail);
    }

    @Test
    void forge40WithoutMinecraftRangeIsA1182Jar() throws IOException {
        LegacyJar j = inspect(jar("d.jar", toml("[40,)", null, null), null));
        assertEquals(LegacyVersion.V1_18_2, j.sourceVersion);
        assertTrue(j.versionEvidence.contains("Forge 40"), j.versionEvidence);
        // a jar on Forge 40 whose classes use 1.19 API (RandomSource) is not a 1.18 jar
        assertTrue(inspect(jar("d2.jar", toml("[40,)", null, null), "net/minecraft/util/RandomSource")).sourceVersion != LegacyVersion.V1_18_2);
    }

    @Test
    void newerJarsAreNot1182Jars() throws IOException {
        assertEquals(LegacyVersion.V1_19_2, inspect(jar("e.jar", toml("[43,)", "[43,)", "[1.19.2,1.20)"), null)).sourceVersion);
        assertNull(inspect(jar("f.jar", toml("[47,)", "[47,)", "[1.20.1,1.21)"), null)).sourceVersion);
        // metadata copied from a 1.19 branch (Do a Barrel Roll 2.5.3+1.18.2): the 1.18-only classes outweigh it, unless 1.19+ API is used beside them
        LegacyJar copied = inspect(jar("copied.jar", toml("[40,)", "[42.1.0,)", "[1.19,)"), "net/minecraft/network/chat/TranslatableComponent net/minecraft/world/item/Item"));
        assertEquals(LegacyVersion.V1_18_2, copied.sourceVersion);
        assertTrue(copied.versionEvidence.contains("whatever mods.toml declares"), copied.versionEvidence);
        assertTrue(inspect(jar("copied2.jar", toml("[40,)", "[42.1.0,)", "[1.19,)"), "net/minecraft/network/chat/TranslatableComponent net/minecraft/util/RandomSource"))
                .sourceVersion != LegacyVersion.V1_18_2);
        // a range over 1.18 and later versions with a Forge 41+ bound is left to the later detectors
        assertTrue(inspect(jar("g.jar", toml("[43,)", null, "[1.18.2,)"), null)).sourceVersion != LegacyVersion.V1_18_2);
    }

    @Test
    void anOpenRangeFrom118WithATemplateForgeBoundIsA1182Jar() throws IOException {
        // FindMe 3.0.6: minecraft [1.18,), loaderVersion and forge [37,) (the 1.17 template's bound), no 1.18-only class or SRG id
        LegacyJar j = inspect(jar("open.jar", toml("[37,)", "[37,)", "[1.18,)"), null));
        assertEquals(LegacyVersion.V1_18_2, j.sourceVersion);
        assertEquals("1.18.0", j.sourceVersionDetail);
        assertTrue(j.versionEvidence.contains("[1.18,)"), j.versionEvidence);
        // the same range on a jar whose classes use 1.19+ API is not a 1.18 jar
        assertTrue(inspect(jar("open2.jar", toml("[37,)", "[37,)", "[1.18,)"), "net/minecraft/util/RandomSource")).sourceVersion != LegacyVersion.V1_18_2);
        // a multi-version jar's closed range over later versions stays with the later rules
        assertTrue(inspect(jar("multi.jar", toml("[37,)", null, "[1.18,1.21)"), null)).sourceVersion != LegacyVersion.V1_18_2);
        // a range open from 1.17 stays a 1.17.1 jar (its own lower bound)
        // a range open from 1.17 stays a 1.17.1 jar (its own lower bound)
        assertEquals(LegacyVersion.V1_17_1, inspect(jar("from117.jar", toml("[37,)", null, "[1.17,)"), null)).sourceVersion);
    }

    @Test
    void classEvidenceNeedsAMojangNamedJar() throws IOException {
        // no Forge bound, a range over every version: the classes speak
        LegacyJar j = inspect(jar("h.jar", toml("[1,)", null, null), "net/minecraft/network/chat/TextComponent net/minecraft/world/item/Item"));
        assertEquals(LegacyVersion.V1_18_2, j.sourceVersion);
        assertTrue(j.versionEvidence.contains("net.minecraft.network.chat.TextComponent"), j.versionEvidence);
        // a paintings mod that declares no version names only the painting class 1.19 removed
        assertEquals(LegacyVersion.V1_18_2, inspect(jar("motive.jar", toml("[28,)", null, null), "net/minecraft/world/entity/decoration/Motive")).sourceVersion);
        // the Forge event.world package alone (shared with 1.16.5's MCP-named jars) is no evidence
        assertTrue(inspect(jar("i.jar", toml("[1,)", null, null), "net/minecraftforge/event/world/BlockEvent")).sourceVersion != LegacyVersion.V1_18_2);
        // a 1.19+ marker beside it wins
        assertTrue(inspect(jar("k.jar", toml("[1,)", null, null), "net/minecraft/network/chat/TextComponent net/minecraft/network/chat/contents/LiteralContents"))
                .sourceVersion != LegacyVersion.V1_18_2);
    }

    @Test
    void switchOffLeavesTheJarToTheOtherRules() throws IOException {
        System.setProperty(LoaderFlags.MC1182.property(), "false");
        LegacyJar j = inspect(jar("l.jar", toml("[40,)", "[40,)", null), null));
        assertTrue(j == null || j.sourceVersion != LegacyVersion.V1_18_2);
    }

    @Test
    void folderSpeaksWhenNothingIsDeclared() throws IOException {
        String bare = "modLoader=\"javafml\"\nlicense=\"MIT\"\n[[mods]]\nmodId=\"examplemod\"\nversion=\"1.0\"\n";
        assertEquals(LegacyVersion.V1_18_2, inspect(jar("1.18.2/m.jar", bare, null)).sourceVersion);
    }

    @Test
    void versionIsASourceVersionHostedBy1201() {
        assertEquals(LegacyVersion.V1_20_1, LegacyVersion.V1_18_2.forward());
        assertEquals(LegacyVersion.V1_20_1, LegacyVersion.V1_18_2.family());
        assertEquals("legacyconnector/v1_20_1/", LegacyVersion.V1_18_2.linkPrefix());
    }
}
