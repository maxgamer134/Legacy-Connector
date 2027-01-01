package org.kylebeep.legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.cpw.mods.fml.common.Mod;
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLFingerprintViolationEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.HostedRecords;
import org.kylebeep.legacyconnector.SignedJars;
import org.kylebeep.legacyconnector.core.LegacyModRecord;

/** The instance folder was renamed after the mod was translated: its own jar is judged where it lies now, never the translated one, which has no signature. */
class MovedJar1710Test {
    private static final String INSTALLED = "legacyconnector.installedFiles";
    @TempDir
    Path dir;
    private Path translated;

    @Mod(modid = "example", certificateFingerprint = "00")
    public static final class Main {
        final List<Object> told = new ArrayList<>();

        @Mod.EventHandler
        public void told(FMLFingerprintViolationEvent e) {
            told.add(e);
        }
    }

    @BeforeEach
    void theTranslatedJar() throws Exception {
        GameForTests.boot();
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(dir);
        translated = SignedJars.unsigned(dir, "old-0123.jar");
        System.clearProperty(INSTALLED);
    }

    @AfterEach
    void forget() {
        System.clearProperty(INSTALLED);
    }

    @Test
    void theJarIsFoundWhereThisLaunchFoundIt() throws Exception {
        var jars = new SignedJars(dir);
        String author = legacyconnector.v1_7_10.cpw.mods.fml.common.CertificateHelper.getFingerprint(jars.certificate);
        Path now = jars.signed("old.jar", "SHA-1");
        LegacyModRecord mod = HostedRecords.of("1.7.10", "example", translated, dir.resolve("before").resolve("old.jar"));
        System.setProperty(INSTALLED, "other\t" + translated + "\nexample\t" + now + "\n");
        assertEquals(now, mod.originalFile());
        assertNull(Platform1710.fingerprintViolation("example", author, mod.originalFile(), "example.Main"));
    }

    /** The folder was copied: the one the mod was translated in is still there, with a jar of its own. */
    @Test
    void notTheOneOfTheOtherInstance() throws Exception {
        Path before = Files.createFile(dir.resolve("before.jar")), now = Files.createFile(dir.resolve("now.jar"));
        LegacyModRecord mod = HostedRecords.of("1.7.10", "example", translated, before);
        assertEquals(before, mod.originalFile());
        System.setProperty(INSTALLED, "example\t" + now + "\n");
        assertEquals(now, mod.originalFile());
    }

    @Test
    void aJarThatIsGoneIsNotJudged() throws Exception {
        LegacyModRecord mod = HostedRecords.of("1.7.10", "example", translated, dir.resolve("gone.jar"));
        Main main = new Main();
        mod.mainClass = Main.class;
        mod.instance = main;
        mod.platformData = new LegacyModContainer1710(mod);
        var check = Platform1710.class.getDeclaredMethod("checkFingerprint", LegacyModRecord.class, ClassLoader.class);
        check.setAccessible(true);
        assertNull(check.invoke(null, mod, getClass().getClassLoader()));
        assertEquals(List.of(), main.told);
        assertEquals(translated, mod.originalFile()); // what reads the jar for its files still has one
    }
}
