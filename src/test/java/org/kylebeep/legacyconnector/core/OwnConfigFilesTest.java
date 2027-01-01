package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A settings file a mod refused: the shared one stays, the mod gets a copy without the line it named. */
class OwnConfigFilesTest {
    private static final String MOD = "1.7.10/IC2";
    private static final String LINE = "recyclerBlacklist = minecraft:glass_pane, minecraft:stick, minecraft:snowball, minecraft:snow_layer, minecraft:snow, IC2:scaffold";
    private static final String SETTINGS = "; kept \u00e9\r\n[balance]\r\nenergyGeneratorBase = 17\r\n" + LINE + "\r\n\r\n[misc]\r\nlanguage = de\r\n";
    /** IndustrialCraft 2's own window text, broken after 80 characters. */
    private static final String TEXT = "IndustrialCraft 2 Error\n\nThe IC2 config file contains an invalid entry for balance/recyclerBlacklist.\n\nInvalid value at line 4 ("
            + LINE.substring(0, 60) + "\n" + LINE.substring(60) + ").\n\nThere is no item matching IC2:scaffold.";

    @TempDir
    Path config;

    private File file(String name) {
        return config.resolve(name).toFile();
    }

    private static File ask(OwnConfigFiles files, String mod, File file) {
        String relative = files.relative(file);
        return relative == null ? file : files.answer(mod, relative, file);
    }

    @Test
    void theModGetsACopyWithoutTheLineItRefusedFromTheNextStartOn() throws Exception {
        byte[] shared = SETTINGS.getBytes(StandardCharsets.ISO_8859_1);
        Files.write(config.resolve("IC2.ini"), shared);
        Files.writeString(config.resolve("other.cfg"), "energyGeneratorBase = 17\n");
        OwnConfigFiles first = new OwnConfigFiles(config);
        first.readList(MOD);
        assertEquals(file("IC2.ini"), ask(first, MOD, file("IC2.ini")));
        assertEquals(file("other.cfg"), ask(first, MOD, file("other.cfg")));
        String told = first.refuse(MOD, TEXT);
        assertTrue(told.contains("config/IC2.ini") && told.contains(LINE) && told.contains("config/1.7.10/IC2/IC2.ini"), told);
        assertArrayEquals(shared, Files.readAllBytes(config.resolve("IC2.ini")));
        assertEquals(file("IC2.ini"), ask(first, MOD, file("IC2.ini")), "this start has read the shared one already");

        OwnConfigFiles second = new OwnConfigFiles(config);
        second.readList(MOD);
        File own = ask(second, MOD, file("IC2.ini"));
        assertEquals(config.resolve("1.7.10/IC2/IC2.ini").toFile(), own);
        assertEquals(java.util.List.of("; kept \u00e9", "[balance]", "energyGeneratorBase = 17", "", "[misc]", "language = de"),
                Files.readAllLines(own.toPath(), StandardCharsets.ISO_8859_1));
        assertEquals(file("other.cfg"), ask(second, MOD, file("other.cfg")), "its other files stay the shared ones");
        assertEquals(file("IC2.ini"), ask(second, "1.12.2/ic2", file("IC2.ini")), "another mod stays at the shared one");
    }

    @Test
    void aSecondLineIsTakenOutOfTheModsOwnCopy() throws Exception {
        Files.writeString(config.resolve("IC2.ini"), SETTINGS, StandardCharsets.ISO_8859_1);
        OwnConfigFiles first = new OwnConfigFiles(config);
        ask(first, MOD, file("IC2.ini"));
        first.refuse(MOD, TEXT);
        OwnConfigFiles second = new OwnConfigFiles(config);
        second.readList(MOD);
        ask(second, MOD, file("IC2.ini"));
        assertTrue(second.refuse(MOD, "Invalid value: energyGeneratorBase = 17").contains("own copy"));
        String own = Files.readString(config.resolve("1.7.10/IC2/IC2.ini"), StandardCharsets.ISO_8859_1);
        assertFalse(own.contains("energyGeneratorBase"));
        assertTrue(own.contains("language = de"));
        assertEquals(SETTINGS, Files.readString(config.resolve("IC2.ini"), StandardCharsets.ISO_8859_1));
    }

    @Test
    void aTextThatQuotesNoSettingOfAFileTheModAskedForChangesNothing() throws Exception {
        Files.writeString(config.resolve("IC2.ini"), SETTINGS, StandardCharsets.ISO_8859_1);
        OwnConfigFiles files = new OwnConfigFiles(config);
        assertNull(files.refuse(MOD, TEXT), "the mod never asked for the file");
        ask(files, MOD, file("IC2.ini"));
        assertNull(files.refuse(MOD, "This mod needs more memory"));
        assertNull(files.refuse(MOD, "; kept \u00e9 [balance]"), "a comment and a section's head are no settings");
        assertFalse(Files.exists(config.resolve("1.7.10")));
        File outside = new File(config.toFile().getParentFile(), "options.txt");
        assertNull(files.relative(outside));
    }

    @Test
    void whatThePlayerIsTold() {
        assertEquals("IndustrialCraft 2 wanted to end the game while it was loading: No item IC2:scaffold. See logs/latest.log.",
                ExitRequests.line("IndustrialCraft 2", "<b>No item</b>\n IC2:scaffold.", null));
        assertEquals("X wanted to end the game while it was loading. | Start the game again.", ExitRequests.line("X", null, "Start the game again."));
    }
}
