package org.kylebeep.legacyconnector.compat.jdk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A path under the name of the running world leads to its own folder, and no other path changes (#848). */
class WorldFolderTest {
    private static final String S = File.separator;

    private static WorldFolder.Running world(Path saves, String folder, String name) {
        return WorldFolder.of(saves.resolve(folder), name, false);
    }

    @Test
    void theNameLeadsToTheFolderOfTheRunningWorld(@TempDir Path game) {
        Path saves = game.resolve("saves");
        var world = world(saves, "New World (1)", "New World");
        assertEquals(saves + S + "New World (1)", WorldFolder.lead(world, null, saves + S + "New World"));
        assertEquals(saves + S + "New World (1)" + S + "DIM42" + S + "a.txt", WorldFolder.lead(world, null, saves + S + "New World" + S + "DIM42" + S + "a.txt"));
        assertEquals(saves + "/New World (1)/DIM42", WorldFolder.lead(world, null, saves + "/New World/DIM42"));
        assertEquals("New World (1)", WorldFolder.lead(world, saves.toFile(), "New World"));
        assertEquals("New World (1)/data", WorldFolder.lead(world, saves.toFile(), "New World/data"));
        assertEquals("saves/New World (1)/data", WorldFolder.lead(world, game.toFile(), "saves/New World/data"));
    }

    @Test
    void aPathFromTheGamesFolder() {
        Path game = Path.of("").toAbsolutePath();
        var world = world(game.resolve("saves"), "New World-", "New World");
        assertEquals("saves/New World-/x", WorldFolder.lead(world, null, "saves/New World/x"));
        assertEquals("./saves/New World-/x", WorldFolder.lead(world, null, "./saves/New World/x"));
    }

    @Test
    void everyOtherPathStays(@TempDir Path game) {
        Path saves = game.resolve("saves");
        var world = world(saves, "New World (1)", "New World");
        for (String path : new String[] {saves + S + "New World (1)" + S + "DIM42", saves + S + "New World (2)", saves + S + "My New World", saves + S + "Other" + S + "New World",
                game + S + "New World", game + S + "config" + S + "New World" + S + "a.cfg", saves.toString(), "New World", ""}) {
            assertEquals(path, WorldFolder.lead(world, null, path));
        }
        assertEquals("New World", WorldFolder.lead(world, game.toFile(), "New World"));
        assertEquals("New World", WorldFolder.lead(world, saves.resolve("New World (1)").toFile(), "New World"));
    }

    @Test
    void aWorldWhoseFolderHasItsNameNeedsNothing(@TempDir Path game) {
        assertNull(world(game.resolve("saves"), "New World", "New World"));
        assertNull(world(game.resolve("saves"), "World", ".."));
        assertNull(world(game.resolve("saves"), "World", ""));
    }

    @Test
    void aNameNoFolderMayHaveAndARenamedWorld(@TempDir Path game) {
        Path saves = game.resolve("saves");
        assertEquals(saves + "/A_B/DIM42", WorldFolder.lead(world(saves, "A_B", "A/B"), null, saves + "/A/B/DIM42"));
        assertEquals("Test_ one/x", WorldFolder.lead(world(saves, "Test_ one", "Test: one"), saves.toFile(), "Test: one/x"));
        assertEquals(saves + "/Old Name/x", WorldFolder.lead(world(saves, "Old Name", "Castle"), null, saves + "/Castle/x"));
    }

    /** A server's world lies beside config, mods and logs; only another world or nothing may stand under its name. */
    @Test
    void onAServerAFolderThatIsNoWorldStays(@TempDir Path server) throws Exception {
        var world = WorldFolder.of(server.resolve("world"), "config", true);
        assertEquals(server + "/world/a.cfg", WorldFolder.lead(world, null, server + "/config/a.cfg"));
        Files.createDirectories(server.resolve("config"));
        assertEquals(server + "/config/a.cfg", WorldFolder.lead(world, null, server + "/config/a.cfg"));
        Files.createFile(server.resolve("config").resolve("level.dat"));
        assertEquals(server + "/world/a.cfg", WorldFolder.lead(world, null, server + "/config/a.cfg"));
    }

    @Test
    void withoutAWorldNothingChanges() {
        assertEquals("saves/New World", WorldFolder.path("saves/New World"));
        assertEquals("New World", WorldFolder.child(new File("saves"), "New World"));
        assertEquals("New World", WorldFolder.child("saves", "New World"));
        assertEquals(Path.of("saves", "New World"), WorldFolder.path(Path.of("saves", "New World")));
        assertNull(WorldFolder.path((String) null));
    }
}
