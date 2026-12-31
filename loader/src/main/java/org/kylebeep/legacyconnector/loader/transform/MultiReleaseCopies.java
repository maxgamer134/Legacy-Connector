package org.kylebeep.legacyconnector.loader.transform;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

/**
 * Which file of a jar is a class, by Java's own rule for multi-release jars ({@link JarFile}, read in Java 21's source): with {@code Multi-Release: true}
 * in the main section of the manifest, the copy in {@code META-INF/versions/N/} with the highest N up to the running Java's version is the class, also one
 * that has no file outside that folder. Without the line the copies are files like any other. The mod runs on the game's Java, so that version counts and
 * not the one its Minecraft ran on: a base class may use what only Java 8 has.
 *
 * <p>Only class files are looked at. {@code module-info} is never a class to load, and {@link JarFile} gives nothing below {@code META-INF/} a copy
 * (service files stay as they are).
 */
final class MultiReleaseCopies {
    static final String FOLDER = "META-INF/versions/";
    /** The class's own file name to the N of the copy that is taken; empty for a jar without the line. */
    private final Map<String, Integer> taken = new HashMap<>();

    private MultiReleaseCopies() {}

    static MultiReleaseCopies of(ZipFile zip) throws IOException {
        MultiReleaseCopies copies = new MultiReleaseCopies();
        ZipEntry manifest = null;
        for (var entries = zip.entries(); entries.hasMoreElements(); ) {
            ZipEntry e = entries.nextElement();
            copies.add(e.getName());
            if (e.getName().equalsIgnoreCase(JarFile.MANIFEST_NAME)) manifest = e;
        }
        if (copies.taken.isEmpty()) return copies;
        byte[] text = null;
        if (manifest != null) {
            try (InputStream in = zip.getInputStream(manifest)) {
                text = in.readAllBytes();
            }
        }
        return copies.ifDeclared(text);
    }

    /** The same for a jar inside a jar. Its manifest may come after its classes, so it is read through once before them. */
    static MultiReleaseCopies of(byte[] jar) throws IOException {
        MultiReleaseCopies copies = new MultiReleaseCopies();
        byte[] manifest = null;
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(jar))) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                copies.add(e.getName());
                if (e.getName().equalsIgnoreCase(JarFile.MANIFEST_NAME)) manifest = in.readAllBytes();
            }
        }
        return copies.ifDeclared(manifest);
    }

    private void add(String entry) {
        int version = version(entry);
        // JarFile's documentation: a copy is for a version above 8; those for a later Java than this one are passed over
        if (version <= 8 || version > JarFile.runtimeVersion().feature()) return;
        String name = inside(entry);
        if (name.endsWith(".class") && !name.startsWith("META-INF/") && !name.equals("module-info.class")) taken.merge(name, version, Math::max);
    }

    private MultiReleaseCopies ifDeclared(byte[] manifest) {
        if (!declared(manifest)) taken.clear();
        return this;
    }

    private static boolean declared(byte[] manifest) {
        if (manifest == null) return false;
        try {
            return Boolean.parseBoolean(new Manifest(new ByteArrayInputStream(manifest)).getMainAttributes().getValue(Attributes.Name.MULTI_RELEASE));
        } catch (IOException e) {
            return false; // as JarFile: a manifest it cannot read declares nothing
        }
    }

    /** The N of {@code META-INF/versions/N/...}, written without leading zeros; 0 for any other entry. */
    private static int version(String entry) {
        if (!entry.startsWith(FOLDER)) return 0;
        int end = entry.indexOf('/', FOLDER.length());
        if (end < 0) return 0;
        String n = entry.substring(FOLDER.length(), end);
        return n.matches("[1-9][0-9]{0,8}") ? Integer.parseInt(n) : 0;
    }

    private static String inside(String entry) {
        return entry.substring(entry.indexOf('/', FOLDER.length()) + 1);
    }

    /** Whether the entry is a class file in one of the folders for later Java versions. */
    static boolean isCopy(String entry) {
        return entry.startsWith(FOLDER) && entry.endsWith(".class");
    }

    /**
     * The name the entry goes by: its own, or for the copy that is taken the class's file name outside the folder. Null when it is no class here:
     * a copy that is not taken, or the file a copy stands in for.
     */
    String nameOf(String entry) {
        if (!isCopy(entry)) return taken.containsKey(entry) ? null : entry;
        int version = version(entry);
        if (version == 0) return null;
        String name = inside(entry);
        return Integer.valueOf(version).equals(taken.get(name)) ? name : null;
    }
}
