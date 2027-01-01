package legacyconnector.v1_12_2.paulscode.sound;

import javax.sound.sampled.AudioFormat;

/** paulscode's block of decoded audio for 1.12.2 mods (the 1.7.10 shim's, which keeps the data and its format). */
public class SoundBuffer extends legacyconnector.v1_7_10.paulscode.sound.SoundBuffer {
    public SoundBuffer(byte[] audioData, AudioFormat audioFormat) {
        super(audioData, audioFormat);
    }

    @Override
    public void cleanup() {
        super.cleanup();
    }

    @Override
    public void trimData(int maxLength) {
        super.trimData(maxLength);
    }
}
