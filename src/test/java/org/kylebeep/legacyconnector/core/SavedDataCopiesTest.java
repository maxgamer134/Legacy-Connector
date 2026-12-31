package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The copies of saved data nobody could read: one for each state of the file, and not without end. */
class SavedDataCopiesTest {
    @TempDir
    Path dir;

    /** Reading a file queues a clean-up of the folder too: it fails once the folder is gone, in whichever test waits for the IO worker next. */
    @AfterEach
    void finishFileWork() {
        net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
    }

    private boolean keep(String content) throws Exception {
        Files.writeString(dir.resolve("data.dat"), content);
        return SavedDataFiles.keepCopy(new DimensionDataStorage(dir.toFile(), null, RegistryAccess.EMPTY), "data");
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

    /** A file of the layer's own: no copy is replaced, however many there are. */
    @Test
    void aFileOfTheLayerKeepsEveryCopy() throws Exception {
        Path file = dir.resolve("legacyconnector_units.dat");
        for (int start = 1; start <= 12; start++) {
            Files.writeString(file, "state " + start);
            for (int again = 0; again < 2; again++) assertTrue(SavedDataFiles.keepCopy(file));
        }
        assertEquals(12, copies());
        for (int start = 1; start <= 12; start++) assertEquals("state " + start, Files.readString(dir.resolve("legacyconnector_units.dat.damaged-" + start)));
    }

    private static final class Said extends net.minecraft.world.level.saveddata.SavedData {
        String said = "";

        static Factory<Said> factory() {
            return new Factory<>(Said::new, (tag, registries) -> {
                if (!tag.contains("Said")) throw new IllegalStateException("not this kind of data");
                Said out = new Said();
                out.said = tag.getString("Said");
                return out;
            }, null);
        }

        @Override
        public net.minecraft.nbt.CompoundTag save(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
            tag.putString("Said", said);
            return tag;
        }
    }

    private DimensionDataStorage storage() {
        return new DimensionDataStorage(dir.toFile(), null, RegistryAccess.EMPTY);
    }

    private void say(DimensionDataStorage storage, String what) {
        Said data = SavedDataFiles.open(storage, Said.factory(), "data");
        data.said = what;
        data.setDirty();
        storage.save();
        net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
    }

    /** Cut short, or read by the game and refused by the reader. */
    @Test
    void damagedDataIsCopiedBeforeNewDataIsSaved() throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        say(storage(), "one");
        byte[] whole = Files.readAllBytes(dir.resolve("data.dat"));
        assertEquals("one", SavedDataFiles.open(storage(), Said.factory(), "data").said);
        assertEquals(0, copies(), "a file that can be read has none");
        byte[] cut = java.util.Arrays.copyOf(whole, whole.length / 2);
        Files.write(dir.resolve("data.dat"), cut);
        say(storage(), "two");
        org.junit.jupiter.api.Assertions.assertArrayEquals(cut, Files.readAllBytes(dir.resolve("data.dat.damaged-1")));
        assertEquals("two", SavedDataFiles.open(storage(), Said.factory(), "data").said);
        net.minecraft.nbt.NbtIo.writeCompressed(new net.minecraft.nbt.CompoundTag(), dir.resolve("data.dat"));
        byte[] other = Files.readAllBytes(dir.resolve("data.dat"));
        say(storage(), "three");
        org.junit.jupiter.api.Assertions.assertArrayEquals(other, Files.readAllBytes(dir.resolve("data.dat.damaged-2")));
        assertEquals("three", SavedDataFiles.open(storage(), Said.factory(), "data").said);
    }

    /** No copy could be made (here something else has its name): the damaged file stays, and all who ask in this session get the same data. */
    @Test
    void withoutACopyTheFileStays() throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        Files.writeString(dir.resolve("data.dat"), "cut short");
        Files.createDirectories(dir.resolve("data.dat.damaged-1.part/full"));
        var storage = storage();
        say(storage, "one");
        assertEquals("one", SavedDataFiles.open(storage, Said.factory(), "data").said);
        assertEquals("cut short", Files.readString(dir.resolve("data.dat")));
    }

    @Test
    void noFileNoCopy() throws Exception {
        assertTrue(SavedDataFiles.keepCopy(new DimensionDataStorage(dir.toFile(), null, RegistryAccess.EMPTY), "data"));
        assertEquals(0, copies());
    }
}
