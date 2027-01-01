package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.Appender;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.OutputStreamAppender;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.config.LoggerConfig;
import org.apache.logging.log4j.core.layout.PatternLayout;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * A console appender configured after the wrapper was installed writes into the wrapper. Its output must reach the real stream
 * once, and every other logger's events must keep showing (they were dropped as recursive appender calls before).
 */
class LegacyStdoutTest {
    private LoggerContext context;

    @AfterEach
    void stop() {
        if (context == null) return;
        // stopping waits for appender calls in flight: with a deadlocked appender it never returns, so never wait for it
        LoggerContext c = context;
        Thread stopper = new Thread(c::stop, "stop-context");
        stopper.setDaemon(true);
        stopper.start();
        try {
            stopper.join(3_000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Forwards to a target set after the appender is built (the appender and the wrapper need each other). */
    private static final class Forward extends OutputStream {
        volatile OutputStream target;

        @Override
        public void write(int b) throws java.io.IOException {
            target.write(b);
        }

        @Override
        public void write(byte[] b, int off, int len) throws java.io.IOException {
            target.write(b, off, len);
        }

        @Override
        public void flush() throws java.io.IOException {
            target.flush();
        }
    }

    @Test
    void appenderOnTheWrappedStreamKeepsEveryLogger() {
        ByteArrayOutputStream console = new ByteArrayOutputStream();
        PrintStream original = new PrintStream(console, true, StandardCharsets.UTF_8);
        Forward forward = new Forward();

        context = new LoggerContext("legacy-stdout-test");
        context.start();
        Configuration config = context.getConfiguration();
        Appender appender = OutputStreamAppender.newBuilder()
                .setName("Console")
                .setTarget(forward)
                .setLayout(PatternLayout.newBuilder().withPattern("[%c] %m%n").withConfiguration(config).build())
                .build();
        appender.start();
        config.addAppender(appender);
        LoggerConfig root = config.getRootLogger();
        for (String name : root.getAppenders().keySet()) root.removeAppender(name);
        root.addAppender(appender, Level.INFO, null);
        root.setLevel(Level.INFO);
        context.updateLoggers();

        PrintStream wrapped = LegacyStdout.wrap(original, context.getLogger("STDOUT"), false);
        forward.target = wrapped;

        context.getLogger("some.mod.Logger").info("an event of another logger");
        wrapped.println("a raw print");
        wrapped.flush();

        String out = console.toString(StandardCharsets.UTF_8);
        assertTrue(out.contains("[some.mod.Logger] an event of another logger"), out);
        assertTrue(out.contains("[STDOUT] [" + LegacyStdoutTest.class.getName() + ":appenderOnTheWrappedStreamKeepsEveryLogger:"), out);
        assertTrue(out.contains("]: a raw print"), out);
        assertTrue(out.indexOf("an event of another logger") == out.lastIndexOf("an event of another logger"), out);
    }

    @Test
    void aStackTraceNamesItsCatchAndAFloodIsCutShort() {
        ByteArrayOutputStream console = new ByteArrayOutputStream();
        PrintStream original = new PrintStream(console, true, StandardCharsets.UTF_8);
        context = new LoggerContext("legacy-stdout-flood-test");
        context.start();
        Configuration config = context.getConfiguration();
        Appender appender = OutputStreamAppender.newBuilder()
                .setName("Memory")
                .setTarget(original)
                .setLayout(PatternLayout.newBuilder().withPattern("%m%n").withConfiguration(config).build())
                .build();
        appender.start();
        config.addAppender(appender);
        LoggerConfig root = config.getRootLogger();
        for (String name : root.getAppenders().keySet()) root.removeAppender(name);
        root.addAppender(appender, Level.INFO, null);
        root.setLevel(Level.INFO);
        context.updateLoggers();
        PrintStream wrapped = LegacyStdout.wrap(original, context.getLogger("STDERR"), true);

        new IllegalStateException("boom").printStackTrace(wrapped);
        for (int i = 0; i < LegacyStdout.LIMIT + 20; i++) wrapped.println("spam " + i);

        String out = console.toString(StandardCharsets.UTF_8);
        String site = "[" + LegacyStdoutTest.class.getName() + ":aStackTraceNamesItsCatchAndAFloodIsCutShort:";
        assertTrue(out.startsWith(site), out.substring(0, 200));
        assertTrue(out.contains("]: java.lang.IllegalStateException: boom"), out.substring(0, 200));
        assertTrue(out.contains("]: spam " + (LegacyStdout.LIMIT - 1)), "the last line inside the limit");
        assertTrue(out.contains("the next ones are left out"), "the notice");
        assertTrue(!out.contains("spam " + (LegacyStdout.LIMIT + 5)), "a line past the limit");
    }

    /**
     * Issue 698: thread A prints (holds the wrapper's lock, logs, waits for the appender's monitor) while thread B is inside the
     * appender holding that monitor and writes to the wrapped stream, as log4j's TerminalConsoleAppender does. Must not deadlock.
     */
    @Test
    @org.junit.jupiter.api.Timeout(60)
    void printingAndAppenderWritingToTheStreamDoNotDeadlock() throws Exception {
        ByteArrayOutputStream console = new ByteArrayOutputStream();
        PrintStream original = new PrintStream(console, true, StandardCharsets.UTF_8);
        Object monitor = new Object();
        java.util.concurrent.CountDownLatch bHasMonitor = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch aStarted = new java.util.concurrent.CountDownLatch(1);
        PrintStream[] wrapped = new PrintStream[1];

        context = new LoggerContext("legacy-stdout-deadlock-test");
        context.start();
        Configuration config = context.getConfiguration();
        Appender appender = new org.apache.logging.log4j.core.appender.AbstractAppender("Term", null, null, true, org.apache.logging.log4j.core.config.Property.EMPTY_ARRAY) {
            @Override
            public void append(org.apache.logging.log4j.core.LogEvent event) {
                synchronized (monitor) {
                    if (!event.getMessage().getFormattedMessage().equals("probe")) return;
                    bHasMonitor.countDown();
                    try {
                        aStarted.await();
                        Thread.sleep(300); // let A take the stream's lock and block on the monitor
                    } catch (InterruptedException e) {
                        return;
                    }
                    wrapped[0].println("written by the appender");
                }
            }
        };
        appender.start();
        config.addAppender(appender);
        LoggerConfig root = config.getRootLogger();
        for (String name : root.getAppenders().keySet()) root.removeAppender(name);
        root.addAppender(appender, Level.INFO, null);
        root.setLevel(Level.INFO);
        context.updateLoggers();
        wrapped[0] = LegacyStdout.wrap(original, context.getLogger("STDOUT"), false);

        Thread a = new Thread(() -> {
            try {
                bHasMonitor.await();
            } catch (InterruptedException e) {
                return;
            }
            aStarted.countDown();
            wrapped[0].println("raw print");
        }, "printer");
        Thread b = new Thread(() -> context.getLogger("some.mod").info("probe"), "logger");
        a.setDaemon(true);
        b.setDaemon(true);
        a.start();
        b.start();
        a.join(10_000);
        b.join(10_000);
        long[] dead = java.lang.management.ManagementFactory.getThreadMXBean().findDeadlockedThreads();
        assertTrue(!a.isAlive() && !b.isAlive() && dead == null,
                "deadlock between printing and the appender: " + (dead == null ? "stalled" : dead.length + " threads"));
        String out = console.toString(StandardCharsets.UTF_8);
        assertTrue(out.contains("written by the appender"), out);
    }
}
