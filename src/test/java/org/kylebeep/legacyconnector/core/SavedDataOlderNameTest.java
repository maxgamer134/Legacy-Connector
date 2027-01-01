package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * A mod that names its data after a class of the game, in a world of the original game that was played with a build which told mods the relocated names: the
 * original's file has the name the mod asks for now, and the state from before the first start here. The later one is used, the original's is kept.
 */
class SavedDataOlderNameTest {
    private static final List<String> NAMES = List.of("net.minecraft.entity.Entity", "net.minecraft.entity.Entity$1"); // the second is no name for a file here
    private static final List<String> VERSIONS = List.of("1.7.10", "1.12.2");

    @TempDir
    Path dir;

    public static class Old extends legacyconnector.v1_7_10.net.minecraft.world.WorldSavedData {
        int steps;

        public Old(String name) {
            super(name);
        }

        @Override
        public void readFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
            steps = tag.getInteger("steps");
        }

        @Override
        public void writeToNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
            tag.setInteger("steps", steps);
        }
    }

    public static class New extends legacyconnector.v1_12_2.net.minecraft.world.storage.WorldSavedData {
        int steps;

        public New(String name) {
            super(name);
        }

        @Override
        public void readFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
            steps = tag.getInteger("steps");
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound writeToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
            tag.setInteger("steps", steps);
            return tag;
        }
    }

    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    @BeforeEach
    void bothVersions() {
        LayerSavedData.installed = v -> true;
    }

    @AfterEach
    void finish() {
        LayerSavedData.installed = LegacyMods::hasFamily;
        net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
    }

    private static DimensionDataStorage world(Path folder) throws Exception {
        Files.createDirectories(folder);
        return new DimensionDataStorage(folder.toFile(), net.minecraft.util.datafix.DataFixers.getDataFixer(), net.minecraft.core.RegistryAccess.EMPTY);
    }

    /** What a mod of that version reads at the next start, or -1. */
    private static int read(Path folder, String version, String name) throws Exception {
        if (version.equals("1.7.10")) {
            return legacyconnector.v1_7_10.net.minecraft.world.World.mcc$storage(world(folder)).loadData(Old.class, name) instanceof Old o ? o.steps : -1;
        }
        return legacyconnector.v1_12_2.net.minecraft.world.storage.MapStorage.mcc$view(world(folder)).getOrLoadData(New.class, name) instanceof New n ? n.steps : -1;
    }

    /** Writes what an earlier build did: the data under the relocated name. */
    private static Path later(Path folder, String version, String name, int steps) throws Exception {
        String older = "legacyconnector.v" + version.replace('.', '_') + "." + name;
        var storage = world(folder);
        if (version.equals("1.7.10")) {
            Old data = new Old(older);
            data.steps = steps;
            data.markDirty();
            legacyconnector.v1_7_10.net.minecraft.world.World.mcc$storage(storage).setData(older, data);
        } else {
            New data = new New(older);
            data.steps = steps;
            data.markDirty();
            legacyconnector.v1_12_2.net.minecraft.world.storage.MapStorage.mcc$view(storage).setData(older, data);
        }
        storage.save();
        net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
        Path file = folder.resolve(SavedDataFiles.file(older) + ".dat");
        assertTrue(NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).contains("DataVersion"));
        return file;
    }

    private static byte[] original(Path file, int steps) throws Exception {
        CompoundTag root = new CompoundTag(), data = new CompoundTag();
        data.putInt("steps", steps);
        root.put("data", data);
        NbtIo.writeCompressed(root, file);
        return Files.readAllBytes(file);
    }

    private interface Check {
        void of(Path folder, String version, String name, Path file) throws Exception;
    }

    private void each(Check check) throws Exception {
        for (String version : VERSIONS) {
            for (String name : NAMES) {
                Path folder = dir.resolve(version + NAMES.indexOf(name));
                Files.createDirectories(folder);
                check.of(folder, version, name, folder.resolve(SavedDataFiles.file(name) + ".dat"));
            }
        }
    }

    @Test
    void theLaterOneIsUsedAndTheOriginalsIsKept() throws Exception {
        each((folder, version, name, file) -> {
            Path older = later(folder, version, name, 7);
            byte[] first = original(folder.resolve(name + ".dat"), 3);
            assertEquals(7, read(folder, version, name), version + " " + name);
            assertEquals(7, read(folder, version, name), "and again");
            assertFalse(Files.exists(older));
            Path kept = name.contains("$") ? folder.resolve(name + ".dat") : folder.resolve(file.getFileName() + ".original-1");
            assertArrayEquals(first, Files.readAllBytes(kept));
            // the original's own file is the kept one where the layer's has another name
            assertFalse(Files.exists(folder.resolve(file.getFileName() + (name.contains("$") ? ".original-1" : ".original-2"))));
        });
    }

    /** A build in between copied the original's file to the layer's name already. */
    @Test
    void theCopyOfTheOriginalsIsReplacedToo() throws Exception {
        each((folder, version, name, file) -> {
            later(folder, version, name, 7);
            byte[] first = original(file, 3);
            assertEquals(7, read(folder, version, name), version + " " + name);
            assertArrayEquals(first, Files.readAllBytes(folder.resolve(file.getFileName() + ".original-1")));
        });
    }

    /** The game stopped while the original's file was copied, or after that and before the later one took its name. */
    @Test
    void aStartThatWasCutOffGoesOn() throws Exception {
        each((folder, version, name, file) -> {
            later(folder, version, name, 7);
            byte[] first = original(file, 3);
            Path half = folder.resolve(file.getFileName() + ".original.part"), copy = folder.resolve(file.getFileName() + ".original-1");
            Files.write(half, java.util.Arrays.copyOf(first, first.length / 2));
            if (name.contains("$")) Files.write(copy, first);
            assertEquals(7, read(folder, version, name), version + " " + name);
            assertArrayEquals(first, Files.readAllBytes(copy));
            assertFalse(Files.exists(folder.resolve(file.getFileName() + ".original-2")), "one copy is enough");
        });
    }

    /** Another original's file was kept before: both stay. */
    @Test
    void noKeptFileIsReplaced() throws Exception {
        each((folder, version, name, file) -> {
            later(folder, version, name, 7);
            byte[] first = original(file, 3);
            Path kept = folder.resolve(file.getFileName() + ".original-1");
            Files.writeString(kept, "another");
            assertEquals(7, read(folder, version, name), version + " " + name);
            assertEquals("another", Files.readString(kept));
            assertArrayEquals(first, Files.readAllBytes(folder.resolve(file.getFileName() + ".original-2")));
        });
    }

    /** What was saved under today's name is the newest there is, and without a later file the original's is read. */
    @Test
    void todaysFileStaysAndTheOriginalsAloneIsRead() throws Exception {
        each((folder, version, name, file) -> {
            original(folder.resolve(name + ".dat"), 3);
            assertEquals(3, read(folder, version, name), version + " " + name);
            Files.delete(folder.resolve(name + ".dat"));
            Files.deleteIfExists(file);
            Path older = later(folder, version, name, 9);
            Files.move(older, file);
            later(folder, version, name, 7);
            assertEquals(9, read(folder, version, name));
            assertTrue(Files.exists(older));
        });
    }
}
