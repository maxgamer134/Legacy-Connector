package org.kylebeep.legacyconnector;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** Small jars with and without an author's signature. */
public final class SignedJars {
    public static final String CLASS = "example/Main.class";
    private final Path dir;
    private final PrivateKey key;
    public final X509Certificate certificate;

    public SignedJars(Path dir) throws Exception {
        this.dir = dir;
        Path store = dir.resolve("author.p12");
        String word = "for-the-test";
        var tool = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "keytool").toString(), "-genkeypair", "-alias", "author", "-keyalg", "RSA",
                "-keysize", "2048", "-sigalg", "SHA256withRSA", "-dname", "CN=Author", "-validity", "3650", "-storetype", "PKCS12", "-keystore", store.toString(),
                "-storepass", word).redirectErrorStream(true).redirectOutput(dir.resolve("keytool.txt").toFile()).start();
        if (!tool.waitFor(60, TimeUnit.SECONDS) || tool.exitValue() != 0) throw new IOException(Files.readString(dir.resolve("keytool.txt")));
        KeyStore keys = KeyStore.getInstance("PKCS12");
        try (var in = Files.newInputStream(store)) {
            keys.load(in, word.toCharArray());
        }
        key = (PrivateKey) keys.getKey("author", word.toCharArray());
        certificate = (X509Certificate) keys.getCertificate("author");
    }

    public static Path unsigned(Path dir, String name) throws IOException {
        return unsigned(dir, name, CLASS);
    }

    public static Path unsigned(Path dir, String name, String mainClass) throws IOException {
        Path jar = dir.resolve(name);
        try (var out = new ZipOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new ZipEntry(mainClass));
            out.write(new byte[] {1, 2, 3});
            out.putNextEntry(new ZipEntry("example/Other.class"));
            out.write(new byte[] {4});
        }
        return jar;
    }

    /** {@code digest}: SHA-256, or SHA-1 as the mods of the time were signed, which today's Java does not take any more. */
    public Path signed(String name, String digest) throws Exception {
        Path plain = unsigned(dir, "plain-" + name), jar = dir.resolve(name);
        var chain = CertificateFactory.getInstance("X.509").generateCertPath(List.of(certificate));
        try (var in = new ZipFile(plain.toFile()); var out = Files.newOutputStream(jar)) {
            new jdk.security.jarsigner.JarSigner.Builder(key, chain).digestAlgorithm(digest).signatureAlgorithm(digest.replace("-", "") + "withRSA").build().sign(in, out);
        }
        return jar;
    }

    /** The jar with another class in place of the signed one. */
    public static Path changed(Path jar) throws IOException {
        Path out = jar.resolveSibling("changed-" + jar.getFileName());
        try (var in = new ZipFile(jar.toFile()); var to = new ZipOutputStream(Files.newOutputStream(out))) {
            for (var e : in.stream().toList()) {
                to.putNextEntry(new ZipEntry(e.getName()));
                to.write(e.getName().equals(CLASS) ? new byte[] {9} : in.getInputStream(e).readAllBytes());
            }
        }
        return out;
    }
}
