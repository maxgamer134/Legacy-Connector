package org.kylepitcock.legacyconnector.v1_17_1.migrate;

import net.minecraft.DefaultUncaughtExceptionHandler;
import org.slf4j.LoggerFactory;

/** Small 1.17.1 -> 1.18.2 call translations of forward stage A2 that belong to no larger group. */
public final class Misc1171 {
    private Misc1171() {}

    /** {@code new DefaultUncaughtExceptionHandler(log4jLogger)}: 1.18 takes an SLF4J logger; the one of the same name. */
    public static DefaultUncaughtExceptionHandler uncaughtHandler(org.apache.logging.log4j.Logger logger) {
        return new DefaultUncaughtExceptionHandler(LoggerFactory.getLogger(logger == null ? "Minecraft" : logger.getName()));
    }
}
