package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** One game folder goes from a mod's 1.7.10 build to its 1.12.2 build and back: what each left is kept before the other reads it. */
class ConfigCopiesTest {
    @TempDir
    Path game;
    private final List<String> log = new ArrayList<>();

    private void start(String... jars) {
        Map<String, Set<String>> running = new java.util.TreeMap<>();
        for (String jar : jars) running.computeIfAbsent(jar.split(" ")[0], k -> new java.util.TreeSet<>()).add(jar.split(" ")[1]);
        log.clear();
        ConfigCopies.beforeTheMods(game, running, log::add);
    }

    private void write(String file, String text) throws IOException {
        Path p = game.resolve("config").resolve(file).normalize();
        Files.createDirectories(p.getParent());
        Files.writeString(p, text);
    }

    private String copy(String file) throws IOException {
        Path p = game.resolve(".legacyconnector/config-before").resolve(file);
        return Files.isRegularFile(p) ? Files.readString(p) : null;
    }

    private boolean copied() {
        return Files.exists(game.resolve(".legacyconnector/config-before"));
    }

    @Test
    void oneBuildAloneIsLeftAlone() throws IOException {
        write("bees/list.cfg", "mine");
        start("bees 1.7.10");
        start("bees 1.7.10");
        start(); // taken out for a while
        start("bees 1.7.10", "other 1.12.2"); // a mod that was never here has nothing to lose
        assertFalse(copied());
        assertEquals(List.of(), log);
    }

    @Test
    void thereAndBackNothingIsLost() throws IOException {
        write("bees/list.cfg", "flowers of 1.7.10");
        write("same.cfg", "same");
        write("legacyconnector/learned-names.txt", "names");
        write("legacyconnector.properties", "ours");
        start("bees 1.7.10", "other 1.7.10");
        start("bees 1.12.2", "other 1.7.10");
        assertEquals("flowers of 1.7.10", copy("1.7.10/config/bees/list.cfg"));
        assertEquals("same", copy("1.7.10/config/same.cfg"));
        assertEquals(null, copy("1.7.10/config/legacyconnector/learned-names.txt"));
        assertEquals(null, copy("1.7.10/config/legacyconnector.properties"));
        assertEquals(1, log.size(), log.toString());
        assertTrue(log.get(0).contains("of bees may read") && log.get(0).contains(".legacyconnector/config-before/1.7.10 (2 files"), log.get(0));

        write("bees/list.cfg", "bags of 1.12.2"); // the 1.12.2 build wrote its own
        start("bees 1.12.2");
        assertEquals(List.of(), log);
        start("bees 1.7.10");
        assertEquals("bags of 1.12.2", copy("1.12.2/config/bees/list.cfg"));
        assertEquals("flowers of 1.7.10", copy("1.7.10/config/bees/list.cfg"));
        assertEquals("bags of 1.12.2", Files.readString(game.resolve("config/bees/list.cfg")), "nothing is put back by itself");

        // the 1.7.10 build lost its flowers and the player did not notice: the next change must not take the good copy
        write("bees/list.cfg", "standard");
        start("bees 1.12.2");
        assertEquals("standard", copy("1.7.10/config/bees/list.cfg"));
        assertEquals("flowers of 1.7.10", copy("1.7.10-older/config/bees/list.cfg.1"));
        write("bees/list.cfg", "x");
        start("bees 1.7.10");
        start("bees 1.12.2");
        assertEquals("standard", copy("1.7.10-older/config/bees/list.cfg.2"));
        assertEquals("flowers of 1.7.10", copy("1.7.10-older/config/bees/list.cfg.1"));
        assertEquals(null, copy("1.7.10-older/config/same.cfg.1"), "an equal file is not copied again");
    }

    @Test
    void aModThatWasAwayIsRemembered() throws IOException {
        write("bees.cfg", "mine");
        start("bees 1.7.10", "other 1.12.2");
        start("other 1.12.2");
        assertFalse(copied());
        start("bees 1.12.2", "other 1.12.2");
        assertEquals("mine", copy("1.7.10/config/bees.cfg"));
    }

