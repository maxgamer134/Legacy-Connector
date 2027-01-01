package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Forge-era language providers (FMLModType LANGPROVIDER, alone or nested) are kept away from NeoForge 1.21.1, which stops the launch on them. */
class ForgeLanguageProvidersTest {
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

    private static String manifest(String type) {
        return "Manifest-Version: 1.0\r\nFMLModType: " + type + "\r\n\r\n";
    }

    private static String nested(String type) throws Exception {
        return new String(zip("META-INF/MANIFEST.MF", manifest(type)), StandardCharsets.ISO_8859_1);
    }

    private Path write(String name, byte[] data) throws Exception {
        Path p = dir.resolve(name);
        Files.write(p, data);
        return p;
    }

    @Test
    void languageProviderJarIsTaken() throws Exception {
        Path p = write("provider.jar", zip("META-INF/MANIFEST.MF", manifest("LANGPROVIDER"),
                "META-INF/services/net.minecraftforge.forgespi.language.IModLanguageProvider", "a.Provider\n"));
        assertTrue(ForgeLanguageProviders.isProvider(p));
    }

    @Test
    void libraryNestingALanguageProviderIsTaken() throws Exception {
        Path p = write("all.jar", zip("META-INF/MANIFEST.MF", manifest("LIBRARY"),
                "META-INF/jarjar/lang.jar", nested("LANGPROVIDER"), "META-INF/jarjar/lib.jar", nested("GAMELIBRARY")));
        assertTrue(ForgeLanguageProviders.isProvider(p));
    }

    @Test
    void nestedJarsAreReadWithinTheArchiveBudget() throws Exception {
        byte[] jar = zip("META-INF/jarjar/big.jar", "x".repeat(100_000), "META-INF/jarjar/lang.jar", nested("LANGPROVIDER"));
        assertTrue(ForgeLanguageProviders.nestedLanguageProvider(jar, 1, new ArchiveBudget(200_000, 200_000)));
        assertFalse(ForgeLanguageProviders.nestedLanguageProvider(jar, 1, new ArchiveBudget(50_000, 200_000)));
        assertFalse(ForgeLanguageProviders.nestedLanguageProvider(jar, 1, new ArchiveBudget(200_000, 100_000)), "all levels count together");
        assertThrows(ArchiveBudget.LimitException.class, () -> Forge1201Holdbacks.nested(jar, new java.util.HashSet<>(), 1, new ArchiveBudget(50_000, 200_000)));
    }

    private static String provider(String service, String cls) throws Exception {
        return new String(zip("META-INF/MANIFEST.MF", manifest("LANGPROVIDER"), "META-INF/services/" + service, cls + "\n"), StandardCharsets.ISO_8859_1);
    }

    /** The layout of the real pairs: the old build and the 1.21.1 one, each a library around the provider, with other class names in one package. */
    @Test
    void theInstalledBuildFor1211IsKnownByItsPackage() throws Exception {
        String forge = "net.minecraftforge.forgespi.language.IModLanguageProvider", neo = "net.neoforged.neoforgespi.language.IModLanguageLoader";
        Path old = write("lang-4.jar", zip("META-INF/MANIFEST.MF", manifest("LIBRARY"), "META-INF/jarjar/l.jar", provider(forge, "some.lang.OldProvider")));
        Path same = write("lang-5.jar", zip("META-INF/MANIFEST.MF", manifest("LIBRARY"), "META-INF/jarjar/l.jar", provider(neo, "some.lang.neoforge.Loader")));
        Path other = write("other.jar", zip("META-INF/MANIFEST.MF", manifest("LIBRARY"), "META-INF/jarjar/l.jar", provider(neo, "another.Loader")));
        assertTrue(ForgeLanguageProviders.nativeBuildInstalled(old, Forge1201Holdbacks.languageTokens(java.util.List.of(old, other, same))));
        assertFalse(ForgeLanguageProviders.nativeBuildInstalled(old, Forge1201Holdbacks.languageTokens(java.util.List.of(old, other))));
        assertTrue(RefusedFiles.providerLine("lang-4.jar", false).contains("Install its"));
        assertFalse(RefusedFiles.providerLine("lang-4.jar", true).contains("Install its"));
    }

