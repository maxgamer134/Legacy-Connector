package org.kylebeep.legacyconnector.loader;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.jar.Manifest;
import net.neoforged.fml.jarcontents.JarContents;
import net.neoforged.fml.jarcontents.JarResource;
import net.neoforged.fml.jarcontents.JarResourceVisitor;

/**
 * Files of the user's jar under the names the translation gave them (class-only cache, docs/wiki/Development.md): a translation that only
 * renamed a file (1.7.10 asset folders written in lower case) leaves it out and lists {@code name -> original name}. This view answers the
 * new name with the original's file; the address of a file is the one inside the user's jar, so it opens like any other jar resource.
 * Nothing is extracted or copied.
 */
final class RenamedContents implements JarContents {
    private final JarContents original;
    private final TreeMap<String, String> files; // new name -> name in the user's jar, sorted so a folder is one range

    RenamedContents(JarContents original, Map<String, String> files) {
        this.original = original;
        this.files = new TreeMap<>(files);
    }

    private String source(String name) {
        String source = files.get(name);
        return source != null ? source : files.get(normalize(name));
    }

    /** Forward slashes, none at the start, the end or twice: the spelling FML's own views accept (its helper is not public). */
    private static String normalize(String name) {
        StringBuilder out = new StringBuilder(name.length());
        for (String part : name.split("[/\\\\]+")) {
            if (part.isEmpty()) continue;
            if (!out.isEmpty()) out.append('/');
            out.append(part);
        }
        return out.toString();
    }

    @Override
    public Optional<String> getChecksum() {
        return original.getChecksum();
    }

    @Override
    public Path getPrimaryPath() {
        return original.getPrimaryPath();
    }

    @Override
    public Collection<Path> getContentRoots() {
        return List.of(); // the user's jar is already named by the view of its unrenamed files
    }

    @Override
    public JarResource get(String name) {
        String source = source(name);
        return source == null ? null : original.get(source);
    }

    @Override
    public Optional<URI> findFile(String name) {
        String source = source(name);
        return source == null ? Optional.empty() : original.findFile(source);
    }

    @Override
    public InputStream openFile(String name) throws IOException {
        String source = source(name);
        return source == null ? null : original.openFile(source);
    }

    @Override
    public byte[] readFile(String name) throws IOException {
        String source = source(name);
        return source == null ? null : original.readFile(source);
    }

    @Override
    public boolean containsFile(String name) {
        return source(name) != null;
    }

    @Override
    public Manifest getManifest() {
        return new Manifest();
    }

    @Override
    public void visitContent(String folder, JarResourceVisitor visitor) {
        String prefix = normalize(folder);
        if (!prefix.isEmpty()) prefix += "/";
        for (var e : files.tailMap(prefix, true).entrySet()) {
            if (!e.getKey().startsWith(prefix)) break;
            JarResource resource = original.get(e.getValue());
            if (resource != null) visitor.visit(e.getKey(), resource);
        }
    }

    @Override
    public void close() throws IOException {
        original.close();
    }

    @Override
    public String toString() {
        return "renamed files of " + original;
    }
}
