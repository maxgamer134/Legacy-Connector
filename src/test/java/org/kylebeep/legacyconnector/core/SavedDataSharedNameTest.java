package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Saved data both versions of a mod name alike, in the case of the mod's title and not of its id ({@code BloodMagic-SoulNetworks}). */
class SavedDataSharedNameTest {
    private static final String NAME = "TwoMagics-Networks";
    @TempDir
    Path world;

    /** Reading a file queues a clean-up of the folder too: it fails once the folder is gone, in whichever test waits for the IO worker next. */
    @AfterEach
    void finishFileWork() {
        net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
    }
    private java.util.function.Predicate<String> before;

    @BeforeEach
    void installed() {
        before = SavedDataFiles.modern;
        with(true);
    }

    @AfterEach
    void restore() {
        SavedDataFiles.modern = before;
        SavedDataFiles.MODERN_PREFIX.clear();
    }

    private static void with(boolean modernCopy) {
        SavedDataFiles.modern = id -> modernCopy && id.equals("twomagics");
        SavedDataFiles.MODERN_PREFIX.clear();
    }

    private void save(String folder, String file, String content) throws Exception {
        CompoundTag root = net.minecraft.nbt.TagParser.parseTag(content);
        Files.createDirectories(world.resolve(folder));
        NbtIo.writeCompressed(root, world.resolve(folder).resolve(file));
    }

    private boolean there(String file) {
        return Files.exists(world.resolve(file));
    }

    @Test
    void theLegacyModKeepsApartFromTheModernOne() {
        assertEquals("legacy_" + NAME, SavedDataFiles.file(NAME));
        assertEquals("OtherMod-Networks", SavedDataFiles.file("OtherMod-Networks"));
        with(false);
        assertEquals(NAME, SavedDataFiles.file(NAME));
    }

    @Test
    void whatTheLegacyModSavedBeforeStaysItsOwn() throws Exception {
        save("data", NAME + ".dat", "{DataVersion:3955,data:{data:{networkData:[{lp:5}]},legacyconnector_layer:\"1.12.2\"}}");
        save("DIM-1/data", NAME + ".dat", "{data:{networkData:[{lp:6}]}}"); // Forge 1.12.2's own file
        save("dimensions/a/b/data", NAME + ".dat", "{DataVersion:3465,data:{networkData:[{lp:7}]}}"); // the modern mod's
        save("data", "OtherMod.dat", "{DataVersion:3955,data:{data:{},legacyconnector_layer:\"1.12.2\"}}");
        SavedDataFiles.adoptShared(world);
        assertTrue(there("data/legacy_" + NAME + ".dat"));
        assertFalse(there("data/" + NAME + ".dat"), "the modern mod starts its own");
        assertTrue(there("DIM-1/data/legacy_" + NAME + ".dat"));
        assertTrue(there("dimensions/a/b/data/" + NAME + ".dat"));
        assertFalse(there("dimensions/a/b/data/legacy_" + NAME + ".dat"));
        assertTrue(there("data/OtherMod.dat"));
    }

    /** Each file gets its new name in one step, and nothing in it changes: what a start did not come to is done by the next, and taken back when the newer copy goes. */
    @Test
    void aStartThatEndedHalfWayIsContinuedOrTakenBack() throws Exception {
        String mine = "{DataVersion:3955,data:{data:{networkData:[{lp:5}]},legacyconnector_layer:\"1.12.2\"}}";
        for (boolean goes : new boolean[] {false, true}) {
            String data = goes ? "dimensions/a/b/data" : "data";
            save(data, "legacy_" + NAME + ".dat", mine); // the first start came as far as this one
            save(data, NAME + "2.dat", mine);
            byte[] first = Files.readAllBytes(world.resolve(data + "/legacy_" + NAME + ".dat")), second = Files.readAllBytes(world.resolve(data + "/" + NAME + "2.dat"));
            with(!goes);
            SavedDataFiles.adoptShared(world);
            SavedDataFiles.migrate(new DimensionDataStorage(world.resolve(data).toFile(), null, RegistryAccess.EMPTY));
            String prefix = goes ? "" : "legacy_";
            org.junit.jupiter.api.Assertions.assertArrayEquals(first, Files.readAllBytes(world.resolve(data + "/" + prefix + NAME + ".dat")));
            org.junit.jupiter.api.Assertions.assertArrayEquals(second, Files.readAllBytes(world.resolve(data + "/" + prefix + NAME + "2.dat")));
            assertFalse(there(data + "/" + (goes ? "legacy_" : "") + NAME + ".dat"));
            assertFalse(there(data + "/" + (goes ? "legacy_" : "") + NAME + "2.dat"));
        }
    }

