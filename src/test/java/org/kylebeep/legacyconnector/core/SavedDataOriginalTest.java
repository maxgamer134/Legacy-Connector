package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The data files an original world holds under names the layer spells another way. */
class SavedDataOriginalTest {
    @TempDir
    Path dir;

    /** Reading a file queues a clean-up of the folder too: it fails once the folder is gone, in whichever test waits for the IO worker next. */
    @AfterEach
    void finishFileWork() {
        net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
    }

    private void write(String name, boolean modern) throws Exception {
        CompoundTag root = new CompoundTag();
        root.put("data", new CompoundTag());
        if (modern) root.putInt("DataVersion", 3955);
        NbtIo.writeCompressed(root, dir.resolve(name + ".dat"));
    }

    private void adopt(String name) {
        SavedDataFiles.adoptOriginal(new DimensionDataStorage(dir.toFile(), null, RegistryAccess.EMPTY), name);
    }

    private boolean has(String name) {
        return Files.exists(dir.resolve(name + ".dat"));
    }

    @Test
    void aNameWithASpaceIsCopied() throws Exception {
        write("Mod Data", false);
        adopt("Mod Data");
        assertTrue(has("legacy_Mod_Data"));
        assertTrue(has("Mod Data"), "the original stays");
    }

    @Test
    void aFileOfThePresentGameIsNot() throws Exception {
        write("Other Data", true);
        adopt("Other Data");
        assertFalse(has("legacy_Other_Data"));
    }

    @Test
    void theGamesOwnNamesAreLeftAlone() throws Exception {
        write("scoreboard", false);
        adopt("scoreboard");
        assertFalse(has("legacy_scoreboard"));
    }
}
