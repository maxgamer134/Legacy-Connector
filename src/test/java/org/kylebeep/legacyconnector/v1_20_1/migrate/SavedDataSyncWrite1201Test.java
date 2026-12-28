package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.saveddata.SavedData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Legacy {@code SavedData.save(File)}: Forge 1.20.1 wrote the file before the call returned, NeoForge 1.21.1 writes it on an IO worker. A mod that saves
 * to a temporary file and renames it right after (Ender IO's conduit networks) must find the file written when its call returns.
 */
class SavedDataSyncWrite1201Test {
    static final class Data extends SavedData {
        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            tag.putInt("networks", 7);
            return tag;
        }
    }

    @Test
    void theFileIsWrittenWhenTheLegacyCallReturns(@TempDir Path dir) throws Exception {
        SharedConstants.tryDetectVersion();
        File tmp = dir.resolve("conduit_network.dat.tmp").toFile();
        File target = dir.resolve("conduit_network.dat").toFile();
        Data data = new Data();
        data.setDirty();
        RoundCompat.saveSavedData(data, tmp, null);   // the registry provider of a running game is not needed by this data
        assertTrue(tmp.exists(), "the temporary file is there when save returns");
        assertTrue(tmp.renameTo(target), "and can be renamed at once, as the mod does");
        CompoundTag read = NbtIo.readCompressed(target.toPath(), NbtAccounter.unlimitedHeap());
        assertEquals(7, read.getCompoundOrEmpty("data").getIntOr("networks", 0));
        assertTrue(Files.exists(target.toPath()));
    }
}
