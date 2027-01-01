package org.kylebeep.legacyconnector.core.client;

import com.mojang.blaze3d.audio.Channel;
import java.util.function.Consumer;
import net.minecraft.client.resources.sounds.SoundInstance;

/**
 * A sound of an old mod that is stopped before its file is read stays silent. Up to 1.13.2 the sound library (paulscode) did what it was told in order: load, play,
 * stop. Today's engine reads the file on another thread, tells the source to stop meanwhile, which does nothing to a source that has not played yet, and
 * starts it when the file is there: the sound nobody holds any more plays to its end (a television whose channel is switched, #705).
 */
public final class EarlyStops {
    private EarlyStops() {}

    /** A sound the layer plays for an old mod. The game's own and today's mods' sounds keep today's behaviour. */
    public interface OldSound {}

    /** A source of the sound engine (every {@link Channel}, see ChannelStoppedEarlyMixin). Sound thread only. */
    public interface Waiting {
        /** The source was told to stop: if it has not started yet, it never sounds. */
        void legacyconnector$stopped();
    }

    /** What the engine does with the source of {@code sound} to stop it: {@code games}, and for an old mod's sound also {@link Waiting#legacyconnector$stopped}. */
    public static Consumer<Channel> stopping(SoundInstance sound, Consumer<Channel> games) {
        if (!(sound instanceof OldSound)) return games;
        return channel -> {
            games.accept(channel);
            if ((Object) channel instanceof Waiting waiting) waiting.legacyconnector$stopped();
        };
    }
}
