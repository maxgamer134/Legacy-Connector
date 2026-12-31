package org.kylebeep.legacyconnector.core;

import com.google.common.collect.MapMaker;
import java.util.Map;

/**
 * The hand of the block click a player is in. 1.12's PlaceEvent named the hand that placed; NeoForge's EntityPlaceEvent does not, and
 * comes while the click that placed is still being handled.
 */
public final class ClickHand {
    private record Click(long time, boolean offHand) {}

    /** By identity: the client's and the server's player of a single player game are equal. */
    private static final Map<Object, Click> LAST = new MapMaker().weakKeys().makeMap();

    private ClickHand() {}

    public static void clicked(Object player, long time, boolean offHand) {
        LAST.put(player, new Click(time, offHand));
    }

    /** Runs a use that a mod's code makes with one of the player's hands; the click it happens in, if any, is the last one again afterwards. */
    public static boolean during(Object player, long time, boolean offHand, java.util.function.BooleanSupplier use) {
        if (player == null) return use.getAsBoolean();
        Click outer = LAST.put(player, new Click(time, offHand));
        try {
            return use.getAsBoolean();
        } finally {
            if (outer == null) LAST.remove(player);
            else LAST.put(player, outer);
        }
    }

    /** Whether the player's click of this tick was the off hand's; {@code otherwise} when there was none. */
    public static boolean offHand(Object player, long time, boolean otherwise) {
        Click click = LAST.get(player);
        return click != null && click.time == time ? click.offHand : otherwise;
    }
}
