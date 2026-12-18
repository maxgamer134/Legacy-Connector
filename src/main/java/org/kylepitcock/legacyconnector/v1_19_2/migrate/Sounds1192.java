package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.Music;
import net.minecraft.sounds.Musics;
import net.minecraft.sounds.SoundEvent;

/**
 * Forward stage C (1.19.2 -> 1.20.1): music took a {@link SoundEvent} in 1.19.2 and a holder of one from 1.19.3 on. The sound is the registry's
 * holder when it is registered (or is registered later: the holder follows the registry), else a direct one. Rows: forward/1.19.2/mc-calls.tsv.
 */
public final class Sounds1192 {
    private Sounds1192() {}

    public static Holder<SoundEvent> holder(SoundEvent sound) {
        return BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound);
    }

    /** {@code Musics.createGameMusic(SoundEvent)}. */
    public static Music createGameMusic(SoundEvent sound) {
        return Musics.createGameMusic(holder(sound));
    }

    /** {@code BiomeSpecialEffects.Builder.ambientLoopSound(sound)}: the builder takes the sound's holder since 1.19.3. */
    public static net.minecraft.world.level.biome.BiomeSpecialEffects.Builder ambientLoopSound(net.minecraft.world.level.biome.BiomeSpecialEffects.Builder builder,
            SoundEvent sound) {
        return builder.ambientLoopSound(holder(sound));
    }
}
