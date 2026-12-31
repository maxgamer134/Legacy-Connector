package org.kylebeep.legacyconnector.core.worldgen;

/**
 * Turns at laying out the game's strongholds, nether fortresses and end cities. Their pieces count what was placed, and which piece comes next, in static
 * fields that each layout sets back first: two at once mix their rooms. The game lays them out on one thread; old mods ask for them from their own
 * generators, and with a mod that makes chunks in parallel the game's own run on several threads too. A layout calls no mod and waits for nothing, so one
 * monitor for all of them cannot stand in anybody's way.
 */
public final class PieceLayouts {
    private static final Object TURN = new Object();

    private PieceLayouts() {}

    public static void alone(Runnable layout) {
        synchronized (TURN) {
            layout.run();
        }
    }

    public static <T> T alone(java.util.function.Supplier<T> layout) {
        synchronized (TURN) {
            return layout.get();
        }
    }
}
