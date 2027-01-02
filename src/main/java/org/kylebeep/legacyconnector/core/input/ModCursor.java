package org.kylebeep.legacyconnector.core.input;

/**
 * LWJGL 2's {@code Mouse.setGrabbed} called by a mod. With no screen open it frees the pointer or takes it back, and the game is told, so that a screen
 * opening or closing afterwards finds its own state right. With a screen open the game's grab would close that screen, so only the pointer is hidden or
 * shown, until the mod says otherwise or another screen comes.
 */
public final class ModCursor {
    /** What is asked of the game. */
    public interface Game {
        boolean screenOpen();

        boolean grabbed();

        void grab();

        void release();

        void hidePointer(boolean hidden);
    }

    private volatile boolean freed;
    private volatile boolean hidden;

    public void set(boolean grab, Game game) {
        if (game.screenOpen()) {
            if (grab == hidden) return;
            hidden = grab;
            game.hidePointer(grab);
        } else if (grab) {
            freed = false;
            game.grab();
        } else if (game.grabbed()) {
            game.release();
            freed = true;
        }
    }

    /** The mod freed the pointer over the world: the old game did not take it back at the next click, and kept the focus. */
    public boolean freed() {
        return freed;
    }

    /** The mod hid the pointer over a screen. */
    public boolean hidden() {
        return hidden;
    }

    /** The game takes the pointer itself. */
    public void gameGrabs() {
        freed = false;
    }

    /** Another screen is set, or none. */
    public void screenChanges(Game game) {
        freed = false;
        if (!hidden) return;
        hidden = false;
        game.hidePointer(false);
    }
}
