package org.kylebeep.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.SignedJars;

/** Which mods FML told of a signature that is not the one they ask for. */
class Fingerprints1122Test {
    @TempDir
    Path dir;

    @Test
    void theOriginalJarIsJudged() throws Exception {
        var jars = new SignedJars(dir);
        String author = legacyconnector.v1_12_2.net.minecraftforge.fml.common.CertificateHelper.getFingerprint(jars.certificate);
        Path signed = jars.signed("old.jar", "SHA-1");
        assertNull(Fingerprints1122.violation("example", author, signed, "example.Main"));

        var other = Fingerprints1122.violation("example", "00", signed, "example.Main");
        assertEquals("00", other.getExpectedFingerprint());
        assertEquals(Set.of(author), other.getFingerprints());
        assertFalse(other.isDirectory());
        assertEquals(signed.toFile(), other.getSource());
    }

    @Test
    void aModThatAsksForNothingAndAFolderAreToldToo() throws Exception {
        assertEquals("", Fingerprints1122.violation("example", "", SignedJars.unsigned(dir, "empty.jar"), "example.Main").getExpectedFingerprint(), "written, but empty");
        var none = Fingerprints1122.violation("example", null, SignedJars.unsigned(dir, "unsigned.jar"), "example.Main");
        assertNull(none.getExpectedFingerprint());
        assertTrue(none.getFingerprints().isEmpty());
        assertTrue(Fingerprints1122.violation("example", "00", dir, "example.Main").isDirectory());
    }

    @Test
    void aFileThatCannotBeReadIsNoViolation() {
        assertNull(Fingerprints1122.violation("example", "00", dir.resolve("absent.jar"), "example.Main"));
    }
}
