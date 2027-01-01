package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URL;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import javax.sound.sampled.AudioFormat;
import legacyconnector.v1_12_2.paulscode.sound.ICodec;
import legacyconnector.v1_12_2.paulscode.sound.SoundBuffer;
import legacyconnector.v1_12_2.paulscode.sound.SoundSystemConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A kind of file a mod registered a codec for is read by that codec, as the old sound library read it. */
class CodecStreamTest {
    static final List<String> LOG = new ArrayList<>();
    static int bits;

    /** Ten bytes, in pieces of four, four and two. */
    public static final class Ten implements ICodec {
        private int read;

        @Override public void reverseByteOrder(boolean b) { LOG.add("reverse " + b); }
        @Override public boolean initialize(URL url) { LOG.add("open"); return true; }
        @Override public boolean initialized() { return true; }
        @Override public SoundBuffer read() { return piece(Math.min(4, 10 - read)); }
        @Override public SoundBuffer readAll() { LOG.add("all"); return piece(10); }
        @Override public boolean endOfStream() { return read == 10; }
        @Override public void cleanup() { LOG.add("closed"); }
        @Override public AudioFormat getAudioFormat() { return new AudioFormat(22050, bits, 1, true, false); }

        private SoundBuffer piece(int n) {
            byte[] data = new byte[n];
            for (int i = 0; i < n; i++) data[i] = (byte) read++;
            return new SoundBuffer(data, getAudioFormat());
        }
    }

    @BeforeEach
    void start() {
        LOG.clear();
        bits = 16;
        SoundSystemConfig.setCodec("lctten", Ten.class);
    }

    private static CodecStream open(boolean whole, boolean loop) throws IOException {
        return new CodecStream(LegacyCodecs.ofAMod("tune.lctten"), new URL("file:/none/tune.lctten"), whole, loop);
    }

    private static byte[] bytes(ByteBuffer b) {
        assertTrue(b.isDirect(), "OpenAL takes only memory outside the heap");
        byte[] out = new byte[b.remaining()];
        b.get(out);
        return out;
    }

    private static byte[] counted(int from, int to) {
        byte[] out = new byte[to - from];
        for (int i = 0; i < out.length; i++) out[i] = (byte) (from + i);
        return out;
    }

    @Test
    void anOrdinarySourceReadsTheWholeFileAtOnce() throws Exception {
        try (var stream = open(true, false)) {
            assertEquals(List.of("reverse true", "open", "all", "closed"), LOG);
            assertEquals(22050, stream.getFormat().getSampleRate());
            assertArrayEquals(counted(0, 6), bytes(stream.read(7)), "whole samples");
            assertArrayEquals(counted(6, 10), bytes(stream.read(100)));
            assertNull(stream.read(100));
        }
        assertArrayEquals(counted(0, 10), bytes(open(true, false).readAll()));
    }

    @Test
    void aStreamingSourceReadsPieceByPiece() throws Exception {
        var stream = open(false, false);
        assertEquals(List.of("reverse true", "open"), LOG);
        assertArrayEquals(counted(0, 6), bytes(stream.read(6)));
        assertArrayEquals(counted(6, 10), bytes(stream.read(6)));
        assertNull(stream.read(6));
        stream.close();
        assertEquals("closed", LOG.getLast());
    }

    @Test
    void aLoopBeginsAgain() throws Exception {
        for (boolean whole : new boolean[] {true, false}) {
            var stream = open(whole, true);
            assertArrayEquals(counted(0, 8), bytes(stream.read(8)));
            assertArrayEquals(new byte[] {8, 9, 0, 1, 2, 3, 4, 5}, bytes(stream.read(8)), "whole " + whole);
            stream.close();
        }
    }

    @Test
    void whatOpenAlCannotPlayIsRefused() {
        bits = 24;
        assertThrows(IOException.class, () -> open(true, false));
        assertEquals("closed", LOG.getLast());
    }

    @Test
    void theGameReadsOggItself() {
        assertNull(LegacyCodecs.ofAMod("a.ogg"));
        assertNull(LegacyCodecs.ofAMod("a.unknownkind"));
        assertNull(LegacyCodecs.ofAMod(null));
        assertNotNull(LegacyCodecs.ofAMod("a.wav"));
        assertNotNull(LegacyCodecs.ofAMod("A.LCTTEN"));
        SoundSystemConfig.setCodec("lctogg", legacyconnector.v1_12_2.paulscode.sound.codecs.CodecJOrbis.class);
        assertNull(LegacyCodecs.ofAMod("a.lctogg"));
    }
}
