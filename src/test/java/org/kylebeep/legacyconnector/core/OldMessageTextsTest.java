package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Which translatable texts get their {0} filled; what is filled in is compared with Forge's own handler in {@link ForgeMessagesTest}. */
class OldMessageTextsTest {
    private static final Object[] ARGS = {"a", 50};

    @BeforeEach
    void oldMod() {
        OldMessageTexts.keys = Map.of("old.text", true, "older.text", false);
    }

    @AfterEach
    void forget() {
        OldMessageTexts.keys = null;
    }

    @Test
    void onlyTextsOfOldModsAreFilled() {
        assertEquals("a has 50", OldMessageTexts.fill("old.text", "{0} has {1}", ARGS));
        String modern = "{0} has {1}";
        assertSame(modern, OldMessageTexts.fill("modern.text", modern, ARGS));
    }

    /** One placeholder of the game's own, and Forge's step was not reached; a percent sign before a blank is none. */
    @Test
    void textsWithPercentPlaceholdersAreTheGames() {
        for (String text : new String[] {"%s and {0}", "{0} and %2$s", "{0}%% done", "{0}%", "{0} %d"}) assertSame(text, OldMessageTexts.fill("old.text", text, ARGS));
        assertEquals("50%% done", OldMessageTexts.fill("old.text", "{1}% done", ARGS), "written for the game's reader, which shows one sign");
        assertEquals("100%%s", OldMessageTexts.fill("old.text", "{0}", new Object[] {"100%s"}), "an argument is no pattern");
    }

    @Test
    void theApostropheRuleFollowsTheModsForge() {
        assertEquals("It's {0}", OldMessageTexts.fill("older.text", "It''s {0}", new Object[0]));
        assertEquals("It''s {0}", OldMessageTexts.fill("old.text", "It''s {0}", new Object[0]));
        assertEquals("It's Bob's", OldMessageTexts.fill("older.text", "It's Bob's", ARGS), "a text without a placeholder keeps its apostrophes");
    }

    /** The one format whose answer changed between the two generations, as forge-texts.tsv has it for parseFormat, which the handler called. */
    @Test
    void anErrorIsToldAsTheModsForgeDid() {
        Object[] error = {new IllegalStateException("went wrong")};
        assertEquals("Failed: went wrong", OldMessageTexts.fill("older.text", "Failed: {0,exc,msg}", error));
        assertEquals("Failed: java.lang.IllegalStateException: went wrong", OldMessageTexts.fill("old.text", "Failed: {0,exc,msg}", error));
    }

    @Test
    void keysComeFromTheModsLanguageFiles(@TempDir Path assets) throws Exception {
        Files.createDirectories(assets.resolve("one/lang"));
        Files.createDirectories(assets.resolve("two/lang"));
        Files.createDirectories(assets.resolve("three/textures"));
        Files.writeString(assets.resolve("one/lang/en_us.json"), "{\"a\":\"{0}x\",\"b\":\"%s\",\"c\":{\"d\":\"{0}\"}}");
        Files.writeString(assets.resolve("one/lang/de_de.json"), "{\"e\":\"{0}\"}");
        Files.writeString(assets.resolve("two/lang/de_de.json"), "{\"f\":\"{ 1 }\"}");
        Map<String, Boolean> keys = new HashMap<>();
        OldMessageTexts.collect(assets, true, keys);
        assertEquals(Map.of("a", true, "f", true), keys);
        OldMessageTexts.collect(assets.resolve("none"), true, keys);
        assertEquals(2, keys.size());
    }
}
