package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import legacyconnector.v1_12_2.paulscode.sound.FilenameURL;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.core.client.CodecStream;
import org.kylebeep.legacyconnector.core.client.PlaysWhenMuted;

/** A source of the old sound library is decoded by the codec for its file's name, and runs on while the game is muted. */
class OwnCodecSource1122Test {
    @Test
    void theFilesNameChoosesTheCodec(@TempDir Path folder) throws Exception {
        var out = new ByteArrayOutputStream();
        AudioSystem.write(new AudioInputStream(new ByteArrayInputStream(new byte[200]), new AudioFormat(8000, 16, 1, true, false), 100), AudioFileFormat.Type.WAVE, out);
        Path file = folder.resolve("data.bin");
        Files.write(file, out.toByteArray());
        try (var stream = LegacySoundSystem1122.open(new FilenameURL(file.toUri().toURL(), "beep.wav"), false, false)) {
            assertInstanceOf(CodecStream.class, stream);
            assertEquals(200, stream.read(8000).remaining());
        }
    }

    @Test
    void aSourceRunsOnWhileTheGameIsMuted() throws Exception {
        Class<?> played = Class.forName(LegacySoundSystem1122.class.getName() + "$Instance", false, getClass().getClassLoader());
        assertTrue(PlaysWhenMuted.class.isAssignableFrom(played));
    }
}
