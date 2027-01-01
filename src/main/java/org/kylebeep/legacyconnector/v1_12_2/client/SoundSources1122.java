package org.kylebeep.legacyconnector.v1_12_2.client;

import com.mojang.blaze3d.audio.Channel;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import legacyconnector.v1_12_2.paulscode.sound.FilenameURL;
import legacyconnector.v1_12_2.paulscode.sound.Source;
import legacyconnector.v1_12_2.paulscode.sound.SoundSystemConfig;
import legacyconnector.v1_12_2.paulscode.sound.libraries.SourceLWJGLOpenAL;
import net.minecraft.client.resources.sounds.SoundInstance;
import org.lwjgl.openal.AL10;
import org.slf4j.LoggerFactory;

/**
 * 1.12.2 played every sound of the game through a {@link SourceLWJGLOpenAL}, and coremods changed that class to reach the OpenAL source of each (reverb in
 * a dimension). When one did, every sound the modern engine starts gets such a source, and its changed method runs on the sound thread with the
 * sound's OpenAL source. Otherwise nothing is made.
 */
final class SoundSources1122 {
    private static final boolean CHANGED = changed(SourceLWJGLOpenAL.class);
    private static final AtomicBoolean FAILED = new AtomicBoolean();

    private SoundSources1122() {}

    /** Whether the class has a method of a coremod's mixin (CoremodMethodEnds, CoremodInPlaceSwaps). */
    static boolean changed(Class<?> type) {
        return Arrays.stream(type.getDeclaredMethods()).map(java.lang.reflect.Method::getName)
                .anyMatch(n -> n.contains("mcc$swap$") || n.contains("mcc$head$") || n.contains("mcc$tail$"));
    }

    /** The engine has started {@code sound} on {@code channel}; on the sound thread, which has the OpenAL context. */
    static void started(SoundInstance sound, Channel channel, boolean streamed) {
        if (!CHANGED) return;
        try {
            int id = Ids.SOURCE.getInt(channel);
            float pitch = AL10.alGetSourcef(id, AL10.AL_PITCH);
            Source source = LegacySoundSystem1122.sourceOf(sound);
            if (source == null) source = made(sound, streamed, pitch, AL10.alGetSourcef(id, AL10.AL_GAIN), AL10.alGetSourcef(id, AL10.AL_MAX_DISTANCE));
            if (source instanceof SourceLWJGLOpenAL s) s.mcc$started(id, pitch);
        } catch (Throwable e) { // a coremod's code: the sound plays on
            if (FAILED.compareAndSet(false, true)) LoggerFactory.getLogger("LegacyConnector/Sound").warn("What a coremod does to each sound failed (said once)", e);
        }
    }

    /** What the old sound manager made for a sound of the game. */
    static SourceLWJGLOpenAL made(SoundInstance sound, boolean streamed, float pitch, float gain, float distance) {
        boolean fades = sound.getAttenuation() == SoundInstance.Attenuation.LINEAR;
        var source = new SourceLWJGLOpenAL(null, null, false, streamed, sound.isLooping(), UUID.randomUUID().toString(), new FilenameURL(null, sound.getSound().getPath().toString()), null,
                (float) sound.getX(), (float) sound.getY(), (float) sound.getZ(), fades ? SoundSystemConfig.ATTENUATION_LINEAR : SoundSystemConfig.ATTENUATION_NONE,
                fades ? distance : 0.0F, true);
        source.setPitch(pitch);
        source.sourceVolume = gain;
        return source;
    }

    private static final class Ids {
        static final Field SOURCE;

        static {
            try {
                SOURCE = Channel.class.getDeclaredField("source");
                SOURCE.setAccessible(true);
            } catch (NoSuchFieldException e) {
                throw new ExceptionInInitializerError(e);
            }
        }
    }
}
