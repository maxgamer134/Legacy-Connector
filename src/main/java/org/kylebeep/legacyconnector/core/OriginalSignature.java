package org.kylebeep.legacyconnector.core;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.util.Arrays;
import java.util.Base64;
import java.util.Locale;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.jar.Manifest;

/**
 * Who signed a class of a mod's jar as its author published it. The translated jar is signed by nobody, so FML's question about the fingerprint is
 * answered from the original file.
 */
public final class OriginalSignature {
    private static final Certificate[] NONE = {};

    private OriginalSignature() {}

    /**
     * The certificates of {@code entry}, none when nobody signed it or it was changed after signing. Throws when the file cannot tell (not readable, no
     * such class): that is no missing signature.
     */
    public static Certificate[] of(Path jar, String entry) throws IOException {
        if (Files.isDirectory(jar)) return NONE;
        try (JarFile file = new JarFile(jar.toFile(), true)) {
            var found = file.getJarEntry(entry);
            if (found == null) throw new IOException("No " + entry + " in the original file");
            byte[] bytes;
            try (InputStream in = file.getInputStream(found)) {
                bytes = in.readAllBytes(); // the certificates are known once the entry was read to its end
            } catch (SecurityException changed) {
                return NONE;
            }
            Certificate[] known = found.getCertificates();
            return known != null ? known : refusedToday(file, entry, bytes);
        } catch (SecurityException changed) {
            return NONE;
        }
    }

    /**
     * Java 8 as it was then took signatures made with SHA-1 or MD5 and short keys; today's Java counts such a jar as unsigned. The digests of the class,
     * the manifest and the signature file are compared here, and the certificates come from the signature block. The author's signature over the signature
     * file itself is not computed again.
     */
    private static Certificate[] refusedToday(JarFile file, String entry, byte[] bytes) throws IOException {
        Manifest manifest = file.getManifest();
        if (manifest == null || !holds(manifest.getAttributes(entry), "-Digest", bytes)) return NONE;
        byte[] manifestBytes = read(file, JarFile.MANIFEST_NAME);
        for (var block : file.stream().toList()) {
            String name = block.getName().toUpperCase(Locale.ROOT);
            if (!name.startsWith("META-INF/") || name.indexOf('/', 9) >= 0 || !(name.endsWith(".RSA") || name.endsWith(".DSA") || name.endsWith(".EC"))) continue;
            byte[] signed = read(file, block.getName().substring(0, block.getName().lastIndexOf('.')) + ".SF");
            if (signed == null) continue;
            Manifest signature = new Manifest(new ByteArrayInputStream(signed));
            boolean whole = holds(signature.getMainAttributes(), "-Digest-Manifest", manifestBytes);
            if (!whole && !holds(signature.getAttributes(entry), "-Digest", section(manifestBytes, entry))) continue;
            try (InputStream in = file.getInputStream(block)) {
                Certificate[] chain = CertificateFactory.getInstance("X.509").generateCertificates(in).toArray(Certificate[]::new);
                if (chain.length > 0) return chain;
            } catch (GeneralSecurityException unreadable) {
                // another block may be readable
            }
        }
        return NONE;
    }

    /** Whether there is a digest under a name of this ending, and every one Java can compute is that of {@code bytes}. */
    private static boolean holds(Attributes digests, String ending, byte[] bytes) {
        if (digests == null || bytes == null) return false;
        boolean any = false;
        for (var e : digests.entrySet()) {
            String name = e.getKey().toString();
            if (!name.regionMatches(true, name.length() - ending.length(), ending, 0, ending.length())) continue;
            try {
                byte[] now = MessageDigest.getInstance(name.substring(0, name.length() - ending.length())).digest(bytes);
                if (!Arrays.equals(now, Base64.getMimeDecoder().decode(e.getValue().toString()))) return false;
                any = true;
            } catch (GeneralSecurityException | IllegalArgumentException unknown) {
                // no digest of a kind this Java knows
            }
        }
        return any;
    }

    /** The bytes of the manifest's paragraph about {@code entry}, its empty line included, as a signature file digests them; null without one. */
    static byte[] section(byte[] manifest, String entry) {
        if (manifest == null) return null;
        int start = 0;
        while (start < manifest.length) {
            int at = start;
            boolean empty = false;
            while (at < manifest.length && !empty) {
                int line = at;
                while (at < manifest.length && manifest[at] != '\n' && manifest[at] != '\r') at++;
                empty = at == line;
                if (at < manifest.length && manifest[at] == '\r' && at + 1 < manifest.length && manifest[at + 1] == '\n') at++;
                if (at < manifest.length) at++;
            }
            String text = new String(manifest, start, at - start, java.nio.charset.StandardCharsets.UTF_8).replace("\r\n", "\n").replace('\r', '\n').replace("\n ", "");
            if (text.startsWith("Name: " + entry + "\n")) return Arrays.copyOfRange(manifest, start, at);
            start = at;
        }
        return null;
    }

    private static byte[] read(JarFile file, String name) throws IOException {
        var entry = file.getEntry(name);
        if (entry == null) return null;
        try (InputStream in = file.getInputStream(entry)) {
            return in.readAllBytes();
        }
    }
}
