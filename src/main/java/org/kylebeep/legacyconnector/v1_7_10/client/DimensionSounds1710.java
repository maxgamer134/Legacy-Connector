package org.kylebeep.legacyconnector.v1_7_10.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

/**
 * The sound events of 1.4.7 to 1.7.10. A dimension whose sounds are quiet (a vacuum) is the mod's own handler's work: it knows who breathes and who hears by radio.
 */
public final class DimensionSounds1710 {
    private DimensionSounds1710() {}

    public static void register(IEventBus gameBus) {
        // 1.7.10's PlaySoundEvent17: handlers may silence a sound or play another in its place
        gameBus.addListener((PlaySoundEvent e) -> {
            SoundInstance sound = e.getSound();
            var forge = legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
            if (sound == null || !forge.mcc$hasListeners(legacyconnector.v1_7_10.net.minecraftforge.client.event.sound.PlaySoundEvent17.class)) return;
            // The event fires before the engine resolved the instance; an unresolved one has no volume yet.
            sound.resolve(Minecraft.getInstance().getSoundManager());
            if (sound.getSound() == null) return;
            try {
                var legacy = legacy(sound);
                var event = new legacyconnector.v1_7_10.net.minecraftforge.client.event.sound.PlaySoundEvent17(
                        legacyconnector.v1_7_10.net.minecraft.client.audio.SoundManager.INSTANCE, legacy,
                        legacyconnector.v1_7_10.net.minecraft.client.audio.SoundCategory.mcc$of(sound.getSource()));
                forge.post(event);
                if (event.result == null) e.setSound(null);
                else if (event.result != legacy) e.setSound(legacyconnector.v1_7_10.net.minecraft.client.audio.SoundHandler.INSTANCE.mcc$instead(event.result, legacy, sound));
            } catch (RuntimeException | LinkageError ex) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Sound").warn("A PlaySoundEvent17 handler failed: {}", ex.toString());
            }
        });
        // 1.4.7 to 1.6.4's PlaySoundEvent (name, position, volume, pitch; result null silences the sound)
        gameBus.addListener((PlaySoundEvent e) -> {
            SoundInstance sound = e.getSound();
            var forge = legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
            if (sound == null || !forge.mcc$hasListeners(legacyconnector.v1_6_4.net.minecraftforge.client.event.sound.PlaySoundEvent.class)) return;
            sound.resolve(Minecraft.getInstance().getSoundManager());
            if (sound.getSound() == null) return;
            try {
                var event = new legacyconnector.v1_6_4.net.minecraftforge.client.event.sound.PlaySoundEvent(
                        legacyconnector.v1_7_10.net.minecraft.client.audio.SoundManager.INSTANCE,
                        org.kylebeep.legacyconnector.v1_7_10.bridge.SoundNames1710.before17(sound.getLocation()),
                        (float) sound.getX(), (float) sound.getY(), (float) sound.getZ(), sound.getVolume(), sound.getPitch());
                forge.post(event);
                if (event.result == null) e.setSound(null);
            } catch (RuntimeException | LinkageError ex) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Sound").warn("A PlaySoundEvent handler failed: {}", ex.toString());
            }
        });
        // 1.5.2 to 1.6.4's PlayStreamingEvent (a disc playing in a jukebox) and PlayBackgroundMusicEvent (a music track starting); result null silences the sound
        gameBus.addListener((PlaySoundEvent e) -> {
            SoundInstance sound = e.getSound();
            var forge = legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
            if (sound == null) return;
            SoundSource source = sound.getSource();
            boolean record = source == SoundSource.RECORDS;
            boolean music = source == SoundSource.MUSIC;
            if (!record && !music) return;
            if (record && !forge.mcc$hasListeners(legacyconnector.v1_6_4.net.minecraftforge.client.event.sound.PlayStreamingEvent.class)) return;
            if (music && !forge.mcc$hasListeners(legacyconnector.v1_6_4.net.minecraftforge.client.event.sound.PlayBackgroundMusicEvent.class)) return;
            String path = sound.getLocation().getPath();
            String name = path.substring(path.lastIndexOf('.') + 1);
            try {
                if (record) {
                    var event = new legacyconnector.v1_6_4.net.minecraftforge.client.event.sound.PlayStreamingEvent(
                            legacyconnector.v1_7_10.net.minecraft.client.audio.SoundManager.INSTANCE, name,
                            (float) sound.getX(), (float) sound.getY(), (float) sound.getZ());
                    forge.post(event);
                    if (event.result == null) e.setSound(null);
                } else {
                    var event = new legacyconnector.v1_6_4.net.minecraftforge.client.event.sound.PlayBackgroundMusicEvent(
                            legacyconnector.v1_7_10.net.minecraft.client.audio.SoundManager.INSTANCE,
                            new legacyconnector.v1_6_4.net.minecraft.client.audio.SoundPoolEntry(name, null));
                    forge.post(event);
                    if (event.result == null) e.setSound(null);
                }
            } catch (RuntimeException | LinkageError ex) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Sound").warn("A streaming sound handler failed: {}", ex.toString());
            }
        });
        // 1.7.10's source events: a sound's channel started (uuid names it while it plays)
        gameBus.addListener((net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent e) -> {
            var forge = legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
            if (!forge.mcc$hasListeners(legacyconnector.v1_7_10.net.minecraftforge.client.event.sound.PlaySoundSourceEvent.class)) return;
            postSource(forge, new legacyconnector.v1_7_10.net.minecraftforge.client.event.sound.PlaySoundSourceEvent(
                    legacyconnector.v1_7_10.net.minecraft.client.audio.SoundManager.INSTANCE, legacy(e.getSound()), uuid(e.getChannel())));
        });
        gameBus.addListener((net.neoforged.neoforge.client.event.sound.PlayStreamingSourceEvent e) -> {
            var forge = legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
            if (!forge.mcc$hasListeners(legacyconnector.v1_7_10.net.minecraftforge.client.event.sound.PlayStreamingSourceEvent.class)) return;
            postSource(forge, new legacyconnector.v1_7_10.net.minecraftforge.client.event.sound.PlayStreamingSourceEvent(
                    legacyconnector.v1_7_10.net.minecraft.client.audio.SoundManager.INSTANCE, legacy(e.getSound()), uuid(e.getChannel())));
        });
    }

    private static legacyconnector.v1_7_10.net.minecraft.client.audio.ISound legacy(SoundInstance sound) {
        return legacyconnector.v1_7_10.net.minecraft.client.audio.SoundHandler.INSTANCE.mcc$legacy(sound);
    }

    /** A stable name for a playing channel (1.7.10 named sources by a random UUID). */
    private static String uuid(Object channel) {
        return channel == null ? "" : new java.util.UUID(0L, System.identityHashCode(channel)).toString();
    }

    private static void postSource(legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.EventBus forge,
            legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event event) {
        try {
            forge.post(event);
        } catch (RuntimeException | LinkageError ex) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Sound").warn("A legacy sound source handler failed: {}", ex.toString());
        }
    }
}
