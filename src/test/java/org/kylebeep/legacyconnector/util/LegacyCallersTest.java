package org.kylebeep.legacyconnector.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.lang.module.ModuleFinder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;

class LegacyCallersTest {
    @Test
    void versionsBeforeIntrusiveHolders() {
        for (String v : new String[] {"b1.7.3", "1.2.5", "1.4.7", "1.6.4", "1.7.2", "1.7.10", "1.11.2", "1.12.2", "1.16.5", "1.17.1", "1.18", "1.18.1"}) {
            assertTrue(LegacyCallers.beforeIntrusiveHolders(v), v);
        }
    }

    @Test
    void versionsWithIntrusiveHoldersAndUnknownOnes() {
        for (String v : new String[] {"1.18.2", "1.19.2", "1.20.1", "1.21.1", "", "unknown"}) {
            assertFalse(LegacyCallers.beforeIntrusiveHolders(v), v);
        }
        assertFalse(LegacyCallers.beforeIntrusiveHolders(null));
    }

    /** A 1.18.1 jar passes the 1.18.2 stage, but its version had no intrusive holders: the patch decides. */
    @Test
    void theExactVersionOfAProvenanceFileCounts() {
        var file = new com.google.gson.JsonObject();
        assertEquals("", LegacyCallers.exactSource(file));
        file.addProperty("sourceVersion", "1.18.2");
        assertFalse(LegacyCallers.beforeIntrusiveHolders(LegacyCallers.exactSource(file)));
        file.addProperty("sourceVersionDetail", "1.18.1");
        assertEquals("1.18.1", LegacyCallers.exactSource(file));
        assertTrue(LegacyCallers.beforeIntrusiveHolders(LegacyCallers.exactSource(file)));
    }

    @Test
    void aModThatIsNotFoundKeepsTheGivenVersion() {
        assertEquals("1.18.2", LegacyCallers.exactSource("no_such_mod", "1.18.2"));
    }

    /** A class the test puts into a module of its own. */
    public static final class Probe {}

    private static Class<?> inModule(Path dir, String name, String provenance) throws Exception {
        String type = Probe.class.getName();
        String entry = type.replace('.', '/') + ".class";
        Path jar = dir.resolve(name + ".jar");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar)); InputStream in = Probe.class.getClassLoader().getResourceAsStream(entry)) {
            out.putNextEntry(new ZipEntry(entry));
            out.write(in.readAllBytes());
            if (provenance != null) {
                out.putNextEntry(new ZipEntry("META-INF/legacyconnector/provenance.json"));
                out.write(provenance.getBytes(StandardCharsets.UTF_8));
            }
        }
        ModuleLayer boot = ModuleLayer.boot();
        var configuration = boot.configuration().resolve(ModuleFinder.of(jar), ModuleFinder.of(), List.of(name));
        return boot.defineModulesWithOneLoader(configuration, null).findLoader(name).loadClass(type);
    }

    /** A Fabric mod: Sinytra Connector loads it from a jar outside the layer's cache. */
    @Test
    void aTranslatedJarOutsideTheCacheIsKnownByItsProvenance(@TempDir(cleanup = CleanupMode.NEVER) Path dir) throws Exception {
        Class<?> fabric = inModule(dir, "fabricmod", "{\"legacyVersion\": \"1.20.1\", \"sourceVersion\": \"1.19.2\"}");
        assertTrue(LegacyCallers.fromTranslatedJar(fabric));
        assertEquals("1.19.2", LegacyCallers.writtenFor(fabric));
        assertFalse(LegacyCallers.fromTranslatedJar(inModule(dir, "nativemod", null)));
    }

    /** What Forge changed in the game counts for a Forge mod only: a Fabric mod of the same version knew the plain game. */
    @Test
    void theForgeAModWasWrittenWith(@TempDir(cleanup = CleanupMode.NEVER) Path dir) throws Exception {
        assertEquals("1.20.1", LegacyCallers.forgeOf(inModule(dir, "newforge", "{\"legacyVersion\": \"1.20.1\"}")));
        assertEquals("1.16.5", LegacyCallers.forgeOf(inModule(dir, "oldforge", "{\"legacyVersion\": \"1.20.1\", \"sourceVersion\": \"1.16.5\"}")));
        assertEquals("", LegacyCallers.forgeOf(inModule(dir, "oldfabric",
                "{\"legacyVersion\": \"1.20.1\", \"sourceVersion\": \"1.16.5\", \"modLoader\": \"fabric\"}")));
        assertEquals("", LegacyCallers.forgeOf(inModule(dir, "nativeforge", null)));
        assertEquals("", LegacyCallers.forgeOf(LegacyCallersTest.class));
    }

    @Test
    void classesOfNoTranslatedJarWereWrittenForNoVersion() {
        assertTrue(LegacyCallers.writtenFor(String.class).isEmpty());
        assertTrue(LegacyCallers.writtenFor(LegacyCallersTest.class).isEmpty());
    }
}
