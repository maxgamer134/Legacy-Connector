package org.kylebeep.legacyconnector.compat.swiftboot;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * SwiftBoot (a start-up accelerator) changes two things the layer's error containment relies on. Both are found by what it puts into the system properties
 * and into its exceptions, so nothing here runs without it.
 *
 * <p>Once a start reaches the menu it turns off bytecode verification for the next start with the same mods. A translated class the JVM would refuse with a
 * {@code VerifyError}, which the layer contains and reports, then runs unchecked. So when a legacy mod failed, the start is not remembered as a checked one.</p>
 *
 * <p>With its early menu a frame that needs resources that are still loading is thrown away by an exception from inside the drawing code. That is no failure
 * of the legacy screen that was drawing.</p>
 */
public final class SwiftBootCompat {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/SwiftBoot");
    /** SwiftBoot's {@code Runnable}, run and removed when everything loaded without errors. */
    static final String LOADED = "swiftboot.loaded";
    /** The mods SwiftBoot's last unchecked start is keyed by, under the game folder. */
    static final String CHECKED_MODS = ".cache/swiftboot/checked-mods.txt";
    private static final String ABORTED_FRAME = "The menu needs more resources";

    private SwiftBootCompat() {}

    /**
     * To call once the mods are loaded, before SwiftBoot runs its hook.
     *
     * @param failed whether a legacy mod failed, asked when SwiftBoot notes the start as checked
     */
    public static void keepCheckingFailedStarts(Path gameDir, java.util.function.BooleanSupplier failed) {
        if (!(System.getProperties().get(LOADED) instanceof Runnable loaded)) return;
        System.getProperties().put(LOADED, (Runnable) () -> {
            loaded.run();
            if (!failed.getAsBoolean()) return;
            try {
                if (Files.deleteIfExists(gameDir.resolve(CHECKED_MODS))) {
                    LOG.info("a legacy mod failed to load: SwiftBoot verifies the mods' code again at the next start");
                }
            } catch (IOException e) {
                LOG.warn("could not make SwiftBoot verify at the next start; set skipRepeatedCodeChecks=false in config/swiftboot.properties", e);
            }
        });
    }

    /** Whether {@code error} is SwiftBoot throwing away a menu frame. */
    public static boolean abortedFrame(Throwable error) {
        for (int depth = 0; error != null && depth < 16; error = error.getCause(), depth++) {
            if (error instanceof IllegalStateException && ABORTED_FRAME.equals(error.getMessage())) return true;
        }
        return false;
    }
}
