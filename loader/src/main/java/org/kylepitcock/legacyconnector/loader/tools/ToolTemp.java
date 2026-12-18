package org.kylepitcock.legacyconnector.loader.tools;

import org.kylepitcock.legacyconnector.loader.LoaderFlags;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;

/**
 * Temporary folders of the offline tools (gap analyzers, offline check). They go under one root, {@code -Dlegacyconnector.tmp=<dir>} (default
 * {@code java.io.tmpdir}; the Gradle property {@code -PlcTmp} or the environment variable {@code LEGACYCONNECTOR_TMP} sets it), and are deleted when the
 * JVM ends, after a normal end, an exception out of {@code main} or {@code System.exit}, unless {@code -Dlegacyconnector.tmp.keep=true}. A tool run
 * translates hundreds of jars into them, so a folder left behind costs gigabytes.
 */
public final class ToolTemp {
    private static final List<Path> CREATED = new ArrayList<>();
    private static boolean hooked;

    private ToolTemp() {}

    /** The folder the temporary folders go in, created when missing. */
    public static Path root() throws IOException {
        String set = LoaderFlags.TOOL_TMP.get();
        Path root = set != null && !set.isBlank() ? Path.of(set) : Path.of(System.getProperty("java.io.tmpdir"));
        return Files.createDirectories(root.toAbsolutePath());
    }

    /** A new folder under {@link #root()}, deleted when the JVM ends (unless kept). */
    public static synchronized Path createDirectory(String prefix) throws IOException {
        Path dir = Files.createTempDirectory(root(), prefix);
        CREATED.add(dir);
        if (!hooked) {
            hooked = true;
            Runtime.getRuntime().addShutdownHook(new Thread(ToolTemp::cleanup, "tool-temp-cleanup"));
        }
        return dir;
    }

    /** Deletes the folders made so far (the shutdown hook calls it; a tool may call it earlier). Returns the number of files it could not delete. */
    public static synchronized int cleanup() {
        if (CREATED.isEmpty()) return 0;
        if (LoaderFlags.TOOL_TMP_KEEP.on()) {
            System.out.println("kept temporary folders (-Dlegacyconnector.tmp.keep): " + CREATED);
            CREATED.clear();
            return 0;
        }
        int left = 0;
        for (Path dir : CREATED) left += deleteTree(dir);
        if (left > 0) System.out.println("temporary folders: " + left + " file(s) could not be deleted under " + CREATED);
        CREATED.clear();
        return left;
    }

    /** Deletes a folder and everything in it, best effort; returns the number of entries it could not delete. */
    public static int deleteTree(Path dir) {
        if (!Files.exists(dir)) return 0;
        int[] left = {0};
        try {
            Files.walkFileTree(dir, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    try {
                        Files.delete(file);
                    } catch (IOException e) {
                        left[0]++;
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException e) {
                    left[0]++;
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path d, IOException e) {
                    try {
                        Files.delete(d);
                    } catch (IOException x) {
                        left[0]++;
                    }
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            left[0]++;
        }
        return left[0];
    }
}
