package org.kylebeep.legacyconnector.core.client;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Which screen a mod's screen was put in place of while that one was opening (Forge's {@code GuiOpenEvent}: a handler cancels it and shows its
 * own, or names another), so that a failing replacement gives way to it: a player whose better mod list does not start gets the mod list, not
 * the game. Not thread safe: screens belong to the client thread.
 */
public final class ReplacedScreens<S> {
    /** One screen being announced to the mods. */
    public static final class Announcement<S> {
        private final Announcement<S> outer;
        private final Supplier<S> meant;
        private boolean refused;

        private Announcement(Announcement<S> outer, Supplier<S> meant) {
            this.outer = outer;
            this.meant = meant;
        }

        /** A handler asked for a screen that failed before: when nothing else came in its place the announced one opens. */
        public boolean refused() {
            return refused;
        }
    }

    private final Map<S, Supplier<S>> replaced = new WeakHashMap<>();
    private Announcement<S> current;
    private S restoring;

    /** The mods are asked about the screen {@code meant} gives; {@link #end} with the result, in a finally block. */
    public Announcement<S> begin(Supplier<S> meant) {
        current = new Announcement<>(current, meant);
        return current;
    }

    public void end(Announcement<S> announcement) {
        current = announcement.outer;
    }

    /** What gives the screen being announced, or null outside an announcement. */
    public Supplier<S> announced() {
        return current == null ? null : current.meant;
    }

    public void refuse() {
        if (current != null) current.refused = true;
    }

    /** {@code shown} stands in place of the screen {@code meant} gives. */
    public void replaces(S shown, Supplier<S> meant) {
        if (shown != null && meant != null) replaced.put(shown, meant);
    }

    /** The screen {@code shown} stood in place of, once; null when it replaced none. */
    public S failed(S shown) {
        Supplier<S> meant = replaced.remove(shown);
        S back = meant == null ? null : meant.get();
        return back == shown ? null : back;
    }

    /** Opens the replaced screen again, without asking the mods about it ({@link #restoring}). */
    public void restore(S back, Consumer<S> open) {
        restoring = back;
        try {
            open.accept(back);
        } finally {
            restoring = null;
        }
    }

    public boolean restoring(S screen) {
        return screen != null && screen == restoring;
    }
}
