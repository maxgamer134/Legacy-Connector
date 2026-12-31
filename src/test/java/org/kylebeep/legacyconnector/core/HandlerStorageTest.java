package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A MapStorage over a mod's own save handler reads and writes the files the handler names, as 1.7.10's and 1.12.2's did. */
class HandlerStorageTest {
    @TempDir
    Path dir;

    @BeforeAll
    static void boot() throws Exception {
        LayerSavedDataTest.bootstrap();
    }

    private <T> T handler(Class<T> type) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (self, method, args) -> switch (method.getName()) {
            case "getMapFileFromName" -> new File(dir.toFile(), args[0] + ".dat");
            case "getWorldDirectory" -> dir.toFile();
            case "hashCode" -> 1;
            case "equals" -> self == args[0];
            default -> null;
        }));
    }

    private legacyconnector.v1_12_2.net.minecraft.world.storage.MapStorage later() {
        return new legacyconnector.v1_12_2.net.minecraft.world.storage.MapStorage(handler(legacyconnector.v1_12_2.net.minecraft.world.storage.ISaveHandler.class));
    }

    private legacyconnector.v1_7_10.net.minecraft.world.storage.MapStorage old() {
        return new legacyconnector.v1_7_10.net.minecraft.world.storage.MapStorage(handler(legacyconnector.v1_7_10.net.minecraft.world.storage.ISaveHandler.class));
    }

    private void file(String name, int day) throws Exception {
        CompoundTag root = new CompoundTag(), data = new CompoundTag();
        data.putInt("day", day);
        root.put("data", data);
        NbtIo.writeCompressed(root, dir.resolve(name + ".dat"));
    }

    private CompoundTag data(String name) throws Exception {
        return NbtIo.readCompressed(dir.resolve(name + ".dat"), NbtAccounter.unlimitedHeap()).getCompound("data");
    }

    @Test
    void theHandlersFileIsRead() throws Exception {
        file("seasons", 41);
        assertEquals(41, ((LayerSavedDataTest.New) later().getOrLoadData(LayerSavedDataTest.New.class, "seasons")).day);
        assertEquals(41, ((LayerSavedDataTest.Old) old().loadData(LayerSavedDataTest.Old.class, "seasons")).day);
        assertNull(later().getOrLoadData(LayerSavedDataTest.New.class, "other"));
        assertNull(old().loadData(LayerSavedDataTest.Old.class, "other"));
    }

    @Test
    void whatChangedIsWrittenAtOnce() throws Exception {
        var storage = later();
        var data = new LayerSavedDataTest.New("seasons");
        data.day = 3;
        storage.setData("seasons", data);
        storage.saveAllData();
        assertFalse(Files.exists(dir.resolve("seasons.dat")), "it was not marked");
        data.markDirty();
        storage.saveAllData();
        assertEquals(3, data("seasons").getInt("day"));
        assertFalse(data.isDirty());

        var before = old();
        var second = new LayerSavedDataTest.Old("weather");
        second.day = 8;
        second.markDirty();
        before.setData("weather", second);
        before.saveAllData();
        assertEquals(8, data("weather").getInt("day"));
        assertFalse(second.isDirty());
    }

    /** Data without a name goes into null.dat, as in the original. */
    @Test
    void dataWithoutANameIsSaved() throws Exception {
        var data = new LayerSavedDataTest.New(null);
        data.day = 6;
        data.markDirty();
        var storage = later();
        storage.setData("seasons", data);
        storage.saveAllData();
        assertEquals(6, data("null").getInt("day"));
        assertFalse(data.isDirty());
        var second = new LayerSavedDataTest.Old(null);
        second.day = 7;
        second.markDirty();
        var before = old();
        before.setData("weather", second);
        before.saveAllData();
        assertFalse(second.isDirty());
    }

    /** The original took the mark away although nothing was written. */
    @Test
    void aFailedWriteIsTriedAgain() throws Exception {
        for (String name : new String[] {"seasons.dat", "weather.dat"}) Files.createDirectories(dir.resolve(name).resolve("in the way"));
        var storage = later();
        var data = new LayerSavedDataTest.New("seasons");
        data.day = 3;
        data.markDirty();
        storage.setData("seasons", data);
        storage.saveAllData();
        assertTrue(data.isDirty());
        var before = old();
        var second = new LayerSavedDataTest.Old("weather");
        second.day = 8;
        second.markDirty();
        before.setData("weather", second);
        before.saveAllData();
        assertTrue(second.isDirty());

        for (String name : new String[] {"seasons.dat", "weather.dat"}) {
            Files.delete(dir.resolve(name).resolve("in the way"));
            Files.delete(dir.resolve(name));
        }
        storage.saveAllData();
        before.saveAllData();
        assertEquals(3, data("seasons").getInt("day"));
        assertEquals(8, data("weather").getInt("day"));
        assertFalse(data.isDirty());
        assertFalse(second.isDirty());
    }

    @Test
    void theCountersGoOn() throws Exception {
        CompoundTag counts = new CompoundTag();
        counts.putShort("map", (short) 6);
        NbtIo.write(counts, dir.resolve("idcounts.dat"));
        assertEquals(7, later().getUniqueDataId("map"));
        assertEquals(8, old().getUniqueDataId("map"));
        assertEquals(0, later().getUniqueDataId("page"));
        assertEquals(8, NbtIo.read(dir.resolve("idcounts.dat")).getShort("map"));
    }

    /** The game's own counters are compressed: another file under the same name. */
    @Test
    void countersOfAnotherKindAreLeftAlone() throws Exception {
        CompoundTag game = new CompoundTag();
        game.putInt("DataVersion", 3955);
        NbtIo.writeCompressed(game, dir.resolve("idcounts.dat"));
        byte[] before = Files.readAllBytes(dir.resolve("idcounts.dat"));
        assertEquals(0, later().getUniqueDataId("map"));
        assertArrayEquals(before, Files.readAllBytes(dir.resolve("idcounts.dat")));
    }

    /** A file this layer's own storage wrote for both versions. */
    @Test
    void theOtherVersionsPartStays() throws Exception {
        CompoundTag root = new CompoundTag(), data = new CompoundTag(), own = new CompoundTag(), others = new CompoundTag(), theirs = new CompoundTag();
        own.putInt("day", 1);
        theirs.putInt("day", 2);
        others.put("1.7.10", theirs);
        data.put("data", own);
        data.putString(LayerSavedData.OWNER, "1.12.2");
        data.put(LayerSavedData.OTHERS, others);
        root.put("data", data);
        NbtIo.writeCompressed(root, dir.resolve("seasons.dat"));
        var storage = later();
        var mine = (LayerSavedDataTest.New) storage.getOrLoadData(LayerSavedDataTest.New.class, "seasons");
        assertEquals(1, mine.day);
        mine.day = 5;
        mine.markDirty();
        storage.saveAllData();
        assertEquals(2, ((LayerSavedDataTest.Old) old().loadData(LayerSavedDataTest.Old.class, "seasons")).day);
        assertEquals(5, ((LayerSavedDataTest.New) later().getOrLoadData(LayerSavedDataTest.New.class, "seasons")).day);
        assertTrue(data("seasons").contains(LayerSavedData.OWNER));
    }
}
