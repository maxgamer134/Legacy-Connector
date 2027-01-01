package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.*;

import java.io.DataOutput;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A world's level.dat is replaced by a whole file or not at all. */
class WorldFoldersWriteTest {
    private static CompoundTag named(String name) {
        CompoundTag root = new CompoundTag(), data = new CompoundTag();
        data.putString("LevelName", name);
        root.put("Data", data);
        return root;
    }

    private static String name(Path file) throws IOException {
        return NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).getCompound("Data").getString("LevelName");
    }

    @Test
    void theOneBeforeIsKeptAsTheGameKeepsIt(@TempDir Path world) throws IOException {
        Path level = world.resolve("level.dat");
        NbtIo.writeCompressed(named("one"), level);
        WorldFolders.write(named("two"), level);
        assertEquals("two", name(level));
        assertEquals("one", name(world.resolve("level.dat_old")));
        try (var files = Files.list(world)) {
            assertEquals(2, files.count(), "nothing else lies there");
        }
    }

    @Test
    void aWriteThatEndsHalfWayLeavesTheFileAsItWas(@TempDir Path world) throws IOException {
        Path level = world.resolve("level.dat");
        NbtIo.writeCompressed(named("one"), level);
        CompoundTag full = named("two");
        full.put("z", new CompoundTag() {
            @Override
            public void write(DataOutput out) throws IOException {
                throw new IOException("No space left on device");
            }
        });
        assertThrows(IOException.class, () -> WorldFolders.write(full, level));
        assertEquals("one", name(level));
        try (var files = Files.list(world)) {
            assertEquals(1, files.count(), "nothing else lies there");
        }
    }
}
