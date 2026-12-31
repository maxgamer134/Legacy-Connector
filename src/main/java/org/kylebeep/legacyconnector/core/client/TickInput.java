package org.kylebeep.legacyconnector.core.client;

import java.util.ArrayDeque;

/**
 * The mouse and key events of a legacy screen that overrides its per-tick input method (MCP {@code handleInput}). Legacy versions handled the waiting events
 * inside that method, once a tick, so what an override does around the {@code super} call is ordered with them: a map that clears its scroll distance
 * and then takes the drags keeps that distance until the next tick. Such a screen's events wait for the tick; every other screen gets them at once.
 */
public final class TickInput {
    private final boolean waits;
    private final ArrayDeque<Runnable> events = new ArrayDeque<>();
    private final ArrayDeque<Runnable> keys = new ArrayDeque<>();

    /** {@code base}: the shim's screen class, whose own {@code method} (no parameters) does not count as an override. */
    public TickInput(Object screen, Class<?> base, String method) {
        this.waits = overrides(screen.getClass(), base, method);
    }

    private static boolean overrides(Class<?> type, Class<?> base, String method) {
        for (Class<?> c = type; c != null && c != base; c = c.getSuperclass()) {
            try {
                c.getDeclaredMethod(method);
                return true;
            } catch (NoSuchMethodException | LinkageError e) {
                // not in this class (or its methods name classes that are absent): look further up
            }
        }
        return false;
    }

    /** An event of the game: handled now, or when the screen takes its input. */
    public void event(Runnable event) {
        if (waits) events.add(event);
        else event.run();
    }

    /** A key event: like {@link #event}, but taken after the mouse, whose queue the legacy {@code handleInput} read out first. */
    public void key(Runnable event) {
        if (waits) keys.add(event);
        else event.run();
    }

    /** The screen takes what is waiting. */
    public void take() {
        for (Runnable event; (event = events.poll()) != null; ) event.run();
        for (Runnable event; (event = keys.poll()) != null; ) event.run();
    }
}
