package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;

/** A held jar is what Windows refuses to replace; other systems take the first move, so this proves something on Windows only. */
class FileReplaceTest {
    @TempDir(cleanup = CleanupMode.NEVER)
    Path dir;

    private static Path jar(Path file, String entry) throws IOException {
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(file))) {
            out.putNextEntry(new ZipEntry(entry));
        }
        return file;
    }

    private static boolean holds(Path jar, String entry) throws IOException {
        try (FileSystem fs = FileSystems.newFileSystem(jar)) {
            return Files.exists(fs.getPath("/" + entry));
        }
    }

    @Test
    void replacesAJarOpenAsAFileSystem() throws IOException {
        Path target = jar(dir.resolve("a.jar"), "old");
        try (FileSystem held = FileSystems.newFileSystem(target)) {
            FileReplace.replace(jar(dir.resolve("a.jar.tmp"), "new"), target);
        }
        assertEquals(true, holds(target, "new"));
        assertFalse(Files.exists(dir.resolve("a.jar.tmp")));
    }

    @Test
    void replacesAMappedJar() throws IOException {
        Path target = jar(dir.resolve("b.jar"), "old");
        MappedByteBuffer map;
        try (FileChannel channel = FileChannel.open(target)) {
            map = channel.map(FileChannel.MapMode.READ_ONLY, 0, channel.size());
        }
        FileReplace.replace(jar(dir.resolve("b.jar.tmp"), "new"), target);
        assertEquals(true, holds(target, "new"));
        assertEquals('P', map.get(0));
    }

    @Test
    void writesAJarThatWasNotThere() throws IOException {
        Path target = dir.resolve("c.jar");
        FileReplace.replace(jar(dir.resolve("c.jar.tmp"), "new"), target);
        assertEquals(true, holds(target, "new"));
    }
}
