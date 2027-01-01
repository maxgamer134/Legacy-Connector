package legacyconnector.v1_7_10.net.minecraft.client.resources;

import java.io.Closeable;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipFile;

/** A pack in a zip or jar file. */
public class FileResourcePack extends AbstractResourcePack implements Closeable {
    private ZipFile resourcePackZipFile;

    public FileResourcePack(File file) {
        super(file);
    }

    /** Opened at the first use; mods and their mixins take the open file from here. */
    private synchronized ZipFile getResourcePackZipFile() throws IOException {
        if (resourcePackZipFile == null) resourcePackZipFile = org.kylebeep.legacyconnector.core.TranslatedJars.open(resourcePackFile); // a class-only translation reads its unchanged files from the installed jar
        return resourcePackZipFile;
    }

    @Override
    protected InputStream getInputStreamByName(String name) throws IOException {
        ZipFile zip = getResourcePackZipFile();
        // the loader rewrites a mod's models and block states for the game and keeps what the mod wrote beside them
        String kept = org.kylebeep.legacyconnector.compat.jdk.ResourceCompat.original(name);
        var entry = kept == null ? null : zip.getEntry(kept);
        String written = entry == null ? org.kylebeep.legacyconnector.compat.jdk.ResourceCompat.written(name) : null;
        if (written != null) entry = zip.getEntry(written);
        if (entry == null) entry = zip.getEntry(name);
        if (entry == null) throw new FileNotFoundException(name);
        return zip.getInputStream(entry);
    }

    @Override
    public boolean hasResourceName(String name) {
        try {
            String kept = org.kylebeep.legacyconnector.compat.jdk.ResourceCompat.original(name);
            return getResourcePackZipFile().getEntry(name) != null || kept != null && getResourcePackZipFile().getEntry(kept) != null;
        } catch (IOException e) {
            return false;
        }
    }

    public Set getResourceDomains() {
        Set<String> domains = new HashSet<>();
        try {
            var entries = getResourcePackZipFile().entries();
            while (entries.hasMoreElements()) {
                String name = entries.nextElement().getName();
                if (!name.startsWith("assets/")) continue;
                String[] parts = name.split("/");
                if (parts.length > 2 && !parts[1].isEmpty() && parts[1].equals(parts[1].toLowerCase(java.util.Locale.ROOT))) domains.add(parts[1]);
            }
        } catch (IOException ignored) {
            // an unreadable file has no domains
        }
        return domains;
    }

    @Override
    public synchronized void close() throws IOException {
        if (resourcePackZipFile != null) {
            resourcePackZipFile.close();
            resourcePackZipFile = null;
        }
    }
}
