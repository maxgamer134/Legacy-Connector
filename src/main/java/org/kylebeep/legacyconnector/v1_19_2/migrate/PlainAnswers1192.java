package org.kylebeep.legacyconnector.v1_19_2.migrate;

/** Plain calls that answered something else up to 1.19.2 (or 1.19.3), read from the original classes of 1.14.4 to 1.19.4. */
public final class PlainAnswers1192 {
    private PlainAnswers1192() {}

    /** The namespace {@code new ResourceLocation(namespace, path)} gave a name without one; 1.19.3 took an empty one as it is and threw for null. */
    public static String namespace(String namespace) {
        return namespace == null || namespace.isEmpty() ? "minecraft" : namespace;
    }

    /**
     * {@code Mth.clamp} up to 1.19.3: below the lower limit is asked first. It matters when a mod's limits are the wrong way round (a list shorter than its window
     * has a last row below 0): from 1.19.4 on the answer is always the upper limit.
     */
    public static int clamp(int value, int min, int max) {
        return value < min ? min : value > max ? max : value;
    }

    public static long clamp(long value, long min, long max) {
        return value < min ? min : value > max ? max : value;
    }

    /** {@code StringUtil.formatTickDuration} up to 1.19.2: "1:05", the minutes without a leading 0 and never as hours. */
    public static String formatTickDuration(int ticks) {
        int seconds = ticks / 20;
        int minutes = seconds / 60;
        seconds %= 60;
        return seconds < 10 ? minutes + ":0" + seconds : minutes + ":" + seconds;
    }
}
