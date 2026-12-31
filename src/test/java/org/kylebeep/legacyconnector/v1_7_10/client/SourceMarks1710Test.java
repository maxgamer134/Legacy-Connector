package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URL;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;

/** paulscode 20120107 Source and Library: which calls set or take back the mark that {@code activate} plays a culled loop by. */
class SourceMarks1710Test {
    /** A looping source holding a channel that has not answered yet, which counts as sounding. */
    private static LegacySoundSources.Source sounding() throws Exception {
        var source = new LegacySoundSources.Source(new URL("file:/a.ogg"), "a.ogg", true, 0, 0, 0, 0, 0, false);
        field("handle").set(source, new CompletableFuture<>());
        return source;
    }

    private static java.lang.reflect.Field field(String name) throws NoSuchFieldException {
        var f = LegacySoundSources.Source.class.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static boolean marked(LegacySoundSources.Source source) throws Exception {
        return field("resumeOnActivate").getBoolean(source);
    }

    @Test
    void stopAndPauseTakeTheMarkBack() throws Exception {
        var stopped = sounding();
        stopped.cull();
        assertTrue(marked(stopped));
        stopped.stop();
        assertFalse(marked(stopped));

        var paused = sounding();
        paused.cull();
        paused.pause();
        assertFalse(marked(paused));
    }

    @Test
    void playingAnInactiveSourceDoesNothing() throws Exception {
        var source = new LegacySoundSources.Source(new URL("file:/a.ogg"), "a.ogg", true, 0, 0, 0, 0, 0, false);
        source.cull();
        source.play(1.0F);
        assertFalse(marked(source));
    }

    @Test
    void aPausedSourceIsNotPlayingAndACullDoesNotMarkIt() throws Exception {
        var source = sounding();
        source.pause();
        assertFalse(source.playing());
        source.cull();
        assertFalse(marked(source));
    }

    /** What is asked before the sound thread has made the channel runs in the order it was asked, a stop last. */
    @Test
    void whatWaitsForTheChannelRunsInOrder() throws Exception {
        var source = sounding();
        @SuppressWarnings("unchecked")
        var made = (CompletableFuture<net.minecraft.client.sounds.ChannelAccess.ChannelHandle>) field("handle").get(source);
        var on = LegacySoundSources.Source.class.getDeclaredMethod("onChannel", java.util.function.Consumer.class);
        on.setAccessible(true);
        var ran = new java.util.ArrayList<String>();
        for (String what : java.util.List.of("play", "pause", "stop")) {
            on.invoke(source, (java.util.function.Consumer<com.mojang.blaze3d.audio.Channel>) channel -> ran.add(what));
            assertTrue(source.playing());
        }
        var access = new net.minecraft.client.sounds.ChannelAccess(null, Runnable::run);
        made.complete(access.new ChannelHandle(org.kylebeep.legacyconnector.Allocated.of(com.mojang.blaze3d.audio.Channel.class)));
        org.junit.jupiter.api.Assertions.assertEquals(java.util.List.of("play", "pause", "stop"), ran);
    }
}
