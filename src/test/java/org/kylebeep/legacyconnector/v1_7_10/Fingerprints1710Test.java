package org.kylebeep.legacyconnector.v1_7_10;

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
class Fingerprints1710Test {
    @TempDir
    Path dir;

    @Test
    void theOriginalJarIsJudged() throws Exception {
        var jars = new SignedJars(dir);
        String author = legacyconnector.v1_7_10.cpw.mods.fml.common.CertificateHelper.getFingerprint(jars.certificate);
        Path signed = jars.signed("old.jar", "SHA-1");
        assertNull(Platform1710.fingerprintViolation("example", author, signed, "example.Main"));

        var other = Platform1710.fingerprintViolation("example", "00", signed, "example.Main");
        assertEquals("00", other.expectedFingerprint);
        assertEquals(Set.of(author), other.fingerprints);
        assertFalse(other.isDirectory);
        assertEquals(signed.toFile(), other.source);
    }

    @Test
    void aModThatAsksForNothingAndAFolderAreToldToo() throws Exception {
        assertEquals("", Platform1710.fingerprintViolation("example", "", SignedJars.unsigned(dir, "empty.jar"), "example.Main").expectedFingerprint, "written, but empty");
        var none = Platform1710.fingerprintViolation("example", null, SignedJars.unsigned(dir, "unsigned.jar"), "example.Main");
        assertNull(none.expectedFingerprint);
        assertTrue(none.fingerprints.isEmpty());
        assertTrue(Platform1710.fingerprintViolation("example", "00", dir, "example.Main").isDirectory);
    }

    @Test
    void aFileThatCannotBeReadIsNoViolation() {
        assertNull(Platform1710.fingerprintViolation("example", "00", dir.resolve("absent.jar"), "example.Main"));
    }
}
