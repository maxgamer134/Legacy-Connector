package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.UUID;

/**
 * The order of the ticks of a player and the messages its server sends from them. Up to 1.8 the server's player ticked when the client's movement packet came,
 * and the client sent one at the end of each of its player ticks. So what the server sent in its n-th tick after a message of the client reached the client
 * after the client's own n-th tick: a mod that counts on both sides found its client done first, every time. Today both sides tick by their own clocks, and
 * the server's message can be there one tick early.
 * <p>
 * No tick moves for that. {@link Server} names the tick a message was sent in, and {@link Client} keeps the message until its own player has made as many.
 * This class only counts; the game is in {@link PlayerTickOrder1710}.
 */
final class TickOrder {
    /** The most game ticks a message waits. */
    static final int MOST = 10;
    /** After so many ticks without a message from the client the two clocks are no longer compared: each pause or lost tick would add to the difference. */
    static final int LONGEST = 1200;
    /** How many of its own last messages the client remembers the tick of. */
    private static final int KEPT = 256;

    private TickOrder() {}

    /** The server's side of one connection. Server thread only. */
    static final class Server {
        private int handled;
        private int ticks;
        private boolean told;

        /** A message of the client is handled. */
        void message() {
            handled++;
            ticks = 0;
            told = false;
        }

        /** The player's tick starts. */
        void tick() {
            if (ticks <= LONGEST) ticks++;
            told = false;
        }

        /** A message leaves from inside the player's tick: whether the client has to be told of the tick first (once per tick). */
        boolean tell() {
            if (told || handled == 0 || ticks == 0 || ticks > LONGEST) return false;
            return told = true;
        }

        /** The number of the client's message the ticks are counted from. */
        int since() {
            return handled;
        }

        int ticks() {
            return ticks;
        }
    }

    /** The client's side of one connection. Client thread, but a mod may send from another. */
    static final class Client {
        private record Waiting(long need, long arrived, byte[] data, Runnable handler) {}

        private final ArrayDeque<Waiting> waiting = new ArrayDeque<>();
        /** The ticks the player had finished when the messages were sent, by their number. */
        private final long[] sentAt = new long[KEPT];
        private int sent;
        /** Messages up to this one are no measure any more. */
        private int forgotten;
        private long done;
        private long gameTicks;
        private long need;

        /** A message goes out to the server. */
        synchronized void sent() {
            sentAt[++sent & KEPT - 1] = done;
        }

        /** The player has finished a tick, and what follows is sent after it. */
        synchronized void playerTick() {
            done++;
        }

        /** What comes now was sent in the server's {@code ticks}-th player tick after it had handled message {@code since}. */
        synchronized void told(int since, int ticks) {
            boolean known = since > forgotten && since <= sent && sent - since < KEPT && ticks > 0 && ticks <= LONGEST;
            need = known ? sentAt[since & KEPT - 1] + ticks : 0;
        }

        /** A message of the server: handled now, or kept until the player's ticks are made. Behind a kept one everything waits. */
        void receive(byte[] data, Runnable handler) {
            if (free()) handler.run();
            else waiting.add(new Waiting(need, gameTicks, data, handler));
        }

        /** The game's tick is over, the player's with it. */
        void gameTick() {
            gameTicks++;
            while (!waiting.isEmpty() && waiting.peek().need <= done) waiting.poll().handler.run();
            if (!waiting.isEmpty() && gameTicks - waiting.peek().arrived >= MOST) forget();
        }

        /** What waits is handled now. */
        void release() {
            while (!waiting.isEmpty()) waiting.poll().handler.run();
        }

        /** The client has lost ticks: no comparison until its next message, and nothing waits. */
        void forget() {
            synchronized (this) {
                forgotten = sent;
                need = 0;
            }
            release();
        }

        /** A message that comes now is handled at once. */
        boolean free() {
            return waiting.isEmpty() && need <= done;
        }

        boolean waits() {
            return !waiting.isEmpty();
        }

        /** An entity goes, or another takes its number: a waiting message that may be about it is handled while it is there, and those before it. */
        void entityGoes(int id, UUID uuid) {
            int last = 0, i = 0;
            for (Waiting w : waiting) {
                i++;
                if (names(w.data, id, uuid)) last = i;
            }
            for (; last > 0 && !waiting.isEmpty(); last--) waiting.poll().handler.run();
        }
    }

    /** Whether a message may hold the number or the id of an entity, in one of the forms the old versions wrote them. Rather once too often. */
    static boolean names(byte[] data, int id, UUID uuid) {
        if (has(data, bytes(id, 4)) || has(data, variable(id)) || (short) id == id && has(data, bytes(id, 2))) return true;
        if (has(data, new byte[] {0x1f, (byte) 0x8b})) return true; // a packed tag: not to be told
        return uuid != null && (has(data, bytes(uuid.getMostSignificantBits(), 8))
                || has(data, uuid.toString().getBytes(StandardCharsets.UTF_8)));
    }

    private static byte[] bytes(long value, int length) {
        byte[] out = new byte[length];
        for (int i = length - 1; i >= 0; i--, value >>= 8) out[i] = (byte) value;
        return out;
    }

    private static byte[] variable(int value) {
        byte[] out = new byte[5];
        int n = 0;
        while ((value & ~0x7f) != 0) {
            out[n++] = (byte) (value & 0x7f | 0x80);
            value >>>= 7;
        }
        out[n++] = (byte) value;
        return java.util.Arrays.copyOf(out, n);
    }

    private static boolean has(byte[] data, byte[] part) {
        search:
        for (int at = 0; at <= data.length - part.length; at++) {
            for (int i = 0; i < part.length; i++) if (data[at + i] != part[i]) continue search;
            return true;
        }
        return false;
    }
}
