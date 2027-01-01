package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** The maps of old mods ({@link StoredMaps}) and the dimensions of a world. */
class StoredMapsLevelsTest {
    private static final ResourceKey<Level> CAVES = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse("examplemod:caves"));

    @TempDir
    Path dir;
    private MinecraftServer before;
    private Supplier<Set<ResourceLocation>> laterLevels, oldLevels;
    private final Map<ResourceKey<Level>, ServerLevel> levels = new LinkedHashMap<>();

    private static void current(MinecraftServer server) throws ReflectiveOperationException {
        var field = net.neoforged.neoforge.server.ServerLifecycleHooks.class.getDeclaredField("currentServer");
        field.setAccessible(true);
        field.set(null, server);
    }

    private static ServerLevel level(ResourceKey<Level> key) throws ReflectiveOperationException {
        var level = Allocated.of(DroppedLevelsTest.Empty.class);
        level.inside = new ArrayList<>();
        Allocated.set(level, Level.class, "dimension", key);
        return level;
    }

    @BeforeEach
    void start() throws ReflectiveOperationException {
        GameForTests.boot();
        LayerSavedData.installed = v -> true;
        before = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        MinecraftServer server = Allocated.of(DedicatedServer.class);
        Allocated.set(server, MinecraftServer.class, "serverThread", Thread.currentThread());
        Allocated.set(server, MinecraftServer.class, "levels", levels);
        for (var key : List.of(Level.OVERWORLD, Level.NETHER, CAVES)) levels.put(key, level(key));
        current(server);
        // the stand-in server has no registries to list its dimensions from
        laterLevels = legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.mcc$levels;
        oldLevels = legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.mcc$levels;
        legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.mcc$levels = () -> Set.of(CAVES.location());
        legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.mcc$levels = () -> Set.of(CAVES.location());
    }

    @AfterEach
    void stop() throws ReflectiveOperationException {
        current(before);
        legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.mcc$levels = laterLevels;
        legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.mcc$levels = oldLevels;
        LayerSavedData.installed = LegacyMods::hasFamily;
        net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
    }

    private static DimensionDataStorage storage(Path folder) {
        return new DimensionDataStorage(folder.toFile(), net.minecraft.util.datafix.DataFixers.getDataFixer(), net.minecraft.core.RegistryAccess.EMPTY);
    }

    /** The mods' map of a number the game's has too gets a copy. Which dimension it shows is known once the server has that one, not with the overworld. */
    @Test
    void aCopyShowsTheDimensionOfTheModsMap() throws Exception {
        var s = storage(dir);
        var later = StoredMapsTest.laterMap(s, 4, 1001, 44);
        StoredMapsTest.New.mcc$set$dimension(later, legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.mcc$idOf(CAVES));
        var old = StoredMapsTest.oldMap(s, 5, 2002, 50);
        StoredMapsTest.Old.mcc$set$dimension(old, legacyconnector.v1_7_10.net.minecraft.world.WorldProvider.dimensionId(CAVES));
        StoredMapsTest.gameMap(s, 4, 11, 70);
        StoredMapsTest.gameMap(s, 5, 12, 71);
        StoredMapsTest.save(s);

        ServerLevel caves = levels.remove(CAVES); // the next start: the overworld is the first level there is
        var again = storage(dir);
        StoredMaps.prepare(again);
        levels.put(CAVES, caves);
        StoredMaps.copies(again);
        for (int start = 0; start < 2; start++) {
            assertEquals("1001 2002", StoredMapsTest.game(again, 6).centerX + " " + StoredMapsTest.game(again, 7).centerX);
            assertSame(CAVES, StoredMapsTest.game(again, 6).dimension);
            assertSame(CAVES, StoredMapsTest.game(again, 7).dimension);
            assertNull(StoredMapsTest.game(again, 8), "copied once");
            StoredMapsTest.save(again);
            again = storage(dir);
            StoredMaps.prepare(again);
            StoredMaps.copies(again);
        }
    }

    /** In the original only the world's store had the game's maps. What a mod keeps in a dimension's own one is its own, whatever its name. */
    @Test
    void theStoreOfADimensionIsTheModsAlone() throws Exception {
        Path folder = Files.createDirectories(dir.resolve("DIM-1/data"));
        CompoundTag first = new CompoundTag(), data = new CompoundTag();
        data.putInt("xCenter", 64);
        data.putInt("towers", 8);
        data.putByteArray("colors", new byte[16384]);
        first.put("data", data);
        NbtIo.writeCompressed(first, folder.resolve("map_6.dat")); // of the original game
        var world = storage(dir);
        var nether = storage(folder);
        StoredMapsTest.gameMap(world, 4, 11, 70);
        StoredMapsTest.laterMap(nether, 4, 1001, 44);
        StoredMapsTest.oldMap(nether, 5, 2002, 50);
        for (int start = 0; start < 3; start++) {
            assertEquals(11, StoredMapsTest.game(world, 4).centerX);
            assertNull(StoredMapsTest.game(world, 5));
            assertNull(StoredMapsTest.game(world, 6));
            var later = (StoredMapsTest.New) StoredMapsTest.later(nether).getOrLoadData(StoredMapsTest.New.class, "map_4");
            var old = (StoredMapsTest.Old) StoredMapsTest.old(nether).loadData(StoredMapsTest.Old.class, "map_5");
            var original = (StoredMapsTest.New) StoredMapsTest.later(nether).getOrLoadData(StoredMapsTest.New.class, "map_6");
            assertEquals("1001 44 3", StoredMapsTest.New.mcc$get$xCenter(later) + " " + later.colors[130] + " " + later.towers);
            assertEquals("2002 50 3", StoredMapsTest.Old.mcc$get$xCenter(old) + " " + old.colors[130] + " " + old.towers);
            assertEquals("64 8", StoredMapsTest.New.mcc$get$xCenter(original) + " " + original.towers);
            assertNull(later.mcc$live);
            assertNull(old.mcc$live);
            StoredMapsTest.save(world);
            StoredMapsTest.save(nether);
            var names = new TreeSet<String>();
            try (var files = Files.newDirectoryStream(folder, "*map_[45].dat")) {
                for (Path file : files) names.add(file.getFileName().toString());
            }
            assertEquals(new TreeSet<>(List.of("legacy_map_4.dat", "legacy_map_5.dat")), names);
            world = storage(dir);
            nether = storage(folder);
            StoredMaps.prepare(world);
            StoredMaps.copies(world);
        }
    }
}
