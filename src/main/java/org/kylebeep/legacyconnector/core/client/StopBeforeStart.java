package org.kylebeep.legacyconnector.core.client;

/**
 * A channel of the sound engine that was told to stop before its sound began. 1.21.1 starts a sound in two steps: the channel is taken at once, and it
 * is played when the file is decoded, off the game's thread. A stop in between finds nothing to stop (OpenAL leaves a source that never played as it
 * is), and the sound then plays anyway, with nobody left who can stop it. The old sound systems did both in one queue, so a stop was final. Old mods do
 * exactly this: a television starts its channel on the click and once more on the server's message, stopping what it started first (#705).
 */
public final class StopBeforeStart {
    private boolean asked;

    public void stopAsked() {
        asked = true;
    }

    /** The channel was just played: stops it again when a stop had come first. */
    public void started(Runnable stop) {
        if (asked) stop.run();
    }
}
