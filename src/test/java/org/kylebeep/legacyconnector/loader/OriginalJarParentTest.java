package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import cpw.mods.jarhandling.SecureJar;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.neoforged.neoforgespi.locating.IModFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A mod read from two files names the installed one as the file it comes from, so nothing takes the translated jar for all of it. */
class OriginalJarParentTest {
    @Test
    void aModReadFromTwoFilesNamesTheInstalledOne(@TempDir Path dir) throws Exception {
        Path translated = jar(dir.resolve("mod-0123.jar"), "a/A.class"), original = jar(dir.resolve("The Mod 1.0.jar"), "assets/a/textures/blocks/a.png");
        IModFile file = IModFile.create(SecureJar.from(translated), f -> null);
        assertNull(file.getDiscoveryAttributes().parent());
        var before = file.getDiscoveryAttributes();

        OriginalJarParent.name(file, original);

        IModFile parent = file.getDiscoveryAttributes().parent();
        assertNotNull(parent);
        assertEquals(original, parent.getFilePath());
        assertEquals("The Mod 1.0.jar", parent.getFileName());
        assertSame(before.reader(), file.getDiscoveryAttributes().reader());
        assertSame(before.locator(), file.getDiscoveryAttributes().locator());
        // who goes up to the outermost file finds the same mod there
        assertNull(parent.getDiscoveryAttributes().parent());
        assertSame(file.getSecureJar(), parent.getSecureJar());
        assertSame(file.getModFileInfo(), parent.getModFileInfo());
        assertEquals(translated, file.getFilePath());
    }

    private static Path jar(Path path, String entry) throws Exception {
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(path))) {
            out.putNextEntry(new ZipEntry(entry));
            out.write(1);
        }
        return path;
    }
}