    @Test
    void plainLibraryIsLeftAlone() throws Exception {
        Path p = write("lib.jar", zip("META-INF/MANIFEST.MF", manifest("LIBRARY"), "META-INF/jarjar/lib.jar", nested("GAMELIBRARY")));
        assertFalse(ForgeLanguageProviders.isProvider(p));
    }

    @Test
    void nativeNeoForgeJarIsLeftAlone() throws Exception {
        Path p = write("native.jar", zip("META-INF/neoforge.mods.toml", "modLoader=\"javafml\"\n", "META-INF/jarjar/lang.jar", nested("LANGPROVIDER")));
        assertFalse(ForgeLanguageProviders.isProvider(p));
    }

    private byte[] modCarrying(String modLoader, String cls) throws Exception {
        String all = new String(zip("META-INF/MANIFEST.MF", manifest("LIBRARY"), "META-INF/jarjar/lang.jar",
                provider("net.minecraftforge.forgespi.language.IModLanguageProvider", cls)), StandardCharsets.ISO_8859_1);
        return zip("META-INF/mods.toml", "modLoader=\"" + modLoader + "\"\n[[mods]]\nmodId=\"carrier\"\n", "META-INF/jarjar/all.jar", all);
    }

    @Test
    void anOrdinaryModCarryingAKnownLanguageIsLoaded() throws Exception {
        Path p = write("carrier.jar", modCarrying("javafml", "thedarkcolour.kotlinforforge.KotlinLanguageProvider"));
        assertFalse(ForgeLanguageProviders.isProvider(p));
        assertEquals(java.util.Set.of("kotlinforforge"), ForgeLanguageProviders.carriedLanguages(p));
    }

    @Test
    void aModCarryingAnotherKindOfProviderStaysOut() throws Exception {
        Path p = write("platform.jar", modCarrying("javafml", "some.platform.LoaderProvider"));
        assertTrue(ForgeLanguageProviders.isProvider(p));
    }

    @Test
    void theCarriedLanguageIsWhatIsNamedMissing() throws Exception {
        LegacyJar mod = new LegacyJar(write("carrier.jar", modCarrying("javafml", "thedarkcolour.kotlinforforge.KotlinLanguageProvider")));
        mod.version = LegacyVersion.V1_20_1;
        LegacyModDecl decl = new LegacyModDecl();
        decl.legacyId = "carrier";
        decl.name = "Carrier";
        decl.version = "1";
        mod.mods.add(decl);
        var missing = Forge1201Holdbacks.missingLanguageDetails(java.util.List.of(mod), java.util.List.of());
        assertEquals("kotlinforforge", missing.get(mod).depId());
        Path installed = write("lang-5.jar", zip("META-INF/MANIFEST.MF", manifest("LIBRARY"), "META-INF/jarjar/l.jar",
                provider("net.neoforged.neoforgespi.language.IModLanguageLoader", "thedarkcolour.kotlinforforge.neoforge.KotlinModLoader")));
        assertTrue(Forge1201Holdbacks.missingLanguageDetails(java.util.List.of(mod), java.util.List.of(installed)).isEmpty());
    }

    /** A pack's start asks about every Java mod several times: its jar is read once. */
    @Test
    void aJarIsReadOnce() throws Exception {
        Path p = write("once.jar", zip("META-INF/mods.toml", "modLoader=\"javafml\"\n", "META-INF/jarjar/lib.jar", nested("GAMELIBRARY")));
        int before = ForgeLanguageProviders.READS.get();
        assertFalse(ForgeLanguageProviders.isProvider(p));
        assertEquals(java.util.Set.of(), ForgeLanguageProviders.carriedLanguages(p));
        assertEquals(java.util.Set.of(), ForgeLanguageProviders.carriedLanguages(p));
        assertEquals(before + 1, ForgeLanguageProviders.READS.get());
    }
}
