package org.kylebeep.legacyconnector.loader;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * A jar the loader carries as plain entries instead of as a nested jar file: the entries live under {@code <base>/}, and
 * {@code <base>.index} holds a content hash followed by the entry names. Written at build time by {@code gradle/embed-jar.gradle};
 * this class puts the jar back together.
 */
public final class EmbeddedJar {
    private final String base;
    private final byte[] sha256;
    private final List<String> entries;

    private EmbeddedJar(String base, byte[] sha256, List<String> entries) {
        this.base = base;
        this.sha256 = sha256;
        this.entries = entries;
    }

    /** @param base absolute resource path without a trailing slash; null when this build does not carry it */
    public static EmbeddedJar find(String base) throws IOException {
        try (InputStream in = EmbeddedJar.class.getResourceAsStream(base + ".index")) {
            if (in == null) return null;
            List<String> lines = new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().filter(l -> !l.isEmpty()).toList();
            return new EmbeddedJar(base, HexFormat.of().parseHex(lines.get(0)), lines.subList(1, lines.size()));
        }
    }

    /** Hash of the entry names and contents; changes whenever the jar does. */
    public byte[] sha256() {
        return sha256.clone();
    }

    public byte[] bytes() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        write(out);
        return out.toByteArray();
    }

    /** Writes the jar to {@code target}, replacing it atomically: an interrupted launch leaves no half-written jar behind. */
    public void extract(Path target) throws IOException {
        Path tmp = Files.createTempFile(target.toAbsolutePath().getParent(), target.getFileName().toString(), ".tmp");
        try {
            try (OutputStream out = new java.io.BufferedOutputStream(Files.newOutputStream(tmp), 1 << 18)) {
                write(out);
            }
            FileReplace.replace(tmp, target);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    private volatile boolean readDirectly;

    /** Whether the last {@link #extract} or {@link #bytes} read the entries straight from the carrying jar (for the log). */
    public boolean readDirectly() {
        return readDirectly;
    }

    /** An entry ready to be written: {@code data} as the jar holds it ({@code method} 8: deflated, 0: as it is). */
    private record Packed(byte[] name, int method, int crc, int size, byte[] data) {
    }

    /**
     * Writes the jar, the same bytes every time. Its entries are read and compressed on several threads: one after the other through the class
     * loader, the 15000 of the runtime took 8 to 18 seconds of the first launch of every new build.
     */
    private void write(OutputStream out) throws IOException {
        if (entries.size() >= 0xFFFF) throw new IOException("too many entries for " + base);
        int threads = Math.max(1, Math.min(8, Math.min(Runtime.getRuntime().availableProcessors(), entries.size() / 64)));
        Path archive = archive();
        readDirectly = archive != null;
        ExecutorService pool = Executors.newFixedThreadPool(threads, r -> {
            Thread t = new Thread(r, "legacyconnector-unpack");
            t.setDaemon(true);
            return t;
        });
        try (ZipFile zip = archive == null ? null : new ZipFile(archive.toFile())) {
            List<Future<List<Packed>>> parts = new ArrayList<>();
            for (int from = 0; from < entries.size(); from += 64) {
                List<String> part = entries.subList(from, Math.min(entries.size(), from + 64));
                parts.add(pool.submit(() -> pack(zip, part)));
            }
            ByteArrayOutputStream directory = new ByteArrayOutputStream();
            long offset = 0;
            for (int i = 0; i < parts.size(); i++) {
                List<Packed> part;
                try {
                    part = parts.set(i, null).get();
                } catch (ExecutionException e) {
                    throw e.getCause() instanceof IOException io ? new IOException(io.getMessage(), io) : new IOException("cannot unpack " + base, e.getCause());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new InterruptedIOException("unpacking " + base);
                }
                for (Packed p : part) {
                    ByteBuffer local = ByteBuffer.allocate(30).order(ByteOrder.LITTLE_ENDIAN);
                    common(local.putInt(0x04034b50), p).putShort((short) 0);
                    out.write(local.array());
                    out.write(p.name);
                    out.write(p.data);
                    ByteBuffer central = ByteBuffer.allocate(46).order(ByteOrder.LITTLE_ENDIAN);
                    // no extra field, comment, disk or attributes
                    common(central.putInt(0x02014b50).putShort((short) 20), p).putShort((short) 0).putShort((short) 0).putShort((short) 0).putShort((short) 0).putInt(0).putInt((int) offset);
                    directory.write(central.array());
                    directory.write(p.name);
                    offset += 30L + p.name.length + p.data.length;
                    if (offset > Integer.MAX_VALUE) throw new IOException(base + " is too large");
                }
            }
            directory.writeTo(out);
            out.write(ByteBuffer.allocate(22).order(ByteOrder.LITTLE_ENDIAN).putInt(0x06054b50).putInt(0).putShort((short) entries.size()).putShort((short) entries.size())
                    .putInt(directory.size()).putInt((int) offset).putShort((short) 0).array());
        } finally {
            pool.shutdownNow();
        }
    }

    /** The fields both headers of an entry share: version, flags (UTF-8 names), method, time (1980-01-01), checksum, sizes, name length. */
    private static ByteBuffer common(ByteBuffer to, Packed p) {
        return to.putShort((short) 20).putShort((short) 0x800).putShort((short) p.method).putShort((short) 0).putShort((short) 0x21).putInt(p.crc)
                .putInt(p.data.length).putInt(p.size).putShort((short) p.name.length);
    }

    private List<Packed> pack(ZipFile zip, List<String> names) throws IOException {
        List<Packed> out = new ArrayList<>(names.size());
        Deflater deflater = new Deflater(Deflater.DEFAULT_COMPRESSION, true);
        try {
            for (String name : names) {
                byte[] raw = name.endsWith("/") ? new byte[0] : read(zip, name);
                CRC32 crc = new CRC32();
                crc.update(raw);
                byte[] data = raw;
                if (raw.length > 0) {
                    byte[] packed = new byte[raw.length];
                    deflater.reset();
                    deflater.setInput(raw);
                    deflater.finish();
                    int n = deflater.deflate(packed);
                    if (deflater.finished() && n < raw.length) data = java.util.Arrays.copyOf(packed, n);
                }
                out.add(new Packed(name.getBytes(StandardCharsets.UTF_8), data == raw ? 0 : 8, (int) crc.getValue(), raw.length, data));
            }
        } finally {
            deflater.end();
        }
        return out;
    }

    private byte[] read(ZipFile zip, String name) throws IOException {
        String path = base + "/" + name;
        if (zip != null) {
            ZipEntry entry = zip.getEntry(path.substring(1));
            if (entry != null) {
                try (InputStream in = zip.getInputStream(entry)) {
                    return in.readAllBytes();
                }
            }
        }
        try (InputStream in = EmbeddedJar.class.getResourceAsStream(path)) {
            if (in == null) throw new IOException("missing embedded file " + path);
            return in.readAllBytes();
        }
    }

    /** The jar this class loader takes the index from, when it is a plain file with that very index; null: entries come through the class loader. */
    private Path archive() {
        try {
            Path file = archiveOf(String.valueOf(EmbeddedJar.class.getResource(base + ".index")));
            if (file == null || !Files.isRegularFile(file)) return null;
            try (ZipFile zip = new ZipFile(file.toFile())) {
                ZipEntry index = zip.getEntry(base.substring(1) + ".index");
                if (index == null) return null;
                try (InputStream in = zip.getInputStream(index)) {
                    String first = new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().findFirst().orElse("");
                    return first.equals(HexFormat.of().formatHex(sha256)) ? file : null;
                }
            }
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** The jar of a resource URL: {@code jar:file:/x.jar!/a} or, as FML loads the loader, {@code union:/x.jar%23167!/a}; null for any other. */
    static Path archiveOf(String url) {
        int end = url.indexOf("!/");
        if (end < 0) return null;
        String jar;
        if (url.startsWith("jar:file:")) jar = url.substring("jar:".length(), end);
        else if (url.startsWith("union:")) jar = "file:" + url.substring("union:".length(), end).replaceFirst("(%23|#)\\d+$", "");
        else return null;
        try {
            return Path.of(java.net.URI.create(jar));
        } catch (RuntimeException e) {
            return null;
        }
    }
}
