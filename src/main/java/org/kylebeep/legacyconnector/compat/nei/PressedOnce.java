package org.kylebeep.legacyconnector.compat.nei;

import java.util.function.Supplier;

/**
 * NEI told a handler of a click once, when the button went down. JEI asks at that moment whether the click would be taken, and sends it when the
 * button is let go. The handler hears the first of the two; its answer, and what it wanted to open, wait for the second. Client thread.
 */
final class PressedOnce {
    private static Object handler;
    private static int button;
    private static boolean taken;
    private static Runnable open;

    private PressedOnce() {}

    /** {@code asked}: the viewer only wants the answer yet. */
    static boolean send(Object to, int with, boolean asked, Supplier<Boolean> click) {
        if (asked) {
            forget();
            boolean answer = NeiBridge.probing(click);
            handler = to;
            button = with;
            taken = answer;
            open = NeiBridge.takeWanted();
            return answer;
        }
        if (handler != to || button != with) return click.get();
        boolean answer = taken;
        Runnable wanted = open;
        forget();
        if (wanted != null) wanted.run();
        return answer;
    }

    private static void forget() {
        handler = null;
        open = null;
        NeiBridge.takeWanted();
    }
}
