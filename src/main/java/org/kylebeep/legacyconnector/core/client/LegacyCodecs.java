package org.kylebeep.legacyconnector.core.client;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.nio.ByteBuffer;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import legacyconnector.v1_12_2.paulscode.sound.ICodec;
import legacyconnector.v1_12_2.paulscode.sound.SoundBuffer;

/**
 * paulscode's built-in codecs (SoundSystemConfig's "ogg" and "wav"): they decode a file into PCM sound buffers, as CodecJOrbis and CodecWav
 * did, for mods that read sound data themselves. Ogg uses the game's own Vorbis decoder (client only); wav uses the JDK's.
 * They are 1.12 codecs, which are 1.7.10 codecs too.
 */
public final class LegacyCodecs {
    private LegacyCodecs() {}

    /**
     * Makes a new codec for the file when it is not Ogg Vorbis read by the game: a mod registered one of its own for the extension, or it is a wave file.
     * Null for what the game's decoder reads.
     */
    public static java.util.function.Supplier<legacyconnector.v1_7_10.paulscode.sound.ICodec> ofAMod(String filename) {
        Object codec = legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.mcc$codecClass(filename);
        if (codec == null) return null;
        String name = codec instanceof Class<?> c ? c.getName() : codec.toString();
        if (name.endsWith("$Wav") || name.endsWith("paulscode.sound.codecs.CodecWav")) return Wav::new;
        if (!(codec instanceof Class<?> c) || Ogg.class.isAssignableFrom(c) || name.endsWith("paulscode.sound.codecs.CodecJOrbis")) return null;
        return () -> legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.getCodec(filename);
    }

    /** Chunks read() hands out (paulscode's streaming buffer size). */
    private static int chunk() {
        return Math.max(4096, legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.getStreamingBufferSize());
    }

    private static byte[] reverse(byte[] data, boolean reverse) {
        if (!reverse || data == null) return data;
        for (int i = 0; i + 1 < data.length; i += 2) {
            byte t = data[i];
            data[i] = data[i + 1];
            data[i + 1] = t;
        }
        return data;
    }

    /** Ogg Vorbis through the game's JOrbis decoder. */
    public static class Ogg implements ICodec {
        private net.minecraft.client.sounds.JOrbisAudioStream stream;
        private AudioFormat format;
        private boolean reverse;
        private boolean end;

        @Override public void reverseByteOrder(boolean b) { reverse = b; }

        @Override
        public boolean initialize(URL url) {
            cleanup();
            InputStream in = null;
            try {
                in = url.openStream();
                stream = new net.minecraft.client.sounds.JOrbisAudioStream(in);
                format = stream.getFormat();
                end = false;
                return true;
            } catch (Exception e) {
                if (in != null && stream == null) {
                    try {
                        in.close();
                    } catch (java.io.IOException closing) {
                        // nothing was read from it
                    }
                }
                legacyconnector.v1_12_2.paulscode.sound.SoundSystemConfig.getLogger().errorMessage("CodecJOrbis", "Cannot open " + url + ": " + e, 0);
                return false;
            }
        }

        @Override public boolean initialized() { return stream != null; }

        @Override
        public SoundBuffer read() {
            if (stream == null || end) return null;
            try {
                ByteBuffer pcm = stream.read(chunk());
                if (pcm == null || !pcm.hasRemaining()) {
                    end = true;
                    return null;
                }
                byte[] data = new byte[pcm.remaining()];
                pcm.get(data);
                return new SoundBuffer(reverse(data, reverse), format);
            } catch (Exception e) {
                end = true;
                return null;
            }
        }

        @Override
        public SoundBuffer readAll() {
            if (stream == null) return null;
            try {
                ByteBuffer pcm = stream.readAll();
                byte[] data = new byte[pcm.remaining()];
                pcm.get(data);
                end = true;
                return new SoundBuffer(reverse(data, reverse), format);
            } catch (Exception e) {
                end = true;
                return null;
            }
        }

        @Override public boolean endOfStream() { return end; }

        @Override
        public void cleanup() {
            if (stream != null) {
                try {
                    stream.close();
                } catch (Exception e) {
                    // closing
                }
            }
            stream = null;
        }

        @Override public AudioFormat getAudioFormat() { return format; }
    }

    /** Wave files through the JDK's audio reader. */
    public static final class Wav implements ICodec {
        private AudioInputStream stream;
        private boolean reverse;
        private boolean end;

        @Override public void reverseByteOrder(boolean b) { reverse = b; }

        @Override
        public boolean initialize(URL url) {
            cleanup();
            try {
                stream = AudioSystem.getAudioInputStream(new java.io.BufferedInputStream(url.openStream()));
                end = false;
                return true;
            } catch (Exception e) {
                legacyconnector.v1_12_2.paulscode.sound.SoundSystemConfig.getLogger().errorMessage("CodecWav", "Cannot open " + url + ": " + e, 0);
                return false;
            }
        }

        @Override public boolean initialized() { return stream != null; }

        @Override
        public SoundBuffer read() {
            if (stream == null || end) return null;
            try {
                byte[] buf = new byte[chunk()];
                int n = stream.readNBytes(buf, 0, buf.length);
                if (n <= 0) {
                    end = true;
                    return null;
                }
                if (n < buf.length) end = true;
                return new SoundBuffer(reverse(java.util.Arrays.copyOf(buf, n), reverse), stream.getFormat());
            } catch (Exception e) {
                end = true;
                return null;
            }
        }

        @Override
        public SoundBuffer readAll() {
            if (stream == null) return null;
            try {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                stream.transferTo(out);
                end = true;
                return new SoundBuffer(reverse(out.toByteArray(), reverse), stream.getFormat());
            } catch (Exception e) {
                end = true;
                return null;
            }
        }

        @Override public boolean endOfStream() { return end; }

        @Override
        public void cleanup() {
            if (stream != null) {
                try {
                    stream.close();
                } catch (Exception e) {
                    // closing
                }
            }
            stream = null;
        }

        @Override public AudioFormat getAudioFormat() { return stream == null ? null : stream.getFormat(); }
    }
}
