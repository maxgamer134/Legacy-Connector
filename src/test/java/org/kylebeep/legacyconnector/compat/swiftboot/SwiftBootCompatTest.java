package org.kylebeep.legacyconnector.compat.swiftboot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SwiftBootCompatTest {
    @TempDir
    Path game;

    /** What SwiftBoot's hook does: write the mod list of the start that reached the menu. */
    private void start(boolean failed) throws IOException {
        Path checked = game.resolve(SwiftBootCompat.CHECKED_MODS);
        Files.createDirectories(checked.getParent());
        System.getProperties().put(SwiftBootCompat.LOADED, (Runnable) () -> {
            try {
                Files.writeString(checked, "mods");
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        SwiftBootCompat.keepCheckingFailedStarts(game, () -> failed);
        ((Runnable) System.getProperties().remove(SwiftBootCompat.LOADED)).run();
    }

    @Test
    void aStartWithAFailedModIsNotRememberedAsChecked() throws IOException {
        start(true);
        assertFalse(Files.exists(game.resolve(SwiftBootCompat.CHECKED_MODS)));
    }

    @Test
    void aCleanStartStays() throws IOException {
        start(false);
        assertEquals("mods", Files.readString(game.resolve(SwiftBootCompat.CHECKED_MODS)));
    }

    @Test
    void withoutSwiftBootNothingIsSet() {
        SwiftBootCompat.keepCheckingFailedStarts(game, () -> true);
        assertFalse(System.getProperties().containsKey(SwiftBootCompat.LOADED));
    }

    @Test
    void knowsAThrownAwayFrame() {
        assertTrue(SwiftBootCompat.abortedFrame(new RuntimeException(new IllegalStateException("The menu needs more resources"))));
        assertFalse(SwiftBootCompat.abortedFrame(new IllegalStateException("something else")));
    }
}
