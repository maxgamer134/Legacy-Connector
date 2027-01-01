package org.kylebeep.legacyconnector.core.client;

/** The number of the modern engine's particles, which it tells as the text of the debug screen. */
public final class ParticleCount {
    private ParticleCount() {}

    /** 0 for a text that is no number (another mod's engine may write more into it). */
    public static int of(String told) {
        try {
            return told == null ? 0 : Integer.parseInt(told.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
