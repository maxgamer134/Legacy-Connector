package org.kylebeep.legacyconnector.core.client;

import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import org.kylebeep.legacyconnector.v1_12_2.client.Fields1122;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyAttenuation;

/**
 * The volume and pitch a sound of the game was started with, without those of the file the engine picks for it: what an old sound object held. They are
 * known before the engine has picked a file, when {@code getVolume} itself cannot answer yet; the old sound events come at that moment.
 */
public final class OwnLoudness {
    private OwnLoudness() {}

    public static float volume(SoundInstance sound) {
        sound = inner(sound);
        if (sound instanceof AbstractSoundInstance && Fields1122.get(AbstractSoundInstance.class, sound, "volume") instanceof Float own) return own;
        return sound.getSound() == null ? 1.0F : sound.getVolume();
    }

    public static float pitch(SoundInstance sound) {
        sound = inner(sound);
        if (sound instanceof AbstractSoundInstance && Fields1122.get(AbstractSoundInstance.class, sound, "pitch") instanceof Float own) return own;
        return sound.getSound() == null ? 1.0F : sound.getPitch();
    }

    /** The sound inside the layer's 1.7.10 fall-off. */
    private static SoundInstance inner(SoundInstance sound) {
        return sound instanceof LegacyAttenuation wrapped ? wrapped.mcc$inner() : sound;
    }
}
