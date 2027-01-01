package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.client.audio.ISound;
import legacyconnector.v1_12_2.net.minecraft.client.audio.PositionedSoundRecord;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.SoundCategory;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.sound.PlaySoundEvent;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;

/** SoundManager.playSound returned when a PlaySoundEvent handler took the sound away: isSoundPlaying is false for it at once. */
class RefusedSound1122Test {
    public static final class Refuses {
        @SubscribeEvent
        public void played(PlaySoundEvent event) {
            event.setResultSound(null);
        }
    }

    private static ISound hum() {
        return new PositionedSoundRecord(new ResourceLocation("testmod", "hum"), SoundCategory.BLOCKS, 1.0F, 1.0F, false, 0, ISound.AttenuationType.NONE, 0, 0, 0);
    }

    @Test
    void aRefusedSoundIsNotPlaying() throws ReflectiveOperationException {
        GameForTests.boot();
        try (var game = new RunningGame()) {
            var manager = Allocated.of(SoundManager.class);
            Allocated.set(manager, SoundManager.class, "soundEngine", Allocated.of(SoundEngine.class)); // not loaded: it plays nothing
            Allocated.set(game.minecraft, Minecraft.class, "soundManager", manager);
            Allocated.set(game.minecraft, Minecraft.class, "gameThread", Thread.currentThread());
            ISound kept = hum(), refused = hum();
            LegacySounds1122.play(kept, 0);
            LegacySounds1122.play(refused, 0);
            assertTrue(LegacySounds1122.isPlaying(kept), "just started");
            assertTrue(LegacySounds1122.isPlaying(refused), "just started");
            var mod = new Refuses();
            MinecraftForge.EVENT_BUS.register(mod);
            try {
                var made = LegacySounds1122.class.getDeclaredField("PLAYING");
                made.setAccessible(true);
                var instance = (net.minecraft.client.resources.sounds.SoundInstance) ((java.lang.ref.WeakReference<?>) ((java.util.Map<?, ?>) made.get(null)).get(refused)).get();
                var handler = InputEvents1122.class.getDeclaredMethod("onSound", net.neoforged.neoforge.client.event.sound.PlaySoundEvent.class);
                handler.setAccessible(true);
                handler.invoke(null, new net.neoforged.neoforge.client.event.sound.PlaySoundEvent(null, instance));
            } finally {
                MinecraftForge.EVENT_BUS.unregister(mod);
            }
            assertFalse(LegacySounds1122.isPlaying(refused));
            assertTrue(LegacySounds1122.isPlaying(kept));
        }
    }
}
