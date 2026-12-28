package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.storage.SavedDataStorage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The copies of saved data nobody could read: one for each state of the file, and not without end. */
class SavedDataCopiesTest {
    @TempDir
    Path dir;

    private boolean keep(String content) throws Exception {
        Files.writeString(dir.resolve("data.dat"), content);
        return SavedDataFiles.keepCopy(new SavedDataStorage(dir.toFile(), null, RegistryAccess.EMPTY), "data");
    }

    private long copies() throws Exception {
        try (var files = Files.list(dir)) {
            return files.filter(f -> f.getFileName().toString().contains(".damaged-")).count();
        }
    }

    @Test
    void theSameFileIsCopiedOnce() throws Exception {
        for (int start = 0; start < 4; start++) assertTrue(keep("one"));
        assertEquals(1, copies());
        assertTrue(keep("two"));
        assertTrue(keep("one"));
        assertEquals(2, copies());
    }

    @Test
    void aFileThatChangesHasFiveCopiesAtMost() throws Exception {
        for (int start = 1; start <= 12; start++) assertTrue(keep("state " + start));
        assertEquals(5, copies());
        assertEquals("state 1", Files.readString(dir.resolve("data.dat.damaged-1")), "the oldest stay");
        assertEquals("state 12", Files.readString(dir.resolve("data.dat.damaged-5")), "the last is the newest");
    }

    @Test
    void noFileNoCopy() throws Exception {
        assertTrue(SavedDataFiles.keepCopy(new SavedDataStorage(dir.toFile(), null, RegistryAccess.EMPTY), "data"));
        assertEquals(0, copies());
    }
}
