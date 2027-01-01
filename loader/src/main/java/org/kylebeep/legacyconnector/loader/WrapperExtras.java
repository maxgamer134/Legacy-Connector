package org.kylebeep.legacyconnector.loader;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** What a wrapper download carries beside the mod that is loaded from it: a resources folder, and folders of classes for minecraft.jar. */
final class WrapperExtras {
    private static final Pattern RESOURCE = Pattern.compile("(?i)(?:[^/]+/)?resources/.+[^/]");

    private WrapperExtras() {}

    /** The number of files in the download's {@code resources/} folder (at its top or one folder down), which its readme asks the player to copy. */
    static int resourceFiles(Path archive) {
        int found = 0;
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            for (var en = zip.entries(); en.hasMoreElements(); ) {
                ZipEntry e = en.nextElement();
                if (!e.isDirectory() && !e.getName().startsWith("__MACOSX/") && RESOURCE.matcher(e.getName()).matches()) found++;
            }
        } catch (IOException | RuntimeException e) {
            return 0;
        }
        return found;
    }

    /** The top folders of the download that hold loose classes, each with their number ("jar-patch/ (8 classes)"): no part of the mod taken from it. */
    static List<String> classFolders(Path archive) {
        TreeMap<String, Integer> folders = new TreeMap<>();
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            for (var en = zip.entries(); en.hasMoreElements(); ) {
                String n = en.nextElement().getName();
                int slash = n.indexOf('/');
                if (n.endsWith(".class") && slash > 0 && !n.startsWith("__MACOSX/") && !n.startsWith("META-INF/")) folders.merge(n.substring(0, slash + 1), 1, Integer::sum);
            }
        } catch (IOException | RuntimeException e) {
            return List.of();
        }
        return folders.entrySet().stream().map(e -> e.getKey() + " (" + e.getValue() + " classes)").toList();
    }
}
