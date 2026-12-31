package org.kylebeep.legacyconnector.loader.transform;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.jar.JarOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forge's binary patches of Minecraft's client classes, read from a Forge universal jar ({@code binpatches.pack.lzma}: LZMA around a Pack200
 * archive of {@code binpatch/client/*.binpatch} files, each a GDiff patch of one class). Legacy coremods were written against Minecraft AS
 * FORGE PATCHED IT (Forge's added methods, its second render pass, its event calls); {@link CoremodHookScan} shows them these classes so
 * their patches find what they look for. Nothing of Minecraft or Forge is kept or shipped: the patches are read from the user's own copy of
 * the jar ({@link ForgeJar}), the unpacked patch list is cached beside it.
 */
public final class ForgeBinPatches {
    private static final Logger LOG = LoggerFactory.getLogger("Legacy Connector");
    private static final String PREFIX = "binpatch/client/";

    /** One patch: the class it applies to (internal obfuscated name), whether that class exists in vanilla, its Adler-32, the GDiff bytes. */
    record Patch(String source, boolean exists, int checksum, byte[] diff) {}

    private final Map<String, List<Patch>> bySource;

    private final Path jar;

    private ForgeBinPatches(Map<String, List<Patch>> bySource, Path jar) {
        this.bySource = bySource;
        this.jar = jar;
    }

    public static final ForgeBinPatches NONE = new ForgeBinPatches(Map.of(), null);

    /** The jar's own classes without its patches (tests). */
    static ForgeBinPatches of(Path jar) {
        return new ForgeBinPatches(Map.of(), jar);
    }

    /** A class of Forge's own (internal name) as its jar has it, or null. */
    byte[] forgeClass(String name) {
        if (jar == null) return null;
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            ZipEntry e = zip.getEntry(name + ".class");
            if (e == null) return null;
            try (InputStream in = zip.getInputStream(e)) {
                return in.readAllBytes();
            }
        } catch (IOException e) {
            LOG.debug("Legacy Connector: Forge's class {} could not be read: {}", name, e.toString());
            return null;
        }
    }

    /** The patches of a Forge universal jar; {@link #NONE} when it cannot be read (the scan then sees vanilla classes, as before). */
    public static ForgeBinPatches read(Path forgeJar, Path cache) {
        if (forgeJar == null) return NONE;
        try {
            byte[] patchJar = null;
            if (cache != null && Files.isRegularFile(cache) && Files.getLastModifiedTime(cache).compareTo(Files.getLastModifiedTime(forgeJar)) >= 0) {
                patchJar = Files.readAllBytes(cache);
            }
            if (patchJar == null) {
                byte[] packed;
                try (ZipFile zip = new ZipFile(forgeJar.toFile())) {
                    ZipEntry e = zip.getEntry("binpatches.pack.lzma");
                    if (e == null) return NONE;
                    try (InputStream in = zip.getInputStream(e)) {
                        packed = Lzma.decode(new java.io.BufferedInputStream(in));
                    }
                }
                patchJar = unpack200(packed);
                if (patchJar == null) return NONE;
                if (cache != null) {
                    Files.createDirectories(cache.getParent());
                    Path part = cache.resolveSibling(cache.getFileName() + ".part");
                    Files.write(part, patchJar);
                    Files.move(part, cache, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
            }
            return new ForgeBinPatches(parse(patchJar), forgeJar);
        } catch (IOException | RuntimeException e) {
            LOG.warn("Legacy Connector: Forge's patches of Minecraft's classes could not be read from {}: {}", forgeJar, e.toString());
            return NONE;
        }
    }

    static Map<String, List<Patch>> parse(byte[] patchJar) throws IOException {
        Map<String, List<Patch>> out = new HashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(patchJar))) {
            for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
                if (!e.getName().startsWith(PREFIX) || !e.getName().endsWith(".binpatch")) continue;
                DataInputStream in = new DataInputStream(new ByteArrayInputStream(zip.readAllBytes()));
                in.readUTF(); // name
                String source = in.readUTF().replace('.', '/');
                in.readUTF(); // target (deobfuscated) name
                boolean exists = in.readBoolean();
                int checksum = exists ? in.readInt() : 0;
                byte[] diff = new byte[in.readInt()];
                in.readFully(diff);
                out.computeIfAbsent(source, k -> new ArrayList<>()).add(new Patch(source, exists, checksum, diff));
            }
        }
        return out;
    }

    /**
     * Pack200 was removed from Java 14; Minecraft ships Apache Commons Compress, whose own Pack200 unpacker is used through reflection
     * (the loader does not bundle it). Null when it is not on the class path.
     */
    private static byte[] unpack200(byte[] packed) throws IOException {
        Class<?> pack200 = commonsCompress("org.apache.commons.compress.java.util.jar.Pack200");
        if (pack200 == null) {
            LOG.info("Legacy Connector: Apache Commons Compress (shipped with Minecraft) was not found, so Forge's patches cannot be unpacked; "
                    + "legacy coremods are shown Minecraft's classes without them");
            return null;
        }
        try {
            Object unpacker = pack200.getMethod("newUnpacker").invoke(null);
            Class<?> unpackerType = Class.forName(pack200.getName() + "$Unpacker", true, pack200.getClassLoader());
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (JarOutputStream jar = new JarOutputStream(bytes)) {
                unpackerType.getMethod("unpack", InputStream.class, JarOutputStream.class).invoke(unpacker, new ByteArrayInputStream(packed), jar);
            }
            return bytes.toByteArray();
        } catch (ReflectiveOperationException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            throw new IOException("Pack200 unpacking failed: " + cause, cause);
        }
    }

    private static Class<?> commonsCompress(String name) {
        List<ClassLoader> loaders = new ArrayList<>();
        loaders.add(ForgeBinPatches.class.getClassLoader());
        loaders.add(Thread.currentThread().getContextClassLoader());
        for (Module m : ModuleLayer.boot().modules()) if (m.getName().startsWith("org.apache.commons.compress") && m.getClassLoader() != null) loaders.add(m.getClassLoader());
        loaders.add(ClassLoader.getSystemClassLoader());
        for (ClassLoader l : loaders) {
            if (l == null) continue;
            try {
                return Class.forName(name, true, l);
            } catch (ClassNotFoundException | LinkageError ignored) {
                // next loader
            }
        }
        return null;
    }

    public boolean isEmpty() {
        return bySource.isEmpty();
    }

    /** Internal obfuscated names of classes Forge adds (no vanilla class to patch). */
    public List<String> addedClasses() {
        List<String> out = new ArrayList<>();
        for (var e : bySource.entrySet()) if (e.getValue().stream().noneMatch(Patch::exists)) out.add(e.getKey());
        return out;
    }

    /**
     * The class as Forge patched it; {@code bytes} itself when Forge has no patch for it or a patch does not fit (another vanilla build:
     * Adler-32 mismatch). {@code bytes} may be empty for a class Forge adds.
     */
    public byte[] apply(String obfInternalName, byte[] bytes) {
        List<Patch> patches = bySource.get(obfInternalName);
        if (patches == null) return bytes;
        byte[] current = bytes;
        for (Patch p : patches) {
            if (p.exists()) {
                java.util.zip.Adler32 adler = new java.util.zip.Adler32();
                adler.update(current);
                if ((int) adler.getValue() != p.checksum()) {
                    LOG.debug("Legacy Connector: Forge's patch of {} does not fit this class (checksum); left unpatched", obfInternalName);
                    return bytes;
                }
            }
            try {
                current = GDiff.apply(p.exists() ? current : new byte[0], p.diff());
            } catch (IOException | RuntimeException e) {
                LOG.debug("Legacy Connector: Forge's patch of {} could not be applied: {}", obfInternalName, e.toString());
                return bytes;
            }
        }
        return current;
    }

    /** The GDiff format (version 4) Forge's patches use. */
    static final class GDiff {
        private GDiff() {}

        static byte[] apply(byte[] source, byte[] diff) throws IOException {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(diff));
            if (in.readInt() != 0xD1FFD1FF || in.readUnsignedByte() != 4) throw new IOException("not a GDiff v4 patch");
            ByteArrayOutputStream out = new ByteArrayOutputStream(source.length + 1024);
            while (true) {
                int command = in.readUnsignedByte();
                if (command == 0) break;
                if (command <= 246) {
                    out.write(in.readNBytes(command));
                    continue;
                }
                long offset;
                int length;
                switch (command) {
                    case 247 -> { out.write(in.readNBytes(in.readUnsignedShort())); continue; }
                    case 248 -> { out.write(in.readNBytes(in.readInt())); continue; }
                    case 249 -> { offset = in.readUnsignedShort(); length = in.readUnsignedByte(); }
                    case 250 -> { offset = in.readUnsignedShort(); length = in.readUnsignedShort(); }
                    case 251 -> { offset = in.readUnsignedShort(); length = in.readInt(); }
                    case 252 -> { offset = in.readInt() & 0xFFFFFFFFL; length = in.readUnsignedByte(); }
                    case 253 -> { offset = in.readInt() & 0xFFFFFFFFL; length = in.readUnsignedShort(); }
                    case 254 -> { offset = in.readInt() & 0xFFFFFFFFL; length = in.readInt(); }
                    default -> { offset = in.readLong(); length = in.readInt(); }
                }
                if (offset < 0 || length < 0 || offset + length > source.length) throw new IOException("GDiff copy out of range");
                out.write(source, (int) offset, length);
            }
            return out.toByteArray();
        }
    }
}
