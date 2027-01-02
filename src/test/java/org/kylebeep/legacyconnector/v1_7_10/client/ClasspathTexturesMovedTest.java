package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** An armour texture a jar mod keeps in a folder of its own instead of {@code /armor/} is found by its file name, when only one file has it. */
class ClasspathTexturesMovedTest {
    @Test
    void oneFileOfTheNameIsTaken(@TempDir Path dir) throws IOException {
        Path one = Files.createDirectories(dir.resolve("a/Mod/textures"));
        Path file = Files.createFile(one.resolve("classd_1.png"));
        assertEquals(file, ClasspathTextures.only("classd_1.png", List.of(dir.resolve("a"))));
        assertNull(ClasspathTextures.only("classd_2.png", List.of(dir.resolve("a"))));

        Files.createFile(Files.createDirectories(dir.resolve("b/other")).resolve("classd_1.png"));
        assertNull(ClasspathTextures.only("classd_1.png", List.of(dir.resolve("a"), dir.resolve("b"))));
    }
}
