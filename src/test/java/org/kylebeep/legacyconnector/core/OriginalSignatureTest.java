package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Path;
import java.security.cert.Certificate;
import java.util.jar.JarFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.SignedJars;

class OriginalSignatureTest {
    @TempDir
    Path dir;

    @Test
    void anAuthorsSignatureIsKnownWhateverItsDigest() throws Exception {
        var jars = new SignedJars(dir);
        Certificate[] author = {jars.certificate};
        assertArrayEquals(author, OriginalSignature.of(jars.signed("today.jar", "SHA-256"), SignedJars.CLASS));
        Path old = jars.signed("old.jar", "SHA-1");
        try (var jar = new JarFile(old.toFile(), true)) { // why this Java cannot simply be asked
            var entry = jar.getJarEntry(SignedJars.CLASS);
            jar.getInputStream(entry).readAllBytes();
            assertEquals(null, entry.getCertificates());
        }
        assertArrayEquals(author, OriginalSignature.of(old, SignedJars.CLASS));
    }

    @Test
    void aChangedClassIsSignedByNobody() throws Exception {
        var jars = new SignedJars(dir);
        assertEquals(0, OriginalSignature.of(SignedJars.changed(jars.signed("today.jar", "SHA-256")), SignedJars.CLASS).length);
        assertEquals(0, OriginalSignature.of(SignedJars.changed(jars.signed("old.jar", "SHA-1")), SignedJars.CLASS).length);
        assertEquals(0, OriginalSignature.of(SignedJars.unsigned(dir, "unsigned.jar"), SignedJars.CLASS).length);
        assertEquals(0, OriginalSignature.of(dir, SignedJars.CLASS).length);
    }

    @Test
    void aFileThatCannotTellIsNoMissingSignature() {
        assertThrows(IOException.class, () -> OriginalSignature.of(SignedJars.unsigned(dir, "unsigned.jar"), "example/Absent.class"));
        assertThrows(IOException.class, () -> OriginalSignature.of(dir.resolve("absent.jar"), SignedJars.CLASS));
    }
}
