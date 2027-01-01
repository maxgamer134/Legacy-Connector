package org.kylebeep.legacyconnector.v1_7_10.bridge;

/**
 * How many player ticks of the old mods one connection gets, and when. Up to 1.8 the server's player had no clock of its own: {@code NetHandlerPlayServer.processPlayer}
 * called {@code EntityPlayerMP.onUpdateEntity} for each movement packet, and the client sent one at the end of each of its player ticks. Several packets in
 * one server tick were several player ticks, no packet was none, and a mod's message was handled between the ticks it was sent between. So a mod that
 * counts the same ticks on both sides found its server never ahead of its client.
 * <p>
 * Here the server ticks the player by itself. This counts the client's ticks ({@link #clientTick}) and gives the old mods one tick for each, never more
 * than the server itself has made (a client can't hurry a mod), and for a client that is silent the server's own.
 * Main thread only.
 */
final class PacedTicks {
    /** The most ticks that wait for the client, and for how many server ticks a silent client is waited for. */
    static final int MOST = 10;

    /** A client that never told of a tick (without the layer, a fake player) is not waited for. */
    private boolean heard;
    /** Ticks the client has finished and no tick here was given for. */
    private int finished;
    /** Ticks of the server the old mods have not had; -1: they had one in advance, before a message. */
    private int due;
    /** Server ticks in a row without a word from the client. */
    private int silent;

    /** The client finished a tick. */
    void clientTick() {
        heard = true;
        silent = 0;
        if (finished <= MOST) finished++;
    }

    /**
     * The server ticks the player.
     *
     * @return how many ticks the old mods get now; the last one belongs around the player's own
     */
    int serverTick() {
        if (!heard) return 1;
        if (due <= MOST) due++;
        int now;
        if (finished == 0 && ++silent > MOST) {
            now = Math.max(due, 0); // the client hangs: what waited for it comes now, and from here on the server's own ticks
        } else {
            now = Math.max(Math.min(finished, due), 0);
            finished = Math.min(finished - now, 1);
        }
        due -= now;
        // a client that is there but slower than the server: as then, its player has fewer ticks
        if (due > MOST) due = MOST;
        return now;
    }

    /**
     * A message of an old mod is about to be handled.
     *
     * @return how many ticks the old mods get before it: those the client had finished when it sent the message
     */
    int beforeMessage() {
        int now = Math.max(Math.min(finished, due + 1), 0);
        finished = 0;
        due -= now;
        return now;
    }

    /** How many server ticks the old mods are behind (-1: one ahead). */
    int due() {
        return due;
    }
}
