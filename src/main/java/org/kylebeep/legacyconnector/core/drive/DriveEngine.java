package org.kylebeep.legacyconnector.core.drive;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.function.IntFunction;

/**
 * Runs the scripts of the driver side by side, one place each: every tick a place takes at most one step, and between steps it waits while the game
 * runs. There is one player: a step that needs it waits while another place keeps it ({@link Step#keep}). No game types.
 * A step that throws is reported and the script goes on with its next step, so that the tidying up at its end always runs.
 */
public final class DriveEngine {
    @FunctionalInterface
    public interface Action {
        void run(Script script) throws Throwable;
    }

    /** One thing done. {@code player}: needs the player; {@code keep}: the player stays with this script after it; {@code pause}: ticks until the next. */
    public record Step(String name, boolean player, boolean keep, int pause, Action action) {}

    /** What is done with one subject, in order. */
    public static final class Script {
        public final DrivePlan.Subject subject;
        private final Deque<Step> steps = new ArrayDeque<>();
        private boolean over;
        private boolean keepNow;
        /** The windows (by class) already gone through for this subject. */
        public final java.util.Set<String> windows = new java.util.HashSet<>();

        public Script(DrivePlan.Subject subject) {
            this.subject = subject;
        }

        public Script add(Step step) {
            steps.add(step);
            return this;
        }

        /** Steps to take next, before what is already planned (a menu that just opened). */
        public void then(List<Step> next) {
            for (int i = next.size() - 1; i >= 0; i--) steps.addFirst(next.get(i));
        }

        /** The step that runs keeps the player after all (what it did opened a window). */
        public void keepPlayer() {
            keepNow = true;
        }

        /** Nothing more is to do but the steps named "tidy". */
        public void stop() {
            over = true;
        }
    }

    @FunctionalInterface
    public interface Failures {
        void failed(Script script, String step, Throwable t);
    }

    private final Script[] places;
    private final int[] waits;
    private final IntFunction<Script> source;
    private final Failures failures;
    private final int budget;
    private int keeper = -1;
    private int ticks;
    private int started;
    private int abandoned;
    private boolean exhausted;

    /** @param source the next script for a place, or null when there is none; asked for no more after {@code budget} ticks */
    public DriveEngine(int size, int budget, IntFunction<Script> source, Failures failures) {
        this.places = new Script[size];
        this.waits = new int[size];
        this.budget = budget;
        this.source = source;
        this.failures = failures;
    }

    /** One tick; false when all is done. */
    public boolean tick() {
        ticks++;
        boolean busy = false;
        for (int i = 0; i < places.length; i++) {
            if (places[i] == null && !exhausted && ticks <= budget) {
                places[i] = source.apply(i);
                if (places[i] == null) exhausted = true;
                else started++;
            }
            if (places[i] == null) continue;
            busy = true;
            if (waits[i] > 0) {
                waits[i]--;
                continue;
            }
            step(i);
        }
        // a script that never lets go of its turn must not keep the run alive for ever
        if (busy && ticks > budget + Math.max(1200, budget / 4)) {
            for (int i = 0; i < places.length; i++) {
                if (places[i] != null) abandoned++;
                places[i] = null;
            }
            return false;
        }
        return busy || !exhausted && ticks < budget;
    }

    private void step(int i) {
        Script script = places[i];
        Step next = script.steps.peek();
        while (next != null && script.over && !next.name().equals("tidy")) {
            script.steps.poll();
            next = script.steps.peek();
        }
        if (next == null) {
            places[i] = null;
            if (keeper == i) keeper = -1;
            return;
        }
        if (next.player() && keeper >= 0 && keeper != i) return; // its turn comes
        script.steps.poll();
        script.keepNow = false;
        if (next.player()) keeper = next.keep() ? i : -1;
        else if (keeper == i && !next.keep()) keeper = -1;
        try {
            next.action().run(script);
            if (script.keepNow) keeper = i;
        } catch (Throwable t) {
            if (keeper == i) keeper = -1;
            if (t instanceof OutOfMemoryError e) throw e;
            failures.failed(script, next.name(), t);
        }
        waits[i] = Math.max(0, next.pause());
    }

    public int ticks() {
        return ticks;
    }

    public int started() {
        return started;
    }

    public int abandoned() {
        return abandoned;
    }
}