    /** A build for another version may go by another id, so mods that are swapped for unknown ones of another version count as well. */
    @Test
    void aBuildWithAnotherId() throws IOException {
        write("bees.cfg", "mine");
        start("forestbees 1.16.5", "lamps 1.16.5");
        start("bees 1.20.1", "lamps 1.16.5");
        assertEquals("mine", copy("1.16.5/config/bees.cfg"));
        assertTrue(log.get(0).contains("of forestbees may read"), log.toString());
        write("bees.cfg", "later");
        start("bees 1.20.1", "lamps 1.16.5", "doors 1.12.2"); // forestbees left long ago
        start("bees 1.20.1", "doors 1.12.2", "windows 1.16.5"); // lamps is swapped for a mod of its own version
        assertEquals("mine", copy("1.16.5/config/bees.cfg"));
    }

    /** Mods kept settings beside the config folder too; the game's own folders, worlds and a launcher's login are not theirs. */
    @Test
    void settingsOutsideTheConfigFolder() throws IOException {
        List<String> taken = List.of("config/own/list.bin", "options.txt", "bees.conf", "mods/bees/Flowers.cfg", "beemap/config/5.1/core.json");
        List<String> left = List.of("mods/bees.jar", "saves/World/bees.json", "world/level.dat", "world/serverconfig/bees.toml", "logs/latest.txt", ".cache/a.json", "beemap/data/tile.png",
                "launcher_accounts.json", "ops.json", "config/legacyconnector.properties");
        for (String file : taken) write("../" + file, file);
        for (String file : left) write("../" + file, file);
        write("../bees.txt", "x".repeat((1 << 20) + 1));
        start("bees 1.6.4");
        start("bees 1.7.10");
        for (String file : taken) assertEquals(file, copy("1.6.4/" + file));
        try (var all = Files.walk(game.resolve(".legacyconnector/config-before/1.6.4"))) {
            assertEquals(taken.size(), all.filter(Files::isRegularFile).count());
        }
    }

    @Test
    void twoBuildsSideBySide() throws IOException {
        write("bees.cfg", "mine");
        start("bees 1.7.10");
        start("bees 1.7.10", "bees 1.12.2");
        assertEquals("mine", copy("1.7.10/config/bees.cfg"));
        write("bees.cfg", "both");
        start("bees 1.7.10");
        assertEquals("mine", copy("1.7.10/config/bees.cfg"));
        assertEquals(List.of(), log, "both have read it already");
    }

    @Test
    void theIdsOfAModsBuildsAreSpeltDifferently() {
        var old = new LegacyJar(Path.of("old.jar"));
        old.version = LegacyVersion.V1_7_10;
        var mod = new LegacyModDecl();
        mod.legacyId = "Pipes|Core";
        old.mods.add(mod);
        var source = new LegacyJar(Path.of("source.jar")); // hosted as 1.12.2, written for 1.10.2
        source.version = LegacyVersion.V1_12_2;
        source.sourceVersion = LegacyVersion.V1_10_2;
        var bees = new LegacyModDecl();
        bees.legacyId = "Bees";
        source.mods.add(bees);
        assertEquals(Map.of("pipescore", Set.of("1.7.10"), "bees", Set.of("1.10.2"), "lamps", Set.of("1.21.1")),
                ConfigCopies.running(List.of(old, source), Set.of("pipescore", "lamps"), "1.21.1"));
    }

    @Test
    void theRecordNamesTheBuildBefore() throws IOException {
        start("bees 1.12.2", "lamps 1.7.10");
        start("bees 1.7.10", "lamps 1.7.10");
        start("bees 1.7.10");
        assertEquals(List.of("bees\t1.7.10\t1.12.2\there", "lamps\t1.7.10\t\taway"),
                Files.readAllLines(game.resolve(".legacyconnector").resolve(ConfigCopies.RECORD)).stream().filter(l -> !l.startsWith("#")).toList());
    }

    /** A file that cannot be copied is named, the others are, and the next start tries again. */
    @Test
    void aFileInTheWay() throws IOException {
        write("a/b.cfg", "deep");
        write("c.cfg", "c");
        start("bees 1.7.10");
        Path way = game.resolve(".legacyconnector/config-before/1.7.10/config/a");
        Files.createDirectories(way.getParent());
        Files.writeString(way, "a file where a folder has to be");
        start("bees 1.12.2");
        assertEquals("c", copy("1.7.10/config/c.cfg"));
        assertTrue(log.stream().anyMatch(l -> l.startsWith("config/a/b.cfg could not be copied")), log.toString());
        Files.delete(way);
        start("bees 1.12.2");
        assertEquals("deep", copy("1.7.10/config/a/b.cfg"));
    }
}
