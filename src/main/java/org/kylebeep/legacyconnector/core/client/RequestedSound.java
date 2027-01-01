package org.kylebeep.legacyconnector.core.client;

import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;

/**
 * The volume and pitch a sound was asked for. Up to 1.7.10 a sound's own volume and pitch were just that, and the sound manager multiplied in the chosen
 * recording's ({@code sounds.json}) when it started it; today's sound answers with both multiplied. A mod told of the product that plays the sound again
 * with a changed volume or pitch would have the recording's counted twice.
 */
public final class RequestedSound {
    private RequestedSound() {}

    /** Whether a class answers with its own volume or pitch: then there is no other value to tell of. */
    private static final ClassValue<boolean[]> OWN = new ClassValue<>() {
        @Override
        protected boolean[] computeValue(Class<?> type) {
            return new boolean[] {own(type, "getVolume"), own(type, "getPitch")};
        }
    };

    private static boolean own(Class<?> type, String method) {
        try {
            return type.getMethod(method).getDeclaringClass() != AbstractSoundInstance.class;
        } catch (ReflectiveOperationException | LinkageError e) {
            return true;
        }
    }

    /** Whether the two below are without the recording's own: it is multiplied in by whoever plays the sound. */
    public static boolean apart(SoundInstance sound) {
        return sound instanceof AbstractSoundInstance && !OWN.get(sound.getClass())[0] && !OWN.get(sound.getClass())[1];
    }

    public static float volume(SoundInstance sound) {
        if (sound instanceof AbstractSoundInstance asked && !OWN.get(sound.getClass())[0]) return asked.volume;
        return sound.getSound() == null ? 1.0F : sound.getVolume();
    }

    public static float pitch(SoundInstance sound) {
        if (sound instanceof AbstractSoundInstance asked && !OWN.get(sound.getClass())[1]) return asked.pitch;
        return sound.getSound() == null ? 1.0F : sound.getPitch();
    }
}
