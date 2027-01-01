package org.kylebeep.legacyconnector.mixinplugin.late.sounds;

import java.util.HashMap;
import java.util.Map;

/** OpenAL's sources as its specification describes them, without a sound device: the test's {@code AL10} calls these methods. */
public final class SilentSources {
    private static final int STATE = 0x1010, INITIAL = 0x1011, PLAYING = 0x1012, STOPPED = 0x1014, GAIN = 0x100A;

    private static final class Source {
        int state = INITIAL;
        float gain = 1.0F;
        boolean heard;
    }

    private static final Map<Integer, Source> SOURCES = new HashMap<>();

    private SilentSources() {}

    private static Source at(int id) {
        return SOURCES.computeIfAbsent(id, i -> new Source());
    }

    public static void alSourcePlay(int id) {
        Source s = at(id);
        s.state = PLAYING;
        if (s.gain > 0.0F) s.heard = true;
    }

    /** Nothing happens to a source that has not played. */
    public static void alSourceStop(int id) {
        Source s = at(id);
        if (s.state != INITIAL) s.state = STOPPED;
    }

    public static int alGetSourcei(int id, int what) {
        return what == STATE ? at(id).state : 0;
    }

    public static void alSourcef(int id, int what, float value) {
        if (what == GAIN) at(id).gain = value;
    }

    public static void alSourcei(int id, int what, int value) {}

    public static int alGetError() {
        return 0;
    }

    static String tell(int id) {
        Source s = at(id);
        return "heard=" + s.heard + " " + switch (s.state) {
            case INITIAL -> "waiting";
            case PLAYING -> "playing";
            case STOPPED -> "stopped";
            default -> String.valueOf(s.state);
        };
    }
}
