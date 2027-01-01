package org.kylebeep.legacyconnector.mixinplugin.late.sounds;

import com.mojang.blaze3d.audio.Channel;
import com.mojang.blaze3d.audio.SoundBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;
import org.kylebeep.legacyconnector.v1_12_2.client.LegacySounds1122;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyAttenuation;

/** The game's sound engine is told to stop a sound before and after the sound's file is there, and what the source does is printed. */
public final class EarlyStopRun {
    private static final Map<SoundInstance, ChannelAccess.ChannelHandle> PLAYING = new HashMap<>();
    private static final ChannelAccess ACCESS = new ChannelAccess(null, Runnable::run);
    private static SoundEngine engine;
    private static int sources;

    private EarlyStopRun() {}

    /** What SoundEngine.play leaves behind while the file is being read. */
    private static ChannelAccess.ChannelHandle started(SoundInstance sound) throws ReflectiveOperationException {
        Channel channel = Allocated.of(Channel.class);
        Allocated.set(channel, Channel.class, "source", ++sources);
        Allocated.set(channel, Channel.class, "initialized", new AtomicBoolean(true));
        var handle = ACCESS.new ChannelHandle(channel);
        PLAYING.put(LegacyAttenuation.playing(sound), handle);
        return handle;
    }

    /** What SoundEngine.play does as soon as the file is there. */
    private static void fileIsThere(ChannelAccess.ChannelHandle handle) throws ReflectiveOperationException {
        SoundBuffer buffer = Allocated.of(SoundBuffer.class);
        Allocated.set(buffer, SoundBuffer.class, "hasAlBuffer", true);
        handle.execute(channel -> {
            channel.attachStaticBuffer(buffer);
            channel.play();
        });
    }

    private static void stopFirst(String what, SoundInstance sound) throws ReflectiveOperationException {
        var handle = started(sound);
        engine.stop(sound);
        fileIsThere(handle);
        System.out.println(what + " stopped first: " + SilentSources.tell(sources));
    }

    private static SimpleSoundInstance game(SoundInstance.Attenuation attenuation) {
        return new SimpleSoundInstance(ResourceLocation.parse("testmod:radio"), SoundSource.RECORDS, 1.0F, 1.0F, RandomSource.create(1L), false, 0, attenuation, 0.5D, 64.5D,
                0.5D, false);
    }

    public static void run() throws Exception {
        GameForTests.boot();
        try (var game = new RunningGame()) {
            engine = Allocated.of(SoundEngine.class);
            Allocated.set(engine, SoundEngine.class, "loaded", true);
            Allocated.set(engine, SoundEngine.class, "instanceToChannel", PLAYING);

            SoundInstance near = game(SoundInstance.Attenuation.LINEAR);
            LegacyAttenuation.wrap(near);
            stopFirst("fading", near);
            stopFirst("1.12.2", LegacySounds1122.instance(new legacyconnector.v1_12_2.net.minecraft.client.audio.PositionedSoundRecord(
                    new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("minecraft", "ui.button.click"), legacyconnector.v1_12_2.net.minecraft.util.SoundCategory.BLOCKS,
                    1.0F, 1.0F, false, 0, legacyconnector.v1_12_2.net.minecraft.client.audio.ISound.AttenuationType.NONE, 1, 2, 3)));
            stopFirst("1.7.10", legacyconnector.v1_7_10.net.minecraft.client.audio.SoundHandler.INSTANCE.mcc$instance(
                    legacyconnector.v1_7_10.net.minecraft.client.audio.PositionedSoundRecord.func_147674_a(
                            new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation("gui.button.press"), 1.0F)));
            stopFirst("today's", game(SoundInstance.Attenuation.NONE));

            SoundInstance heard = game(SoundInstance.Attenuation.LINEAR);
            LegacyAttenuation.wrap(heard);
            fileIsThere(started(heard));
            System.out.println("fading left alone: " + SilentSources.tell(sources));
            engine.stop(heard);
            System.out.println("fading stopped later: " + SilentSources.tell(sources));
        }
    }
}
