package legacyconnector.v1_12_2.net.minecraft.client.resources;

import com.google.common.base.Splitter;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** A resource pack in a zip file. */
public class FileResourcePack extends AbstractResourcePack implements java.io.Closeable {
    public static final Splitter ENTRY_NAME_SPLITTER = Splitter.on('/').omitEmptyStrings().limit(3);
    private ZipFile resourcePackZipFile;

    /** The layer's state, kept out of the declared fields (mods find 1.12's by type). */
    private static final class Mcc {
        /** The domains of packs whose zip is open: lookups ask for them each time, and an open zip does not change. */
        static final java.util.Map<FileResourcePack, Set<String>> DOMAINS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    }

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
        ZipEntry entry = kept == null ? null : zip.getEntry(kept);
        String written = entry == null ? org.kylebeep.legacyconnector.compat.jdk.ResourceCompat.written(name) : null;
        if (written != null) entry = zip.getEntry(written);
        if (entry == null) entry = zip.getEntry(name);
        if (entry == null) throw new FileNotFoundException(resourcePackFile + ":" + name);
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

    @Override
    public Set<String> getResourceDomains() {
        Set<String> known = Mcc.DOMAINS.get(this);
        if (known != null) return new HashSet<>(known);
        Set<String> out = new HashSet<>();
        try {
            var entries = getResourcePackZipFile().entries();
            while (entries.hasMoreElements()) {
                String name = entries.nextElement().getName();
                if (!name.startsWith("assets/")) continue;
                var parts = ENTRY_NAME_SPLITTER.splitToList(name);
                if (parts.size() > 1) {
                    String domain = parts.get(1);
                    if (domain.equals(domain.toLowerCase(java.util.Locale.ROOT))) out.add(domain);
                    else logNameNotLowercase(domain);
                }
            }
            Mcc.DOMAINS.put(this, Set.copyOf(out));
        } catch (IOException e) {
            // an unreadable pack has no domains
        }
        return out;
    }

    @Override
    public synchronized void close() throws IOException {
        Mcc.DOMAINS.remove(this);
        if (resourcePackZipFile != null) {
            resourcePackZipFile.close();
            resourcePackZipFile = null;
        }
    }
}
