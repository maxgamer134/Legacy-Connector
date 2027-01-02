package org.kylebeep.legacyconnector.loader;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.SequenceInputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Keeps the large binary assets of a jar under translation (models, sounds, textures: files no pass changes) out of the heap. Where the resource map would
 * hold such a file's bytes it holds a short placeholder; the writer of the translated jar reads the file from the source jar again. The game starts with
 * 2 GB of heap, and one mod's assets can be 900 MB unpacked.
 *
 * <p>The placeholder is an ordinary {@code byte[]}, so passes move, rename, copy and drop it like any entry. It is the file's first {@link #HEAD} bytes
 * (a picture's size is in them) followed by the file's size and checksum, so two placeholders are equal when their files are. A pass that needs the whole
 * file asks {@link #bytes}. Only the extensions the caller names are deferred: name one only when no pass of that lane reads such a file's content.
 */
public final class DeferredAssets implements AutoCloseable {
    /** Files of the in-place lanes: nothing there reads a model or a sound, and of a PNG only the header (a file that is not a PNG stays whole). */
    public static final Set<String> IN_PLACE = Set.of("bmd", "obj", "b3d", "smd", "pqc", "ogg", "wav", "png", "ttf", "otf");
    /** Files of the shim lanes: their resource converter reads pictures, and UnitNamespaces1122 rewrites .obj models, so those stay whole. */
    public static final Set<String> SHIM = Set.of("bmd", "b3d", "smd", "pqc", "ogg", "wav", "ttf", "otf");
    /** Smaller files are kept as they are. */
    static final long MIN_SIZE = 4096;
    private static final int HEAD = 32;
    private static final byte[] MARK = "\0legacyconnector-deferred".getBytes(StandardCharsets.US_ASCII);

    private record Ref(ZipFile zip, ZipEntry entry, int size) {}

    private static final Map<byte[], Ref> REFS = Collections.synchronizedMap(new IdentityHashMap<>());

    private final ZipFile zip;
    private final Set<String> extensions;
    private final List<byte[]> placeholders = new ArrayList<>();

    public DeferredAssets(Path jar, Set<String> extensions) throws IOException {
        this.zip = new ZipFile(jar.toFile());
        this.extensions = extensions;
    }

    /** Whether the entry of this name and stated size is one to defer. */
    public boolean wants(ZipEntry e) {
        String name = e.getName();
        if (e.getSize() < MIN_SIZE || name.startsWith("META-INF/")) return false;
        int dot = name.lastIndexOf('.');
        return dot > name.lastIndexOf('/') && extensions.contains(name.substring(dot + 1));
    }

    /**
     * What the resource map holds for this entry: a placeholder, or the whole file when it cannot be deferred (a picture that is not a PNG, which the
     * converter re-encodes). The bytes that really come out are counted against {@code budget} either way.
     */
    public byte[] take(ZipEntry e, ArchiveBudget budget) throws IOException {
        try (InputStream in = zip.getInputStream(e)) {
            byte[] head = in.readNBytes(HEAD);
            if (head.length == HEAD && (!e.getName().endsWith(".png") || isPng(head))) {
                CRC32 crc = new CRC32();
                long size = budget.copy(new SequenceInputStream(new java.io.ByteArrayInputStream(head), in), new OutputStream() {
                    @Override
                    public void write(int b) {
                        crc.update(b);
                    }

                    @Override
                    public void write(byte[] b, int off, int len) {
                        crc.update(b, off, len);
                    }
                });
                byte[] placeholder = ByteBuffer.allocate(HEAD + MARK.length + 12).put(head).put(MARK).putLong(size).putInt((int) crc.getValue()).array();
                REFS.put(placeholder, new Ref(zip, e, Math.toIntExact(size)));
                placeholders.add(placeholder);
                return placeholder;
            }
        }
        try (InputStream in = zip.getInputStream(e)) {
            return budget.read(in);
        }
    }

    private static boolean isPng(byte[] head) {
        return (head[0] & 0xFF) == 0x89 && head[1] == 'P' && head[2] == 'N' && head[3] == 'G';
    }

    /** The file's bytes: {@code data} itself unless it is a placeholder. */
    public static byte[] bytes(byte[] data) throws IOException {
        Ref ref = REFS.get(data);
        if (ref == null) return data;
        try (InputStream in = ref.zip.getInputStream(ref.entry)) {
            return in.readAllBytes();
        }
    }

    /** The file's length. */
    public static int length(byte[] data) {
        Ref ref = REFS.get(data);
        return ref == null ? data.length : ref.size;
    }

    /** Writes the file to {@code out} without holding it. */
    public static void writeTo(byte[] data, OutputStream out) throws IOException {
        Ref ref = REFS.get(data);
        if (ref == null) {
            out.write(data);
            return;
        }
        try (InputStream in = ref.zip.getInputStream(ref.entry)) {
            in.transferTo(out);
        }
    }

    @Override
    public void close() throws IOException {
        for (byte[] p : placeholders) REFS.remove(p);
        placeholders.clear();
        zip.close();
    }
}
