package org.kylebeep.legacyconnector.compat.jdk;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A folder put together with Windows' File.separator, looked up in a jar: Java 8 found it. */
class ModJarBackslashTest {
    @Test
    void aBackslashSeparatesInAJar(@TempDir Path dir) throws IOException {
        Path jar = dir.resolve("mod.jar");
        try (var out = new ZipOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new ZipEntry("assets/m/defaultConfigs/textures/eyes/a.png"));
            out.write(1);
        }
        try (FileSystem fs = FileSystems.newFileSystem(jar)) {
            assertTrue(Files.exists(ModJarFiles.getPath(fs, "/assets/m/defaultConfigs\\textures\\eyes")));
            assertTrue(Files.exists(ModJarFiles.getPath(fs, "/assets/m", "defaultConfigs\\textures")));
        }
    }
}
