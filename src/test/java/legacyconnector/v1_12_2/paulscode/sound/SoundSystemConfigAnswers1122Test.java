package legacyconnector.v1_12_2.paulscode.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URL;
import javax.sound.sampled.AudioFormat;
import org.junit.jupiter.api.Test;

/** paulscode's global settings. */
class SoundSystemConfigAnswers1122Test {
    /** A mod's decoder. */
    public static final class ModCodec implements ICodec {
        public ModCodec() {}

        @Override public void reverseByteOrder(boolean b) {}
        @Override public boolean initialize(URL url) { return true; }
        @Override public boolean initialized() { return true; }
        @Override public SoundBuffer read() { return null; }
        @Override public SoundBuffer readAll() { return null; }
        @Override public boolean endOfStream() { return true; }
        @Override public void cleanup() {}
        @Override public AudioFormat getAudioFormat() { return null; }
    }

    /** THREAD_SYNC is a plain lock object. */
    @Test
    void theLockIsAPlainObject() {
        assertNotNull(SoundSystemConfig.THREAD_SYNC);
        assertEquals(Object.class, SoundSystemConfig.THREAD_SYNC.getClass());
    }

    /** 128 KiB unless a mod changes it. */
    @Test
    void theStreamingBufferIs128KiB() {
        assertEquals(131072, SoundSystemConfig.getStreamingBufferSize());
    }

    @Test
    void aCodecDecodesTheExtensionItIsSetFor() throws Exception {
        SoundSystemConfig.setCodec("answerscodec", ModCodec.class);
        assertInstanceOf(ModCodec.class, SoundSystemConfig.getCodec("music.answerscodec"));
        assertInstanceOf(ModCodec.class, SoundSystemConfig.getCodec("MUSIC.ANSWERSCODEC"));
    }

    /** paulscode throws for a null extension, a null class, and a class that is not an ICodec. */
    @Test
    void setCodecRefusesWhatIsNoCodec() {
        assertThrows(SoundSystemException.class, () -> SoundSystemConfig.setCodec(null, ModCodec.class));
        assertThrows(SoundSystemException.class, () -> SoundSystemConfig.setCodec("answersbad", null));
        assertThrows(SoundSystemException.class, () -> SoundSystemConfig.setCodec("answersbad", String.class));
    }

    @Test
    void theQueueFormatSwitchIsKept() {
        boolean before = SoundSystemConfig.getStreamQueueFormatsMatch();
        try {
            SoundSystemConfig.setStreamQueueFormatsMatch(true);
            assertTrue(SoundSystemConfig.getStreamQueueFormatsMatch());
            SoundSystemConfig.setStreamQueueFormatsMatch(false);
            assertFalse(SoundSystemConfig.getStreamQueueFormatsMatch());
        } finally {
            SoundSystemConfig.setStreamQueueFormatsMatch(before);
        }
    }
}
