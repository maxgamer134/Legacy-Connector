package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod's saved data that it cannot read: the game takes it for missing, and the mod's new data is written over it. A copy of the file stays. */
class UnreadSavedData1201Test {
    @TempDir
    Path dir;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @AfterEach
    void finishFileWork() {
        net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
    }

    private static final class Mine extends SavedData {
        private int value;

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            tag.putInt("value", value);
            return tag;
        }
    }

    private DimensionDataStorage storage() {
        return new DimensionDataStorage(dir.toFile(), null, RegistryAccess.EMPTY);
    }

    private void saved(int value) throws Exception {
        CompoundTag root = new CompoundTag(), data = new CompoundTag();
        data.putInt("value", value);
        root.put("data", data);
        NbtIo.writeCompressed(root, dir.resolve("mine.dat"));
    }

    private static Mine fails(CompoundTag tag) {
        throw new IllegalStateException("cannot read");
    }

    private static int value(Path file) throws Exception {
        return NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).getCompound("data").getInt("value");
    }

    private long files() throws Exception {
        try (var list = Files.list(dir)) {
            return list.count();
        }
    }

    @Test
    void theOldFileIsKeptBesideTheNewOne() throws Exception {
        saved(5);
        var storage = storage();
        Mine mine = MiscCompat.computeIfAbsent(storage, UnreadSavedData1201Test::fails, Mine::new, "mine");
        assertSame(mine, MiscCompat.computeIfAbsent(storage, UnreadSavedData1201Test::fails, Mine::new, "mine"));
        mine.value = 1;
        mine.setDirty();
        storage.save();
        finishFileWork();
        assertEquals(1, value(dir.resolve("mine.dat")));
        assertEquals(5, value(dir.resolve("mine.dat.damaged-1")));
    }

    @Test
    void theSameForAModThatSetsItItself() throws Exception {
        saved(5);
        var storage = storage();
        for (int i = 0; i < 3; i++) assertNull(RoundCompat.getSavedData(storage, UnreadSavedData1201Test::fails, "mine"));
        assertEquals(5, value(dir.resolve("mine.dat.damaged-1")));
        assertEquals(2, files());
    }

    @Test
    void dataThatIsNotThereOrReadsWellLeavesNoCopy() throws Exception {
        assertNull(RoundCompat.getSavedData(storage(), UnreadSavedData1201Test::fails, "mine"));
        assertEquals(0, files());
        saved(5);
        Mine mine = MiscCompat.computeIfAbsent(storage(), tag -> {
            Mine read = new Mine();
            read.value = tag.getInt("value");
            return read;
        }, Mine::new, "mine");
        assertEquals(5, mine.value);
        assertEquals(1, files());
    }

    /** One task that throws would stop every later one of the chain the game saves with. */
    @Test
    void aTaskThatFailsStopsNoLaterOne() {
        var ran = new java.util.concurrent.atomic.AtomicInteger();
        Runnable[] tasks = {() -> {
            throw new java.io.UncheckedIOException(new java.nio.file.NoSuchFileException("gone"));
        }, ran::incrementAndGet};
        for (Runnable task : tasks) net.neoforged.neoforge.common.IOUtilities.withIOWorker(org.kylebeep.legacyconnector.core.SavedDataFiles.contained(task));
        net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
        assertEquals(1, ran.get());
    }
}
