package org.kylebeep.legacyconnector.loader.transform;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * {@code System.out} and {@code System.err} as log lines, installed as soon as there is an old mod to load. Old FML did the same from
 * launch (TracingPrintStream), so old mods and their coremods print freely and report their errors with {@code printStackTrace}.
 * NeoForge 1.21.1 leaves the streams alone (its {@code Bootstrap} skips vanilla's wrapping), so that text reached the console only, not
 * {@code latest.log}, and raw text between a launcher's structured log events stopped Prism's log view. Each complete line becomes an
 * event of the {@code STDOUT} / {@code STDERR} logger, with the caller in front as FML wrote it. One line of code that prints more than
 * {@value #LIMIT} lines in ten seconds has the rest of those ten seconds left out.
 *
 * <p>A log4j appender always writes to the original stream. One configured before this holds that stream already. One configured
 * after it (log4j's configuration started again, or a second logger context, picks up {@code System.out} as it is then: this
 * wrapper) is recognised by its caller and passed straight through. Logging its output again would send every event back into the
 * same appender, which log4j drops as a recursive call: from then on the console, and a launcher's log view, showed only the
 * STDOUT and STDERR lines. Lines this wrapper logs itself pass through by the re-entrancy guard.
 */
public final class LegacyStdout {
    static final int LIMIT = 500;
    private static final long WINDOW_NANOS = 10_000_000_000L;
    private static boolean installed;

    private LegacyStdout() {}

    public static synchronized void install() {
        if (installed) return;
        installed = true;
        try {
            Logger out = LogManager.getLogger("STDOUT");
            Logger err = LogManager.getLogger("STDERR");
            System.setOut(wrap(System.out, out, false));
            System.setErr(wrap(System.err, err, true));
        } catch (RuntimeException | LinkageError e) {
            // no log4j: the streams stay as they are
        }
    }

    /** A stream that logs each complete line to {@code logger} and writes appender output straight to {@code original}. */
    static PrintStream wrap(PrintStream original, Logger logger, boolean error) {
        return new LockFreePrintStream(new LineLogger(original, logger, error));
    }

    /**
     * A PrintStream that never holds a monitor while it calls into the logger. {@link PrintStream}'s own methods synchronize on the
     * stream and then call {@code write}: {@code println} held the stream's lock across {@code Logger.info}, while log4j's
     * TerminalConsoleAppender (holding its class monitor) writes to {@code System.out}, this very stream, and waited for that lock:
     * a deadlock between any two threads printing and logging at once (issue 698). Every output method here encodes and goes straight
     * to the per-thread line buffer of {@link LineLogger}, which needs no lock.
     */
    private static final class LockFreePrintStream extends PrintStream {
        private final LineLogger sink;

        LockFreePrintStream(LineLogger sink) {
            super(sink, true, StandardCharsets.UTF_8);
            this.sink = sink;
        }

        private void emit(String s) {
            byte[] bytes = s.getBytes(StandardCharsets.UTF_8);
            sink.write(bytes, 0, bytes.length);
        }

        @Override public void write(int b) { sink.write(b); }
        @Override public void write(byte[] b, int off, int len) { sink.write(b, off, len); }
        @Override public void write(byte[] b) { sink.write(b, 0, b.length); }
        @Override public void writeBytes(byte[] b) { sink.write(b, 0, b.length); }
        @Override public void flush() { sink.flush(); }
        @Override public void close() { sink.flush(); }
        @Override public boolean checkError() { return false; }
        @Override public void print(boolean b) { emit(String.valueOf(b)); }
        @Override public void print(char c) { emit(String.valueOf(c)); }
        @Override public void print(int i) { emit(String.valueOf(i)); }
        @Override public void print(long l) { emit(String.valueOf(l)); }
        @Override public void print(float f) { emit(String.valueOf(f)); }
        @Override public void print(double d) { emit(String.valueOf(d)); }
        @Override public void print(char[] s) { emit(new String(s)); }
        @Override public void print(String s) { emit(String.valueOf(s)); }
        @Override public void print(Object o) { emit(String.valueOf(o)); }
        @Override public void println() { emit(System.lineSeparator()); }
        @Override public void println(boolean x) { emit(x + System.lineSeparator()); }
        @Override public void println(char x) { emit(x + System.lineSeparator()); }
        @Override public void println(int x) { emit(x + System.lineSeparator()); }
        @Override public void println(long x) { emit(x + System.lineSeparator()); }
        @Override public void println(float x) { emit(x + System.lineSeparator()); }
        @Override public void println(double x) { emit(x + System.lineSeparator()); }
        @Override public void println(char[] x) { emit(new String(x) + System.lineSeparator()); }
        @Override public void println(String x) { emit(x + System.lineSeparator()); }
        @Override public void println(Object x) { emit(String.valueOf(x) + System.lineSeparator()); }
        @Override public PrintStream printf(String f, Object... a) { emit(String.format(f, a)); return this; }
        @Override public PrintStream printf(java.util.Locale l, String f, Object... a) { emit(String.format(l, f, a)); return this; }
        @Override public PrintStream format(String f, Object... a) { emit(String.format(f, a)); return this; }
        @Override public PrintStream format(java.util.Locale l, String f, Object... a) { emit(String.format(l, f, a)); return this; }
        @Override public PrintStream append(CharSequence c) { emit(String.valueOf(c)); return this; }
        @Override public PrintStream append(CharSequence c, int start, int end) { emit(String.valueOf(c).substring(start, end)); return this; }
        @Override public PrintStream append(char c) { emit(String.valueOf(c)); return this; }
    }

    /** Collects bytes into lines and logs each complete line; passes everything through while a log call of this thread is under way. */
    private static final class LineLogger extends OutputStream {
        private static final ThreadLocal<boolean[]> LOGGING = ThreadLocal.withInitial(() -> new boolean[1]);
        private static final StackWalker WALKER = StackWalker.getInstance();
        /** Every appender call (console, terminal, file; also on an async appender's thread) goes through this class. */
        private static final String APPENDER_CALL = "org.apache.logging.log4j.core.config.AppenderControl";
        private final PrintStream original;
        private final Logger logger;
        private final boolean error;
        private final ThreadLocal<ByteArrayOutputStream> line = ThreadLocal.withInitial(ByteArrayOutputStream::new);
        /** Per printing line of code: the start of its window and the lines logged in it. */
        private final java.util.Map<String, long[]> sites = new java.util.concurrent.ConcurrentHashMap<>();

        LineLogger(PrintStream original, Logger logger, boolean error) {
            this.original = original;
            this.logger = logger;
            this.error = error;
        }

        @Override
        public void write(int b) {
            writeLine(b);
        }

        private void writeLine(int b) {
            if (LOGGING.get()[0] || (line.get().size() == 0 && fromAppender())) {
                original.write(b);
                return;
            }
            if (b == '\n') {
                flushLine();
                return;
            }
            line.get().write(b);
        }

        @Override
        public void write(byte[] b, int off, int len) {
            if (LOGGING.get()[0] || fromAppender()) {
                original.write(b, off, len);
                return;
            }
            for (int i = off; i < off + len; i++) writeLine(b[i]);
        }

        /** Whether a log4j appender is writing (one that took this wrapper for the console). */
        private static boolean fromAppender() {
            return WALKER.walk(frames -> frames.limit(48).anyMatch(f -> f.getClassName().equals(APPENDER_CALL)));
        }

        private void flushLine() {
            ByteArrayOutputStream buffer = line.get();
            String text = buffer.toString(StandardCharsets.UTF_8);
            buffer.reset();
            if (text.endsWith("\r")) text = text.substring(0, text.length() - 1);
            boolean[] busy = LOGGING.get();
            busy[0] = true;
            try {
                String site = caller();
                int count = count(site);
                if (count > LIMIT + 1) return;
                if (count > LIMIT) text = "more than " + LIMIT + " lines in ten seconds from here, the next ones are left out";
                if (!site.isEmpty()) text = "[" + site + "]: " + text;
                if (error) logger.error(text);
                else logger.info(text);
            } catch (RuntimeException | LinkageError e) {
                original.println(text);
            } finally {
                busy[0] = false;
            }
        }

        /** The code that printed: the first frame outside this class and the JDK ({@code printStackTrace} is {@code Throwable}'s). */
        private static String caller() {
            return WALKER.walk(frames -> frames.filter(f -> {
                String c = f.getClassName();
                String own = LegacyStdout.class.getName();
                return !c.equals(own) && !c.startsWith(own + "$") && !c.startsWith("java.") && !c.startsWith("jdk.") && !c.startsWith("sun.");
            }).findFirst().map(f -> f.getClassName() + ":" + f.getMethodName() + ":" + f.getLineNumber()).orElse(""));
        }

        /** How many lines this site has printed in its current window, this one included. */
        private int count(String site) {
            long now = System.nanoTime();
            long[] window = sites.computeIfAbsent(site, s -> new long[] {now, 0});
            synchronized (window) {
                if (now - window[0] >= WINDOW_NANOS) {
                    window[0] = now;
                    window[1] = 0;
                }
                return (int) Math.min(Integer.MAX_VALUE, ++window[1]);
            }
        }

        @Override
        public void flush() {
            original.flush();
        }
    }
}
