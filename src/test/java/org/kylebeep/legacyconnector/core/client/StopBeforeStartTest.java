package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * The television of #705 on a model of 1.21.1's sound engine: a play takes a channel at once and starts it when the file is decoded; a stop is a task
 * on the sound thread and does nothing to a channel that has not started. Counts the sounds alive after clicks.
 */
class StopBeforeStartTest {
    private static final class Sound {
        final int file;
        final StopBeforeStart rule = new StopBeforeStart();
        boolean playing;

        Sound(int file) {
            this.file = file;
        }
    }

    /** The engine and the television: one channel is remembered, as the mod's map by position does. */
    private static final class Television {
        private final boolean keepsStops;
        private final Queue<Sound> decoding = new ArrayDeque<>();
        private final Set<Integer> decoded = new HashSet<>();
        private final List<Sound> sounds = new ArrayList<>();
        private Sound held;
        private int channel;

        Television(boolean keepsStops) {
            this.keepsStops = keepsStops;
        }

        /** {@code Channel.play}: stop what is held, then play the channel's sound. */
        private void show(int file) {
            if (held != null) stop(held);
            held = new Sound(file);
            sounds.add(held);
            if (decoded.contains(file)) start(held);
            else decoding.add(held);
        }

        private void stop(Sound sound) {
            if (keepsStops) sound.rule.stopAsked();
            sound.playing = false;
        }

        private void start(Sound sound) {
            sound.playing = true;
            sound.rule.started(() -> sound.playing = false);
        }

        /** The click on the client; the channel number answers what the server will send. */
        int click() {
            channel = channel % 5 + 1;
            show(channel);
            return channel;
        }

        void serverSays(int file) {
            show(file);
        }

        void decodingFinishes() {
            for (Sound sound; (sound = decoding.poll()) != null; ) {
                decoded.add(sound.file);
                start(sound);
            }
        }

        long alive() {
            return sounds.stream().filter(s -> s.playing).count();
        }
    }

    private static long click(Television tv) {
        tv.serverSays(tv.click());
        tv.decodingFinishes();
        return tv.alive();
    }

    private static long clickQuickly(Television tv) {
        List<Integer> answers = new ArrayList<>();
        for (int i = 0; i < 5; i++) answers.add(tv.click());
        tv.decodingFinishes();
        answers.forEach(tv::serverSays);
        tv.decodingFinishes();
        return tv.alive();
    }

    private static long serverLate(Television tv) {
        int answer = tv.click();
        tv.decodingFinishes();
        tv.serverSays(answer);
        tv.decodingFinishes();
        return tv.alive();
    }

    @Test
    void oneSoundAfterAClick() {
        assertEquals(1, click(new Television(true)));
    }

    @Test
    void oneSoundAfterFiveQuickClicks() {
        Television tv = new Television(true);
        assertEquals(1, clickQuickly(tv));
        assertEquals(1, click(tv));
    }

    @Test
    void oneSoundWhenTheServerAnswersLate() {
        assertEquals(1, serverLate(new Television(true)));
    }

    /** The model has the fault of the engine as it is: without the rule a stopped sound plays and no stop reaches it later. */
    @Test
    void theEngineAloneKeepsSoundsAlive() {
        assertEquals(2, click(new Television(false)));
        assertTrue(clickQuickly(new Television(false)) > 1);
    }
}
