package legacyconnector.v1_12_2.paulscode.sound;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import javax.sound.sampled.AudioFormat;
import org.junit.jupiter.api.Test;

/** paulscode's SoundBuffer only keeps the bytes and their format; cleanup drops both, trimData keeps the first bytes. */
class SoundBuffer1122Test {
    private final AudioFormat format = new AudioFormat(22050.0F, 16, 1, true, false);
    private final byte[] data = {1, 2, 3, 4, 5, 6, 7, 8};

    @Test
    void theConstructorKeepsWhatItIsGiven() {
        var buffer = new SoundBuffer(data, format);
        assertSame(data, buffer.audioData);
        assertSame(format, buffer.audioFormat);
    }

    @Test
    void cleanupDropsDataAndFormat() {
        var buffer = new SoundBuffer(data, format);
        buffer.cleanup();
        assertNull(buffer.audioData);
        assertNull(buffer.audioFormat);
    }

    @Test
    void trimKeepsTheFirstBytesOnlyWhenThereAreMore() {
        var buffer = new SoundBuffer(data, format);
        buffer.trimData(20);
        assertSame(data, buffer.audioData);
        buffer.trimData(8);
        assertSame(data, buffer.audioData);
        buffer.trimData(3);
        assertArrayEquals(new byte[] {1, 2, 3}, buffer.audioData);
        assertSame(format, buffer.audioFormat);
    }

    /** A length of zero drops the data altogether. */
    @Test
    void trimToNothingDropsTheData() {
        var buffer = new SoundBuffer(data, format);
        buffer.trimData(0);
        assertNull(buffer.audioData);
    }
}
