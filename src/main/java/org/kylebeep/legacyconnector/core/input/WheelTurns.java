package org.kylebeep.legacyconnector.core.input;

import java.util.ArrayList;
import java.util.List;

/**
 * What a turn of the mouse wheel tells old mods once the game has acted on it. Up to 1.12.2 the game turned the hotbar and posted Forge's
 * {@code MouseInputEvent} after that; NeoForge's scrolling event comes before. Client, render thread.
 */
public final class WheelTurns {
    private static final List<Runnable> DUE = new ArrayList<>();
    private static int turning;

    private WheelTurns() {}

    /** The game's own handling of one turn, then what was put off until after it. */
    public static void around(Runnable turn) {
        turning++;
        try {
            turn.run();
        } finally {
            turning--;
            if (turning == 0 && !DUE.isEmpty()) {
                List<Runnable> now = List.copyOf(DUE);
                DUE.clear();
                now.forEach(Runnable::run);
            }
        }
    }

    /** Runs {@code told} after the turn the game is handling; at once when it handles none. */
    public static void after(Runnable told) {
        if (turning > 0) DUE.add(told);
        else told.run();
    }
}
