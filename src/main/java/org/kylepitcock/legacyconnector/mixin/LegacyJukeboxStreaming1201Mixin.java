package org.kylepitcock.legacyconnector.mixin;

import javax.annotation.Nullable;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.JukeboxSong;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyJukeboxSongs;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyRecordItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.20.1's {@code LevelRenderer.playStreamingMusic(SoundEvent, BlockPos, RecordItem)}, put back so legacy injections into it still have a target ({@code E}
 * row); 1.21.1 plays a jukebox through {@code playJukeboxSong(Holder<JukeboxSong>, BlockPos)}, which runs it first. Its shape is the old one: the sound
 * still playing there stops, then (second jump) a sound is started; an injection that cancels before that point (the record is played another way)
 * cancels 1.21.1's playing too. The record is the legacy disc of the song, or null for a disc that is not one.
 */
@Mixin(value = LevelRenderer.class, priority = 100)
public abstract class LegacyJukeboxStreaming1201Mixin {
    @Unique
    private boolean legacyconnector$play;

    @Shadow
    protected abstract void stopJukeboxSong(BlockPos pos);

    public void playStreamingMusic(@Nullable SoundEvent sound, BlockPos pos, @Nullable LegacyRecordItem record) {
        if (pos != null) this.stopJukeboxSong(pos);
        if (sound != null) this.legacyconnector$play = true;
    }

    @Inject(method = "playJukeboxSong", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$streamingMusic(Holder<JukeboxSong> song, BlockPos pos, CallbackInfo ci) {
        this.legacyconnector$play = false;
        playStreamingMusic(song.value().soundEvent().value(), pos, LegacyJukeboxSongs.discOf(song));
        if (!this.legacyconnector$play) ci.cancel();
    }
}
