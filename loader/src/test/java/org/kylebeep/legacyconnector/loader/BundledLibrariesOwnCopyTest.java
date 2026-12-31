package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A legacy jar that carries a few classes of a bundled library's packages itself (a mod that shades part of netty's HTTP codec) keeps those packages: the
 * layer's copy leaves them out (one package in two modules stops the game at module resolution) and still serves the rest. A jar that only references
 * the packages needs the layer's copy whole.
 */
class BundledLibrariesOwnCopyTest {
    @TempDir Path dir;

    private Path jar(String name, String entry, String referenced) throws Exception {
        Path p = dir.resolve(name);
        try (OutputStream out = Files.newOutputStream(p); ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry(entry));
            zip.write(("Êþ" + referenced).getBytes(StandardCharsets.ISO_8859_1));
            zip.closeEntry();
        }
        return p;
    }

    @Test
    void aJarThatCarriesTheHttpCodecPackagesProvidesThem() throws Exception {
        Set<String> carries = BundledLibraries.scanUsage(jar("shades.jar", "io/netty/handler/codec/http/HttpHeaders.class", "io/netty/handler/codec/http/HttpHeaders"));
        assertTrue(carries.contains(BundledLibraries.OWN + "nettyhttp:io/netty/handler/codec/http"), carries.toString());

        Set<String> uses = BundledLibraries.scanUsage(jar("uses.jar", "mod/Computer.class", "io/netty/handler/codec/http/HttpHeaders"));
        assertTrue(uses.contains("nettyhttp"), uses.toString());
        assertFalse(uses.stream().anyMatch(u -> u.startsWith(BundledLibraries.OWN)), uses.toString());
    }

    @Test
    void theBundledCopyLeavesOutOnlyTheCarriedPackages() throws Exception {
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (String n : new String[] {"io/netty/handler/codec/http/A.class", "io/netty/handler/codec/http/cors/B.class", "META-INF/MANIFEST.MF"}) {
                zip.putNextEntry(new ZipEntry(n));
                zip.write(n.equals("META-INF/MANIFEST.MF") ? "Manifest-Version: 1.0\n".getBytes(StandardCharsets.US_ASCII) : new byte[] {1});
                zip.closeEntry();
            }
        }
        Path out = dir.resolve("lib.jar");
        BundledLibraries.writeLibrary(bytes.toByteArray(), out, Set.of("io/netty/handler/codec/http"));
        try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(out.toFile())) {
            assertTrue(z.getEntry("io/netty/handler/codec/http/A.class") == null, "carried package left out");
            assertTrue(z.getEntry("io/netty/handler/codec/http/cors/B.class") != null, "the rest stays");
        }
    }

    @Test
    void theCarriedCopysVersionIsReadWhenTheJarKeptIt() throws Exception {
        Path kept = dir.resolve("kept.jar");
        try (OutputStream out = Files.newOutputStream(kept); ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("META-INF/io.netty.versions.properties"));
            zip.write("netty-codec-http.version=4.1.82.Final\nnetty-common.version=4.1.82.Final\n".getBytes(StandardCharsets.US_ASCII));
            zip.closeEntry();
        }
        org.junit.jupiter.api.Assertions.assertEquals("version 4.1.82.Final", BundledLibraries.carriedVersion(kept, BundledLibraries.group("nettyhttp")));
        Path minimised = jar("min.jar", "io/netty/handler/codec/http/HttpHeaders.class", "x");
        assertTrue(BundledLibraries.carriedVersion(minimised, BundledLibraries.group("nettyhttp")).startsWith("(version unknown"));
    }

    /** OpenComputers adds one class to com.typesafe.config.impl: translation takes it out of the mod's jar, so the bundled copy stays whole and takes it in. */
    @Test
    void aFewClassesAddedToALibraryJoinTheBundledCopy() throws Exception {
        String hook = "com/typesafe/config/impl/OpenComputersConfigCommentManipulationHook.class";
        Path mod = jar("adds.jar", hook, "com/typesafe/config/ConfigValue");
        Set<String> usage = BundledLibraries.scanUsage(mod);
        assertTrue(usage.contains(BundledLibraries.ADDS + "config") && usage.contains("config"), usage.toString());
        assertFalse(usage.stream().anyMatch(u -> u.startsWith(BundledLibraries.OWN)), "the jar does not provide the package: " + usage);

        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("com/typesafe/config/impl/Parseable.class"));
            zip.write(1);
            zip.closeEntry();
        }
        var added = BundledLibraries.additions(bytes.toByteArray(), BundledLibraries.group("config"), java.util.List.of(mod));
        org.junit.jupiter.api.Assertions.assertEquals(Set.of(hook), added.keySet());
        Path out = dir.resolve("with.jar");
        BundledLibraries.writeLibrary(bytes.toByteArray(), out, Set.of(), added);
        try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(out.toFile())) {
            assertTrue(z.getEntry("com/typesafe/config/impl/Parseable.class") != null && z.getEntry(hook) != null);
        }
        var none = BundledLibraries.additions(java.nio.file.Files.readAllBytes(out), BundledLibraries.group("config"), java.util.List.of(mod));
        assertTrue(none.isEmpty(), "a class the library has itself stays the library's");
    }

    /** A full copy of the library stays in the mod's jar and serves everyone. */
    @Test
    void aFullCopyStaysTheJarsOwn() throws Exception {
        Path p = dir.resolve("full.jar");
        try (OutputStream out = Files.newOutputStream(p); ZipOutputStream zip = new ZipOutputStream(out)) {
            for (int i = 0; i < 20; i++) {
                zip.putNextEntry(new ZipEntry("com/typesafe/config/C" + i + ".class"));
                zip.write(1);
                zip.closeEntry();
            }
        }
        Set<String> usage = BundledLibraries.scanUsage(p);
        assertTrue(usage.contains(BundledLibraries.OWN + "config:com/typesafe/config"), usage.toString());
        assertFalse(usage.contains(BundledLibraries.ADDS + "config"), usage.toString());
    }

    /** Mods that read their XML with JAXB get it; the two JAXB helpers the layer replaces do not bring the whole library in. */
    @Test
    void jaxbIsForTheModsThatBindXml() throws Exception {
        assertTrue(BundledLibraries.scanUsage(jar("loot.jar", "mod/Loot.class", "javax/xml/bind/JAXBContext")).contains("jaxb"));
        assertTrue(BundledLibraries.scanUsage(jar("group.jar", "mod/Group.class", "Ljavax/xml/bind/annotation/XmlRootElement;")).contains("jaxb"));
        assertFalse(BundledLibraries.scanUsage(jar("hex.jar", "mod/Hex.class", "javax/xml/bind/DatatypeConverter")).contains("jaxb"));
        assertFalse(BundledLibraries.scanUsage(jar("adapter.jar", "mod/Hash.class", "javax/xml/bind/annotation/adapters/HexBinaryAdapter")).contains("jaxb"));
        Set<String> carries = BundledLibraries.scanUsage(jar("shades-jaxb.jar", "com/sun/xml/bind/v2/ContextFactory.class", "com/sun/xml/bind/v2/ContextFactory"));
        assertTrue(carries.contains(BundledLibraries.OWN + "jaxb:com/sun/xml/bind/v2"), carries.toString());
    }

    /** dom4j's own bridge to JAXB, which nothing in the mods that pack dom4j reaches. */
    @Test
    void dom4jAloneNeedsNoJaxb() throws Exception {
        assertFalse(BundledLibraries.scanUsage(jar("dom4j.jar", "mod/libs/dom4j/jaxb/JAXBReader.class", "javax/xml/bind/JAXBContext")).contains("jaxb"));
    }

    /** A native mod that brings JAXB's API: two modules with one package stop the game, so ours stays out, and what the native mod lacks is given. */
    @Test
    void aNativeModsPartIsUsed() throws Exception {
        Path mods = java.nio.file.Files.createDirectories(dir.resolve("native-mods"));
        java.nio.file.Files.copy(jar("native.jar", "javax/xml/bind/JAXBContext.class", "x"), mods.resolve("native.jar"));
        var others = BundledLibraries.scanProviders(java.util.List.of(mods), Set.of()).keySet();
        assertTrue(others.contains("javax/xml/bind"), others.toString());
        var files = new java.util.LinkedHashMap<String, Set<String>>();
        files.put("api.jar", Set.of("javax/xml/bind", "javax/xml/bind/util"));
        files.put("runtime.jar", Set.of("com/sun/xml/bind/v2"));
        org.junit.jupiter.api.Assertions.assertEquals(java.util.List.of("runtime.jar"), BundledLibraries.without(files, others));
        org.junit.jupiter.api.Assertions.assertEquals(java.util.List.of("api.jar", "runtime.jar"), BundledLibraries.without(files, Set.of()));
    }

    @Test
    void aModuleDeclarationIsLeftOutOnRequest() throws Exception {
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (String n : new String[] {"module-info.class", "javax/xml/bind/JAXBContext.class"}) {
                zip.putNextEntry(new ZipEntry(n));
                zip.write(1);
                zip.closeEntry();
            }
        }
        for (boolean drop : new boolean[] {true, false}) {
            Path out = dir.resolve("module-" + drop + ".jar");
            BundledLibraries.writeLibrary(bytes.toByteArray(), out, drop ? Set.of(BundledLibraries.MODULE_INFO) : Set.of());
            try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(out.toFile())) {
                assertTrue(z.getEntry("module-info.class") == null == drop);
                assertTrue(z.getEntry("javax/xml/bind/JAXBContext.class") != null);
            }
        }
    }
}
