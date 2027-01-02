package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import net.minecraft.client.sounds.AudioStream;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.vb1_7_3.client.AudioStreamsB173;

/** A WAV file of a sound pool is decoded whole (#940). */
class LegacyWavSoundsTest {
    @Test
    void aWavIsDecodedWhole() throws IOException {
        AudioFormat format = new AudioFormat(22050F, 16, 1, true, false);
        byte[] samples = new byte[200_000];
        for (int i = 0; i < samples.length; i++) samples[i] = (byte) i;
        ByteArrayOutputStream wav = new ByteArrayOutputStream();
        AudioSystem.write(new AudioInputStream(new ByteArrayInputStream(samples), format, samples.length / 2), AudioFileFormat.Type.WAVE, wav);
        try (AudioStream stream = AudioStreamsB173.open(new ByteArrayInputStream(wav.toByteArray()))) {
            ByteBuffer all = LegacyWavSounds.all(stream);
            assertEquals(samples.length, all.remaining());
            assertEquals(samples[12345], all.get(12345));
        }
    }
}
