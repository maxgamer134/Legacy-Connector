package org.kylebeep.legacyconnector.core.client;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URL;
import java.nio.ByteBuffer;
import java.util.function.Supplier;
import javax.sound.sampled.AudioFormat;
import legacyconnector.v1_7_10.paulscode.sound.ICodec;
import legacyconnector.v1_7_10.paulscode.sound.SoundBuffer;
import net.minecraft.client.sounds.AudioStream;

/**
 * A file read by a mod's own paulscode codec ({@code SoundSystemConfig.setCodec}), for the game's sound engine. As in the original library the whole file is
 * read at once for an ordinary source and piece by piece for a streaming one, and the codec is told first that the library wants the other byte order.
 */
public final class CodecStream implements AudioStream {
    private final Supplier<ICodec> codecs;
    private final URL url;
    private final boolean whole, loop;
    private final AudioFormat format;
    private ICodec codec;
    /** What was read and not yet handed out, from {@link #at} on; null at the end. */
    private byte[] held;
    private int at;

    public CodecStream(Supplier<ICodec> codecs, URL url, boolean whole, boolean loop) throws IOException {
        this.codecs = codecs;
        this.url = url;
        this.whole = whole;
        this.loop = loop;
        try {
            open();
            SoundBuffer first = whole ? codec.readAll() : next();
            if (first == null || first.audioData == null || first.audioData.length == 0) throw new IOException("The codec read nothing from " + url);
            AudioFormat told = first.audioFormat != null ? first.audioFormat : codec.getAudioFormat();
            int channels = told == null ? 0 : told.getChannels(), bits = told == null ? 0 : told.getSampleSizeInBits();
            if (channels != 1 && channels != 2 || bits != 8 && bits != 16) throw new IOException("Not a format OpenAL plays: " + told);
            format = new AudioFormat(told.getSampleRate(), bits, channels, bits == 16, false);
            held = first.audioData;
        } catch (RuntimeException | LinkageError e) {
            close();
            throw new IOException("The codec of " + url + " failed: " + e, e);
        } catch (IOException e) {
            close();
            throw e;
        }
        if (whole) close(); // the library let go of the codec at once
    }

    private void open() throws IOException {
        codec = codecs.get();
        if (codec == null) throw new IOException("No codec for " + url);
        codec.reverseByteOrder(true);
        codec.initialize(url);
    }

    private SoundBuffer next() {
        return codec.endOfStream() ? null : codec.read();
    }

    /** Whether there is something in {@link #held} now. */
    private boolean fill() throws IOException {
        if (held != null && at < held.length) return true;
        if (held == null) return false;
        at = 0;
        if (whole) {
            if (!loop) held = null;
            return held != null;
        }
        try {
            SoundBuffer b = next();
            if ((b == null || b.audioData == null) && loop) {
                close();
                open();
                b = next();
            }
            held = b == null || b.audioData == null || b.audioData.length == 0 ? null : b.audioData;
        } catch (RuntimeException | LinkageError e) {
            held = null;
            throw new IOException("The codec of " + url + " failed: " + e, e);
        }
        return held != null;
    }

    /** Everything that is left; only for a file that does not repeat. */
    public ByteBuffer readAll() throws IOException {
        var out = new ByteArrayOutputStream();
        for (ByteBuffer b = loop ? null : read(1 << 16); b != null; b = read(1 << 16)) {
            byte[] bytes = new byte[b.remaining()];
            b.get(bytes);
            out.write(bytes);
        }
        return direct(out.toByteArray(), out.size());
    }

    /** At most {@code size} bytes, in whole frames; null at the end. */
    @Override
    public ByteBuffer read(int size) throws IOException {
        int frame = format.getFrameSize();
        size = Math.max(frame, size - size % frame);
        byte[] out = new byte[size];
        int n = 0;
        while (n < size && fill()) {
            int part = Math.min(size - n, held.length - at);
            System.arraycopy(held, at, out, n, part);
            at += part;
            n += part;
        }
        n -= n % frame;
        return n == 0 ? null : direct(out, n);
    }

    private static ByteBuffer direct(byte[] bytes, int length) {
        return ByteBuffer.allocateDirect(length).put(bytes, 0, length).flip();
    }

    @Override
    public AudioFormat getFormat() {
        return format;
    }

    @Override
    public void close() {
        ICodec c = codec;
        codec = null;
        if (c == null) return;
        try {
            c.cleanup();
        } catch (RuntimeException | LinkageError e) {
            // the file is done with
        }
    }
}
