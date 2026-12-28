package org.kylebeep.legacyconnector.v1_19_2.migrate;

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

    /**
     * 1.19.2's {@code SoundEvent.CODEC}: a sound event by its id, written as the plain id. From 1.19.3 on the field is a codec of holders, so a mod
     * encoding its own record with it handed a SoundEvent where a Holder was expected (Selene's soft fluids: a ClassCastException for every fluid
     * synced). Read back: the registered event of that id, else a variable-range one, as 1.19.2's {@code new SoundEvent(id)}.
     */
    public static com.mojang.serialization.Codec<SoundEvent> codec1192() {
        return CODEC_1192;
    }

    private static final com.mojang.serialization.Codec<SoundEvent> CODEC_1192 = net.minecraft.resources.Identifier.CODEC.xmap(
            id -> BuiltInRegistries.SOUND_EVENT.getOptional(id).orElseGet(() -> SoundEvent.createVariableRangeEvent(id)), SoundEvent::getLocation);
}
