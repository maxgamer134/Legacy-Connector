package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The folders {@code SaveHandler.<init>} of 1.7.10 and 1.12.2 made, and a MapStorage over one that writes into them. */
class SaveHandlerFoldersTest {
    @TempDir
    Path saves;

    @BeforeAll
    static void boot() throws Exception {
        LayerSavedDataTest.bootstrap();
    }

    private List<String> in(String world) throws Exception {
        try (var files = Files.list(saves.resolve(world))) {
            return files.map(f -> f.getFileName().toString()).sorted().toList();
        }
    }

    @Test
    void ofTheLaterVersion() throws Exception {
        var handler = new legacyconnector.v1_12_2.net.minecraft.world.storage.SaveHandler(saves.toFile(), "fresh", true, null);
        assertEquals(List.of("data", "playerdata"), in("fresh"));
        assertEquals("fresh", handler.getWorldDirectoryName());
        assertEquals(new File(saves.toFile(), "fresh"), handler.getWorldDirectory());
        new legacyconnector.v1_12_2.net.minecraft.world.storage.SaveHandler(saves.toFile(), "shared", false, null);
        assertEquals(List.of("data"), in("shared"));

        var data = new LayerSavedDataTest.New("seasons");
        data.day = 4;
        data.markDirty();
        var storage = new legacyconnector.v1_12_2.net.minecraft.world.storage.MapStorage(handler);
        storage.setData("seasons", data);
        storage.saveAllData();
        assertTrue(Files.isRegularFile(saves.resolve("fresh/data/seasons.dat")));
        assertFalse(data.isDirty());
    }

    @Test
    void ofTheOlderVersion() throws Exception {
        var handler = new legacyconnector.v1_7_10.net.minecraft.world.storage.SaveHandler(saves.toFile(), "fresh", true);
        assertEquals(List.of("data", "playerdata"), in("fresh"));
        assertEquals("fresh", handler.getWorldDirectoryName());
        new legacyconnector.v1_7_10.net.minecraft.world.storage.SaveFormatOld(saves.toFile()).getSaveLoader("shared", false);
        assertEquals(List.of("data"), in("shared"));
        new legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.AnvilSaveHandler(saves.toFile(), "anvil", true);
        assertEquals(List.of("data", "playerdata"), in("anvil"));
    }
}
