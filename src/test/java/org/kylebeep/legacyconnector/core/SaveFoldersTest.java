package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;

/** The folder mods get for a dimension: the old one in a new dimension, the one they had in a dimension with files. No file ever moves. */
class SaveFoldersTest {
    private static ResourceKey<Level> sky;
    private static ResourceKey<Level> cave;
    @TempDir
    Path root;
    private Supplier<Path> before;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        sky = ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("somemod", "sky"));
        cave = ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("somemod", "cave"));
    }

    @BeforeEach
    void open() {
        before = LiveRegions.world;
        LiveRegions.world = () -> root;
        SaveFolders.forget();
    }

    @AfterEach
    void close() {
        LiveRegions.world = before;
        SaveFolders.forget();
    }

    private Path storage(ResourceKey<Level> key) {
        return root.resolve("dimensions/somemod").resolve(key.location().getPath());
    }

    private Path ask(ResourceKey<Level> key, String folder) {
        return SaveFolders.of(key, root, folder, storage(key));
    }

    /** As after closing the world and opening it. */
    private Path askLater(ResourceKey<Level> key, String folder) {
        SaveFolders.forget();
        return ask(key, folder);
    }

    private static void write(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        Files.write(file, new byte[] {1});
    }

    private static long files(Path dir) throws IOException {
        try (Stream<Path> all = Files.walk(dir)) {
            return all.filter(Files::isRegularFile).count();
        }
    }

    @Test
    void aNewDimensionHasTheOldFolder() throws IOException {
        Files.createDirectories(storage(sky).resolve("data")); // the game makes it with the level
        Path old = ask(sky, "SKY7");
        assertEquals(root.resolve("SKY7"), old);
        write(old.resolve("mods.dat"));
        write(storage(sky).resolve("region/r.0.0.mca")); // saved by the game meanwhile
        assertEquals(old, askLater(sky, "SKY7"));
        assertTrue(Files.isRegularFile(old.resolve("mods.dat")));
        assertTrue(Files.isRegularFile(storage(sky).resolve("region/r.0.0.mca")));
    }

    @Test
    void aDimensionWithFilesKeepsItsFolder() throws IOException {
        write(storage(sky).resolve("mods.dat"));
        assertEquals(storage(sky), ask(sky, "SKY7"));
        assertEquals(storage(sky), askLater(sky, "SKY7"));
        assertFalse(Files.exists(root.resolve("SKY7")), "nothing is made");
        assertEquals(1, files(root));
    }

    @Test
    void aFolderWithChunksOfAnOldWorldIsLeftAlone() throws IOException {
        write(root.resolve("SKY7/region/r.0.0.mca"));
        assertEquals(storage(sky), ask(sky, "SKY7"));
        assertEquals(1, files(root));
    }

    /** Else the files it writes afterwards were out of its sight when the world is opened again. */
    @Test
    void aFolderAModEmptiedStaysTheAnswer() throws IOException {
        Path old = ask(sky, "SKY7");
        Files.delete(old.resolve(SaveFolders.MARK));
        write(old.resolve("mods.dat"));
        write(storage(sky).resolve("region/r.0.0.mca"));
        assertEquals(old, askLater(sky, "SKY7"));
        assertEquals(storage(sky).toFile(), SaveFolders.storageOf(old.toFile()));
    }

    @Test
    void twoDimensionsDoNotShareOne() {
        assertEquals(root.resolve("SKY7"), ask(sky, "SKY7"));
        assertEquals(storage(cave), ask(cave, "SKY7"));
        assertEquals(storage(cave), askLater(cave, "SKY7"));
        assertEquals(root.resolve("SKY7"), askLater(sky, "SKY7"));
    }

    @Test
    void aFolderThatIsNoneOfItsOwnIsNotUsed() throws IOException {
        for (String folder : new String[] {null, "", " ", ".", "..", "../other", "region", "data/sky", "dimensions/a/b", "dimensions/somemod/sky"}) {
            assertEquals(storage(sky), ask(sky, folder), "" + folder);
        }
        assertEquals(root.resolve("DIM-1"), SaveFolders.of(Level.NETHER, root, "BURNT", root.resolve("DIM-1")), "the game's own dimensions");
        assertEquals(0, files(root));
    }

    /** A provider that extends the Nether's class says the Nether's folder. */
    @Test
    void theNethersFolderIsNoModDimensions() throws IOException {
        for (String folder : new String[] {"DIM-1", "DIM1", "Region"}) {
            assertEquals(storage(sky), ask(sky, folder), folder);
            assertFalse(Files.exists(root.resolve(folder)), "nothing is made");
        }
        write(root.resolve("DIM-1/region/r.0.0.mca"));
        assertEquals(root.resolve("DIM-1").toFile(), SaveFolders.storageOf(root.resolve("DIM-1").toFile()), "the Nether's chunks stay the Nether's");
    }

    @Test
    void theChunksAreFoundThroughIt() throws IOException {
        File old = ask(sky, "SKY7").toFile();
        byte[] region = new byte[8192];
        region[3] = 1;
        Files.createDirectories(storage(sky).resolve("region"));
        Files.write(storage(sky).resolve("region/r.0.0.mca"), region);
        assertEquals(storage(sky).toFile(), SaveFolders.storageOf(old));
        assertEquals(storage(sky).resolve("region").toFile(), SaveFolders.storageOfPart(new File(old, "region")));
        assertEquals(new File(old, "data"), SaveFolders.storageOfPart(new File(old, "data")), "a mod's own data");
        assertEquals(storage(sky).resolve("region/r.0.0.mca").toFile(), SaveFolders.regionFile(new File(old, "region/r.0.0.mca")));
        assertTrue(legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.AnvilChunkLoader.savedInRegion(old, 0, 0));
        assertFalse(legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.AnvilChunkLoader.savedInRegion(old, 1, 0));
        File other = new File(root.toFile(), "backup");
        assertEquals(other, SaveFolders.storageOf(other));
    }

    /** A mod unloads its dimension and deletes the folder it knows: the chunks go too, though the server has no such level any more. */
    @Test
    void theChunksOfAClosedDimensionGoWithItsFolder() throws Exception {
        interface Delete {
            void of(File dir) throws IOException;
        }
        Delete[] calls = {DimensionFolders::deleteDirectory, DimensionFolders::cleanDirectory, DimensionFolders::forceDelete, DimensionFolders::deleteQuietly,
                dir -> DimensionFolders.deleteDirectory(new File(dir, "region"))};
        for (int i = 0; i < calls.length; i++) {
            try (var access = net.minecraft.world.level.storage.LevelStorageSource.createDefault(root).createAccess("w" + i);
                    var events = new org.kylebeep.legacyconnector.GameEvents()) {
                Path world = root.resolve("w" + i);
                LiveRegions.world = () -> world;
                SaveFolders.forget();
                var server = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.server.dedicated.DedicatedServer.class);
                org.kylebeep.legacyconnector.Allocated.set(server, net.minecraft.server.MinecraftServer.class, "storageSource", access);
                org.kylebeep.legacyconnector.Allocated.set(server, net.minecraft.server.MinecraftServer.class, "serverThread", Thread.currentThread());
                org.kylebeep.legacyconnector.Allocated.set(server, net.minecraft.server.MinecraftServer.class, "levels", new java.util.LinkedHashMap<>());
                events.running(server);
                Path chunks = world.resolve("dimensions/somemod/sky"), others = world.resolve("dimensions/somemod/cave");
                Path old = SaveFolders.of(sky, world, "SKY7", chunks);
                write(old.resolve("mods.dat"));
                write(chunks.resolve("region/r.0.0.mca"));
                write(others.resolve("region/r.0.0.mca"));
                calls[i].of(old.toFile());
                assertFalse(Files.exists(chunks.resolve("region/r.0.0.mca")), "the old land would come back, call " + i);
                assertTrue(Files.exists(others.resolve("region/r.0.0.mca")), "another dimension, call " + i);
                assertEquals(i == 4, Files.exists(old.resolve("mods.dat")), "the mod's own file, call " + i);
            }
        }
    }

    /** The world's folder, by both shims: the same dimension, the mod's folder. */
    @Test
    void theWorldAnswersWithIt() throws Exception {
        try (var access = net.minecraft.world.level.storage.LevelStorageSource.createDefault(root).createAccess("one")) {
            int id = 7341;
            legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.registerProviderType(id, testmod1710.OwnFolder1710.class, false);
            legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.registerDimension(id, id);
            try {
                var level = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.server.level.ServerLevel.class);
                var server = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.server.dedicated.DedicatedServer.class);
                var key = org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions.levelKey(id);
                org.kylebeep.legacyconnector.Allocated.set(server, net.minecraft.server.MinecraftServer.class, "storageSource", access);
                org.kylebeep.legacyconnector.Allocated.set(level, net.minecraft.server.level.ServerLevel.class, "server", server);
                org.kylebeep.legacyconnector.Allocated.set(level, Level.class, "dimension", key);
                var world = org.kylebeep.legacyconnector.Allocated.of(legacyconnector.v1_7_10.net.minecraft.world.WorldServer.class);
                org.kylebeep.legacyconnector.Allocated.set(world, legacyconnector.v1_7_10.net.minecraft.world.World.class, "mcc$level",
                        new org.kylebeep.legacyconnector.core.worldgen.RegionRef(level));
                org.kylebeep.legacyconnector.Allocated.set(world, legacyconnector.v1_7_10.net.minecraft.world.World.class, "mcc$provider",
                        new testmod1710.OwnFolder1710());
                assertEquals(root.resolve("one/OWN").toFile(), world.getChunkSaveLocation().toPath().normalize().toFile(), "the provider names it");
            } finally {
                legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.unregisterDimension(id);
                legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.unregisterProviderType(id);
            }
        }
    }
}
