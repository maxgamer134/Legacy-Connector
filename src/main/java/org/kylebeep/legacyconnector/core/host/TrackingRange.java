package org.kylebeep.legacyconnector.core.host;

/** How far away an old mod's entity is still sent to the players, as the mod registered it. */
public final class TrackingRange {
    private TrackingRange() {}

    /**
     * As far as the game can count: it makes blocks of the chunks again, and a dedicated server multiplies those by its broadcast percentage, which goes up
     * to 1000. Past that the product turns negative and nobody is sent the entity.
     */
    private static final int MOST = Integer.MAX_VALUE / 1000 / 16;

    /**
     * The range in chunks, the modern unit, rounded up so that nobody loses sight of the entity earlier than before. Without a range (an entry registered
     * with no tracker, which the old game tracked by its class) it is 64 blocks.
     */
    public static int chunks(int blocks) {
        return blocks <= 0 ? 4 : (int) Math.min(MOST, (blocks + 15L) / 16L);
    }
}
