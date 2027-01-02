package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.audio.SoundBuffer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.Util;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.LoopingAudioStream;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.vb1_7_3.client.AudioStreamsB173;
import org.slf4j.LoggerFactory;

/** Sound pool files that are not OGG (the games up to 1.6 played WAV too), by the id the engine asks their data for. */
public final class LegacyWavSounds {
    private static final Map<ResourceLocation, URL> FILES = new ConcurrentHashMap<>();

    private LegacyWavSounds() {}

    /** Records {@code url} as the data of {@code id} when it names a WAV file. */
    static void add(ResourceLocation id, URL url) {
        if (url.getPath().toLowerCase(Locale.ROOT).endsWith(".wav")) FILES.put(id, url);
    }

    public static boolean has(ResourceLocation id) {
        return FILES.containsKey(id);
    }

    /** The whole sound, decoded off the render thread. */
    public static CompletableFuture<SoundBuffer> buffer(ResourceLocation id) {
        return CompletableFuture.supplyAsync(() -> {
            try (InputStream in = FILES.get(id).openStream(); AudioStream stream = AudioStreamsB173.open(in)) {
                return new SoundBuffer(all(stream), stream.getFormat());
            } catch (IOException e) {
                throw failed(id, e);
            }
        }, Util.nonCriticalIoPool());
    }

    public static CompletableFuture<AudioStream> stream(ResourceLocation id, boolean looping) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                InputStream in = FILES.get(id).openStream();
                return looping ? new LoopingAudioStream(AudioStreamsB173::open, in) : AudioStreamsB173.open(in);
            } catch (IOException e) {
                throw failed(id, e);
            }
        }, Util.nonCriticalIoPool());
    }

    /** Everything the stream has, in one direct buffer. */
    static ByteBuffer all(AudioStream stream) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (ByteBuffer part = stream.read(1 << 16); part.hasRemaining(); part = stream.read(1 << 16)) {
            byte[] bytes = new byte[part.remaining()];
            part.get(bytes);
            out.writeBytes(bytes);
        }
        return ByteBuffer.allocateDirect(out.size()).order(ByteOrder.nativeOrder()).put(out.toByteArray()).flip();
    }

    private static CompletionException failed(ResourceLocation id, IOException e) {
        // the engine drops a sound whose data fails without a word
        LoggerFactory.getLogger("LegacyConnector/Sound").warn("Legacy sound file {} cannot be played: {}", FILES.get(id), e.toString());
        return new CompletionException(e);
    }
}
