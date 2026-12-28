package org.kylebeep.legacyconnector.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.util.Util;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.kylebeep.legacyconnector.core.flags.Flags;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Says in the log what a server that falls behind is busy with, and when it catches up. The game only prints how far behind it is. Two lines:
 * <ul>
 *   <li>behind by more than {@code legacyconnector.serverLagMs} (default three seconds, 0 turns both off): five seconds of samples of the server
 *       thread as a tree of its busiest methods, at most once a minute, with whose code that was and what the levels hold now against the start of
 *       the session ({@link ServerLoad});</li>
 *   <li>100 ticks run in less than half their time: a server that was behind runs its missed ticks without a pause as soon as they are cheap, so
 *       everything counted in ticks (an effect, a mod's five second ability) is over in a moment for the player.</li>
 * </ul>
 * The first line also says how much memory the game has and how long it stood still to clear it ({@link HeapWatch}); a lack of memory is told
 * without a server that lags, too. A normal tick costs two array writes and a volatile write; nothing is sampled while the server keeps up. The
 * things in the levels are counted once per session and once per report, on the server thread. The same text goes into the layer's report file.
 */
public final class ServerLagLog {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Stall");
    private static final int MAX_REPORTS = 8, SAMPLES = 200, SAMPLE_MS = 25;
    /** Joining a world makes every server fall behind for a moment. */
    private static final int START_TICKS = 200;
    /** The world around the player is loaded by then: what later reports compare with. */
    private static final int BASELINE_TICKS = 600;

    private static volatile Thread serverThread;
    private static volatile long behind;
    /** When the last tick began (0 without a server), and how long the next one may keep the watch waiting: packets are handled between two ticks. */
    private static volatile long tickBegan;
    private static volatile MinecraftServer running;
    private static final long ENDLESS_NANOS = 10_000_000_000L;
    private static final Pace PACE = new Pace();
    private static volatile ServerLoad.Counts atStart, now;
    private static volatile boolean count;
    private static volatile String asked = "";
    /** The reports of this game, for the layer's report file. */
    private static final List<String> TOLD = new java.util.concurrent.CopyOnWriteArrayList<>();

    private ServerLagLog() {}

    public static void register(IEventBus game) {
        int limit = Flags.SERVER_LAG_MS.getInt(3000);
        if (limit <= 0) return;
        game.addListener((ServerTickEvent.Pre e) -> {
            serverThread = Thread.currentThread();
            running = e.getServer();
            tickBegan = Math.max(1, Util.getNanos());
            tick(e.getServer());
        });
        game.addListener((ServerStoppedEvent e) -> {
            serverThread = null;
            tickBegan = 0;
            running = null;
            behind = 0;
            atStart = now = null;
            count = false;
            PACE.reset();
        });
        Thread watcher = new Thread(() -> watch(limit * 1_000_000L), "LegacyConnector server lag watch");
        watcher.setDaemon(true);
        watcher.setPriority(Thread.MIN_PRIORITY);
        watcher.start();
    }

    /** What was logged so far, one string per line. */
    public static List<String> reportLines() {
        List<String> out = new ArrayList<>();
        for (String s : TOLD) out.addAll(s.lines().toList());
        return out;
    }

    private static void count(MinecraftServer server) {
        boolean first = atStart == null && server.getTickCount() >= BASELINE_TICKS && server.getPlayerCount() > 0;
        if (!first && !count) return;
        count = false;
        try {
            ServerLoad.Counts c = ServerLoad.Counts.of(server);
            if (first) atStart = c;
            now = c;
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("Counting what the server holds failed", e);
        }
    }

    private static void tick(MinecraftServer server) {
        count(server);
        var rate = server.tickRateManager();
        if (rate.isSprinting() || server.getTickCount() < START_TICKS) {
            behind = 0;
            PACE.reset();
            return;
        }
        long now = Util.getNanos(), perTick = rate.nanosecondsPerTick();
        // the game has already moved the time on by this tick
        long late = now - (server.getNextTickTime() - perTick);
        behind = late;
        serverThread = Thread.currentThread();
        String rush = PACE.tick(now, late, perTick);
        if (rush != null) LOG.warn(rush);
    }

    private static void watch(long limitNanos) {
        int reports = 0;
        long next = Util.getNanos(), told = 0;
        while (true) {
            try {
                Thread.sleep(1000);
                String memory = HeapWatch.look();
                if (memory != null) {
                    LOG.warn(memory);
                    tell(memory);
                }
                Thread server = serverThread;
                long late = behind;
                // a server that hangs: the next tick, which would notice the delay, does not come (#742)
                long began = tickBegan;
                MinecraftServer host = running;
                if (server != null && host != null && began != 0 && began != told && Util.getNanos() - began > ENDLESS_NANOS && host.isRunning() && !host.isPaused()) {
                    told = began;
                    if (reports < MAX_REPORTS && report(server, "The server has not begun a new tick for " + (Util.getNanos() - began) / 1_000_000_000
                            + " s: nothing in the world moves.") != null) reports++;
                    continue;
                }
                if (server == null || late < limitNanos || reports >= MAX_REPORTS || Util.getNanos() - next < 0) continue;
                if (report(server, "The server is " + late / 1_000_000 + " ms behind.") == null) continue;
                reports++;
                next = Util.getNanos() + 60_000_000_000L;
            } catch (InterruptedException e) {
                return;
            } catch (Throwable t) {
                LOG.debug("Server lag watch failed", t); // never let the diagnostic take anything down
            }
        }
    }

    /** Samples the server thread for five seconds, then tells; null when the server stopped meanwhile. */
    private static synchronized String report(Thread server, String why) throws InterruptedException {
        Tree tree = new Tree();
        ServerLoad.Shares shares = new ServerLoad.Shares(ServerLoad.modModules());
        now = null;
        count = true;
        for (int i = 0; i < SAMPLES && server == serverThread; i++) {
            StackTraceElement[] stack = server.getStackTrace();
            tree.add(stack);
            shares.add(stack);
            Thread.sleep(SAMPLE_MS);
        }
        if (server != serverThread) return null;
        ServerLoad.Counts counts = now, start = atStart;
        String text = why + " What it was busy with, in " + tree.total() + " samples over "
                + SAMPLES * SAMPLE_MS / 1000 + " s:" + tree.text() + shares.text() + (counts == null ? "" : counts.text(start))
                + "\n  " + HeapWatch.forReport();
        LOG.warn(text);
        tell(text);
        return text;
    }

    private static void tell(String text) {
        TOLD.add(java.time.LocalTime.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS) + " " + text);
        org.kylebeep.legacyconnector.core.problems.LegacyProblems.writeReport();
    }

    /** The same report of a server that keeps up, for a test: made on a thread of its own, then in {@link #asked}. */
    public static void ask() {
        asked = "";
        Thread server = serverThread;
        Thread t = new Thread(() -> {
            try {
                String text = server == null ? null : report(server, "A report was asked for.");
                asked = text == null ? "no server to look at" : text;
            } catch (InterruptedException | RuntimeException | LinkageError e) {
                asked = "no report: " + e;
            }
        }, "LegacyConnector server report");
        t.setDaemon(true);
        t.start();
    }

    /** What {@link #ask} found, empty until it is done. */
    public static String asked() {
        return asked;
    }

    /** Notices 100 ticks that ran in less than half their time. */
    static final class Pace {
        static final int TICKS = 100;
        private final long[] at = new long[TICKS], late = new long[TICKS];
        private int count, reports;
        private boolean told;

        void reset() {
            count = 0;
            told = false;
        }

        /** The line for the log, or null. One rush is told once. */
        String tick(long now, long behind, long perTick) {
            int slot = count % TICKS;
            long took = now - at[slot], was = late[slot];
            at[slot] = now;
            late[slot] = behind;
            if (count++ < TICKS) return null;
            if (took * 2 >= perTick * TICKS) {
                told = false;
                return null;
            }
            if (told || reports >= MAX_REPORTS) return null;
            told = true;
            reports++;
            return String.format(Locale.ROOT, "The server caught up: %d ticks, %.1f s of game time, ran in %.1f s (it was %.1f s behind). "
                    + "What is counted in ticks was over that much sooner for the player.", TICKS, perTick * TICKS / 1e9, took / 1e9, was / 1e9);
        }
    }

    /** Samples merged from the thread's first call down, so that many different stacks still show where the time goes. */
    static final class Tree {
        private static final int MAX_LINES = 40;
        /** Percent of all samples a method needs to be named. */
        private static final int MIN_SHARE = 5;

        private static final class Node {
            final Map<String, Node> calls = new HashMap<>();
            int count;
        }

        private final Node root = new Node();

        int total() {
            return root.count;
        }

        void add(StackTraceElement[] stack) {
            if (stack.length == 0) return;
            Node n = root;
            n.count++;
            for (int i = stack.length - 1; i >= 0; i--) {
                n = n.calls.computeIfAbsent(stack[i].getClassName() + "." + stack[i].getMethodName(), k -> new Node());
                n.count++;
            }
        }

        String text() {
            StringBuilder out = new StringBuilder();
            print(out, root, 1, new int[]{MAX_LINES});
            return out.toString();
        }

        private void print(StringBuilder out, Node node, int depth, int[] lines) {
            List<Map.Entry<String, Node>> calls = new ArrayList<>(node.calls.entrySet());
            calls.sort((a, b) -> b.getValue().count != a.getValue().count ? b.getValue().count - a.getValue().count : a.getKey().compareTo(b.getKey()));
            for (var call : calls) {
                Node n = call.getValue();
                if (n.count * 100 < root.count * MIN_SHARE) return;
                String name = call.getKey();
                // a chain in which nearly every sample goes on to the same call is one line, its last method
                for (Map.Entry<String, Node> next; (next = only(n)) != null; n = next.getValue()) name = next.getKey();
                if (lines[0]-- <= 0) return;
                out.append("\n    ").append("  ".repeat(Math.min(depth, 20))).append(call.getValue().count * 100 / root.count).append("% ").append(name);
                print(out, n, depth + 1, lines);
            }
        }

        private static Map.Entry<String, Node> only(Node n) {
            for (var c : n.calls.entrySet()) if (c.getValue().count * 10 >= n.count * 9) return c;
            return null;
        }
    }
}