    @Test
    void aFileOfABuildWithoutTheMarkIsTheLegacyMods() throws Exception {
        save("data", NAME + ".dat", "{DataVersion:3955,data:{data:{networkData:[{lp:5}]}}}");
        save("DIM1/data", NAME + ".dat", "{DataVersion:3955,data:{data:{lp:5},more:1}}"); // a modern mod's
        save("DIM-1/data", "twomagics-Networks.dat", "{DataVersion:3955,data:{data:{lp:5}}}"); // those builds called the legacy one legacy_twomagics-Networks
        SavedDataFiles.adoptShared(world);
        assertTrue(there("data/legacy_" + NAME + ".dat"));
        assertFalse(there("data/" + NAME + ".dat"));
        assertTrue(there("DIM1/data/" + NAME + ".dat"));
        assertTrue(there("DIM-1/data/twomagics-Networks.dat"));
    }

    @Test
    void aFileOfTheOriginalGameIsReadUnderTheNewName() throws Exception {
        save("data", NAME + ".dat", "{data:{networkData:[{lp:6}]}}");
        SavedDataFiles.adoptShared(world);
        DimensionDataStorage storage = new DimensionDataStorage(world.resolve("data").toFile(), null, RegistryAccess.EMPTY);
        SavedDataFiles.migrate(storage);
        SavedDataFiles.adoptOriginal(storage, NAME);
        CompoundTag[] read = {null};
        LayerSavedData.load(storage, SavedDataFiles.file(storage, NAME), "1.12.2", tag -> {
            read[0] = tag.copy();
            return new LayerSavedData.Part() {
                @Override
                public CompoundTag write() {
                    return tag;
                }

                @Override
                public boolean dirty() {
                    return false;
                }
            };
        });
        assertEquals(net.minecraft.nbt.TagParser.parseTag("{networkData:[{lp:6}]}"), read[0]);
    }

    @Test
    void whenTheModernModLeavesTheLegacyOneStillFindsItsData() throws Exception {
        with(false);
        Path data = world.resolve("data");
        save("data", "legacy_" + NAME + ".dat", "{DataVersion:3955,data:{data:{lp:5},legacyconnector_layer:\"1.12.2\"}}");
        save("data", NAME + ".dat", "{DataVersion:3955,data:{lp:7}}");
        DimensionDataStorage storage = new DimensionDataStorage(data.toFile(), null, RegistryAccess.EMPTY);
        SavedDataFiles.migrate(storage);
        assertEquals("legacy_" + NAME, SavedDataFiles.file(storage, NAME), "the plain file is the modern mod's");
        assertTrue(there("data/" + NAME + ".dat"));
    }

    @Test
    void withoutAFileOfTheModernModThePlainNameIsUsedAgain() throws Exception {
        with(false);
        save("data", "legacy_" + NAME + ".dat", "{DataVersion:3955,data:{data:{lp:5},legacyconnector_layer:\"1.12.2\"}}");
        DimensionDataStorage storage = new DimensionDataStorage(world.resolve("data").toFile(), null, RegistryAccess.EMPTY);
        SavedDataFiles.migrate(storage);
        assertEquals(NAME, SavedDataFiles.file(storage, NAME));
        assertTrue(there("data/" + NAME + ".dat"));
    }
}
