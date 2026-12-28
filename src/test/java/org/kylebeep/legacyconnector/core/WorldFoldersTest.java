package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WorldFoldersTest {
    @TempDir
    Path dir;

    private Path world(String name) throws IOException {
        Path world = Files.createDirectories(dir.resolve("saves").resolve(name).resolve("region")).getParent();
        CompoundTag data = new CompoundTag(), root = new CompoundTag();
        data.putString("LevelName", name);
        data.putInt("GameType", 1);
        root.put("Data", data);
        NbtIo.writeCompressed(root, world.resolve("level.dat"));
        Files.writeString(world.resolve("region").resolve("r.0.0.mca"), "x");
        return world;
    }

    @Test
    void onlyTheShownNameChanges() throws IOException {
        Path world = world("one");
        WorldFolders.rename(dir.resolve("saves").toFile(), "one", "Home");
        CompoundTag data = NbtIo.readCompressed(world.resolve("level.dat"), NbtAccounter.unlimitedHeap()).getCompoundOrEmpty("Data");
        assertEquals("Home", data.getStringOr("LevelName", ""));
        assertEquals(1, data.getIntOr("GameType", 0));
        WorldFolders.rename(dir.resolve("saves").toFile(), "none", "Home");
        assertFalse(Files.exists(dir.resolve("saves").resolve("none")));
    }

    @Test
    void aWorldIsDeletedButNeverTheRunningOneNorAnythingElse() throws IOException {
        File saves = new File(new File(dir.toFile(), "."), "saves");
        Path one = world("one"), two = world("two");
        assertFalse(WorldFolders.delete(saves, "one", one), "it is running");
        assertFalse(WorldFolders.delete(saves, "", null), "all worlds");
        assertFalse(WorldFolders.delete(saves, "../saves", null));
        assertFalse(WorldFolders.delete(saves, "one/region", null));
        assertFalse(WorldFolders.delete(saves, "no\0name", null), "no folder can be called that");
        WorldFolders.rename(saves, "no\0name", "Home");
        assertTrue(Files.exists(one.resolve("region").resolve("r.0.0.mca")));
        assertTrue(WorldFolders.delete(saves, "one", two));
        assertFalse(Files.exists(one));
        assertTrue(Files.exists(two));
        assertTrue(WorldFolders.delete(saves, "one", two), "gone already");
    }
}
