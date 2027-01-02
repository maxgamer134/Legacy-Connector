package org.kylebeep.legacyconnector.core.drive;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.filter.AbstractFilter;

/**
 * While a drive runs, an exception is logged in full once and then only counted. A listener that throws every tick is reported by the driver, but the
 * event bus and others print the whole trace each time before anyone catches it, which filled a suite's log past what is kept. Not for a game: there
 * the first such exception ends it, and what is caught and logged again and again is throttled where it is caught.
 */
final class LogOnce extends AbstractFilter {
    private static final int MOST_KINDS = 2000, FRAMES = 8;
    private static final String BUS = "net.neoforged.bus.EventBus";

    private final Map<String, AtomicInteger> seen = new ConcurrentHashMap<>();

    @Override
    public Result filter(LogEvent event) {
        String logger = event.getLoggerName();
        Throwable thrown = event.getThrown();
        if (thrown == null && !BUS.equals(logger)) return Result.NEUTRAL;
        return first(key(logger, thrown, thrown == null ? event.getMessage().getFormattedMessage() : "")) ? Result.NEUTRAL : Result.DENY;
    }

    boolean first(String key) {
        if (seen.size() >= MOST_KINDS && !seen.containsKey(key)) return true;
        return seen.computeIfAbsent(key, k -> new AtomicInteger()).getAndIncrement() == 0;
    }

    /** What makes two log entries the same: who logged, what was thrown and from where; the bus writes that into its message. */
    static String key(String logger, Throwable thrown, String message) {
        StringBuilder out = new StringBuilder(logger);
        if (thrown != null) {
            out.append('|').append(thrown);
            StackTraceElement[] stack = thrown.getStackTrace();
            for (int i = 0; i < Math.min(stack.length, FRAMES); i++) out.append('|').append(stack[i]);
        } else {
            int end = 0;
            for (int i = 0; i < FRAMES + 2 && end >= 0; i++) end = message.indexOf('\n', end + 1);
            out.append('|').append(end < 0 ? message : message.substring(0, end));
        }
        return out.toString();
    }

    /** How many entries were left out, and of how many kinds. */
    String summary() {
        int kinds = 0, repeats = 0;
        for (AtomicInteger n : seen.values()) {
            if (n.get() < 2) continue;
            kinds++;
            repeats += n.get() - 1;
        }
        return repeats == 0 ? null : "DRIVE log: " + repeats + " repeats of " + kinds + " exceptions were counted and not written";
    }

    private static org.apache.logging.log4j.core.LoggerContext context() {
        return (org.apache.logging.log4j.core.LoggerContext) org.apache.logging.log4j.LogManager
                .getContext(net.neoforged.bus.api.IEventBus.class.getClassLoader(), false);
    }

    static LogOnce install() {
        LogOnce filter = new LogOnce();
        filter.start();
        var context = context();
        context.getConfiguration().getRootLogger().addFilter(filter);
        context.updateLoggers();
        return filter;
    }

    void remove() {
        var context = context();
        context.getConfiguration().getRootLogger().removeFilter(this);
        context.updateLoggers();
    }
}
