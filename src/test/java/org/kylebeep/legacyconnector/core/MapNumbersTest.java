package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.saveddata.maps.MapIndex;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;

/** The game's maps and the mods' of both versions have one counter: a mod's packet for its map must not reach one of the game's. */
class MapNumbersTest {
    @TempDir
    Path dir;

    /** Reading a file queues a clean-up of the folder too: it fails once the folder is gone, in whichever test waits for the IO worker next. */
    @AfterEach
    void finishFileWork() {
        net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
    }

    @BeforeAll
    static void bootstrap() {
        GameForTests.boot();
    }

    private DimensionDataStorage storage() {
        return new DimensionDataStorage(dir.toFile(), net.minecraft.util.datafix.DataFixers.getDataFixer(), net.minecraft.core.RegistryAccess.EMPTY);
    }

    /** ServerLevel.getFreeMapId. */
    private static int game(DimensionDataStorage storage) {
        return storage.computeIfAbsent(MapIndex.factory(), MapIndex.FILE_NAME).getFreeAuxValueForMap().id();
    }

    @Test
    void oneCounterForTheGameAndBothVersions() {
        var s = storage();
        var new12 = new legacyconnector.v1_12_2.net.minecraft.world.storage.MapStorage(s);
        var old7 = new legacyconnector.v1_7_10.net.minecraft.world.storage.MapStorage(s);
        assertEquals(0, game(s));
        assertEquals(1, new12.getUniqueDataId("map"));
        assertEquals(2, old7.getUniqueDataId("map"));
        assertEquals(3, game(s));
        assertEquals(4, new12.getUniqueDataId("map"));
        assertEquals(0, new12.getUniqueDataId("backpack"), "other data keeps its own count");
        assertEquals(0, old7.getUniqueDataId("backpack"));
    }

    /** Earlier builds counted the mods' maps apart: those numbers are taken, and the game does not give them out later either. */
    @Test
    void theNumbersModsHaveInAnOlderWorldArePassed() {
        var s = storage();
        var counts = new legacyconnector.v1_12_2.net.minecraft.world.storage.MapStorage.IdCounts("idcounts");
        var tag = new CompoundTag();
        tag.putShort("map", (short) 6);
        counts.readFromNBT(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound(tag));
        var mods = new legacyconnector.v1_12_2.net.minecraft.world.storage.MapStorage(s);
        mods.setData("idcounts", counts);
        game(s);
        assertEquals(7, mods.getUniqueDataId("map"));
        assertEquals(8, game(s));
    }

    @Test
    void theCountIsSaved() {
        var s = storage();
        new legacyconnector.v1_12_2.net.minecraft.world.storage.MapStorage(s).getUniqueDataId("map");
        s.save();
        net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
        var again = storage();
        assertEquals(1, game(again));
        assertEquals(2, new legacyconnector.v1_12_2.net.minecraft.world.storage.MapStorage(again).getUniqueDataId("map"));
    }
}
