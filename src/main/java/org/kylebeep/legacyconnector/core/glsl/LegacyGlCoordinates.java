package org.kylebeep.legacyconnector.core.glsl;

import java.util.function.Supplier;

/**
 * GL's current texture and light coordinates, which every vertex of a draw without those arrays has. The core profile keeps none, so each version layer
 * that keeps them registers where they are, as for the fog ({@link LegacyGlFog}): one source for the programs of 1.16+ mods, one for those of older mods.
 * Without a source they are 0, as GL starts.
 */
public final class LegacyGlCoordinates {
    private LegacyGlCoordinates() {}

    /** The texture coordinates and the lightmap's (0 to 240 each). */
    public record Current(float u, float v, float block, float sky) {
        /** The light as the layer gives it per vertex: the old lightmap ended at 240, whatever a mod set (61680 is full block light). */
        public Current {
            block = Math.clamp(block, 0f, 240f);
            sky = Math.clamp(sky, 0f, 240f);
        }
    }

    private static final Current START = new Current(0, 0, 0, 0);
    private static volatile Supplier<Current> uploaderSource, callSource;

    /** Registers the source of {@code uploaderPrograms} (true: 1.16+ mods' programs; false: older mods' programs). */
    public static void source(boolean uploaderPrograms, Supplier<Current> source) {
        if (uploaderPrograms) uploaderSource = source;
        else callSource = source;
    }

    public static Current of(boolean uploaderPrograms) {
        Supplier<Current> source = uploaderPrograms ? uploaderSource : callSource;
        return source == null ? START : source.get();
    }
}
