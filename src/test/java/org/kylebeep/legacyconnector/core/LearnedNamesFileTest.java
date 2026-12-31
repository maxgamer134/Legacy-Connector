package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

/** The file of learned names, whole and damaged: worlds need it to find their items. */
@ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class LearnedNamesFileTest {
    @TempDir
    Path dir;
    private Path file;

    @BeforeEach
    void place() {
        file = dir.resolve("learned-names.txt");
        LearnedNames.useForTests(file);
    }

    @AfterEach
    void reset() {
        LearnedNames.resetForTests();
    }

    private void nextStart() {
        LearnedNames.useForTests(file);
    }

    private long files() throws Exception {
        try (var all = Files.list(dir)) {
            return all.count();
        }
    }

    @Test
    void whatWasLearnedIsReadAgain() throws Exception {
        assertTrue(LearnedNames.learn("testmod", "flower_3", "green"));
        LearnedNames.save();
        nextStart();
        assertEquals("green", LearnedNames.get("testmod", "flower_3"));
        LearnedNames.learn("testmod", "flower_4", "blue");
        LearnedNames.save();
        assertEquals(1, files(), "no copy and nothing half written");
    }

    /** One byte that is no text made the whole file unreadable, and the next name replaced it. */
    @Test
    void aBadByteCostsOneLine() throws Exception {
        byte[] text = "testmod\tflower_3\tgreen\ntestmod\tflower_4\tbl?e\ntestmod\tflower_5\tred\n".getBytes(StandardCharsets.UTF_8);
        for (int i = 0; i < text.length; i++) if (text[i] == '?') text[i] = (byte) 0xFF;
        Files.write(file, text);
        assertEquals("green", LearnedNames.get("testmod", "flower_3"));
        assertNull(LearnedNames.get("testmod", "flower_4"));
        assertEquals("red", LearnedNames.get("testmod", "flower_5"));
        LearnedNames.learn("testmod", "flower_6", "white");
        LearnedNames.save();
        assertArrayEquals(text, Files.readAllBytes(dir.resolve("learned-names.txt.damaged-1")));
        nextStart();
        assertEquals("green", LearnedNames.get("testmod", "flower_3"));
        assertEquals("white", LearnedNames.get("testmod", "flower_6"));
        assertEquals(2, files());
    }

    @Test
    void aFileThatWasCutShortIsCopied() throws Exception {
        String cut = "testmod\tflower_3\tgreen\ntestmod\tflower_4\tbl";
        Files.writeString(file, cut);
        assertEquals("green", LearnedNames.get("testmod", "flower_3"));
        LearnedNames.learn("testmod", "flower_6", "white");
        LearnedNames.save();
        assertEquals(cut, Files.readString(dir.resolve("learned-names.txt.damaged-1")));
    }

    @Test
    void withoutACopyTheFileStays() throws Exception {
        String cut = "testmod\tflower_3\tgreen\ntestmod\tflo";
        Files.writeString(file, cut);
        Files.createDirectories(dir.resolve("learned-names.txt.damaged-1.part/full"));
        LearnedNames.learn("testmod", "flower_6", "white");
        LearnedNames.save();
        assertEquals(cut, Files.readString(file));
        assertFalse(Files.exists(dir.resolve("learned-names.txt.damaged-1")));
    }
}
