package org.kylebeep.legacyconnector.compat.jdk;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.Marker;
import org.apache.logging.log4j.message.Message;
import org.apache.logging.log4j.message.MessageFactory;
import org.apache.logging.log4j.spi.AbstractLogger;
import org.apache.logging.log4j.spi.ExtendedLoggerWrapper;

/**
 * log4j 2.0-beta9's {@code spi.AbstractLoggerWrapper}, which later versions call {@code ExtendedLoggerWrapper}: slf4j bindings that mods carry wrap their
 * logger in it. {@code log} had another argument order, and {@code isEnabled} asked with a text alone.
 */
public class LegacyLoggerWrapper extends ExtendedLoggerWrapper {
    public LegacyLoggerWrapper(AbstractLogger logger, String name, MessageFactory messageFactory) {
        super(logger, name, messageFactory);
    }

    public void log(Marker marker, String fqcn, Level level, Message data, Throwable t) {
        logger.logMessage(fqcn, level, marker, data, t);
    }

    @Override
    public boolean isEnabled(Level level, Marker marker, String data) {
        return logger.isEnabled(level, marker, data, (Throwable) null);
    }
}
