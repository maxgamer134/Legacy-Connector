package org.kylebeep.legacyconnector.core.pack;

import org.slf4j.LoggerFactory;

/**
 * Java's own picture classes ({@code java.awt}, {@code javax.imageio}) load a native library, which some servers' Java does not have; once a call failed,
 * also another mod's, every later one ends in a {@link LinkageError}. No class of the layer that a server loads may name them in its static part.
 */
public final class PictureLibrary {
    private static boolean told;

    private PictureLibrary() {}

    /** ImageIO otherwise buffers every PNG it writes through a temporary file: thousands of generated sprites spent seconds on disk I/O. */
    public static void keepInMemory() {
        try {
            javax.imageio.ImageIO.setUseCache(false);
        } catch (LinkageError e) {
            failed(e);
        }
    }

    /** Logs the first failure; the picture is left out. */
    public static synchronized void failed(LinkageError e) {
        if (told) return;
        told = true;
        LoggerFactory.getLogger("LegacyConnector/Pack").error("Java's picture library does not work here; pictures made from old mods' files are left out", e);
    }
}
