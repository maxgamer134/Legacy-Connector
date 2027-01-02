package org.kylebeep.legacyconnector.core;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.security.cert.Certificate;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/** The certificate a mod's jar was signed with, as FML gave it to mods that check who signed a mod. */
public final class JarCertificates {
    private JarCertificates() {}

    /** The first signer of the jar's first signed class, its signature verified; null for an unsigned, altered or unreadable file. */
    public static Certificate first(File file) {
        if (file == null || !file.isFile()) return null;
        try (JarFile jar = new JarFile(file, true)) {
            var entries = jar.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                if (!entry.getName().endsWith(".class")) continue;
                try (InputStream in = jar.getInputStream(entry)) {
                    in.readAllBytes(); // a signer is known only once the entry was read and verified
                }
                Certificate[] signers = entry.getCertificates();
                return signers == null || signers.length == 0 ? null : signers[0];
            }
        } catch (IOException | SecurityException e) {
            return null;
        }
        return null;
    }
}
