package org.kylebeep.legacyconnector.core.worldgen;

import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * {@code World.rand} of a world that several threads generate at once. The old game had one thread: a generator that seeded this random, or only drew from
 * it, had its numbers to itself. Mods read the field, so it is one object; while a thread is in a generation step it answers with numbers of that step
 * alone, and outside of one with those of the world. A step inside another has its own too, and gives the outer one's back.
 */
public final class StepRandom extends Random {
    private static final long serialVersionUID = 1L;

    /** A step's random, made when it is asked for. */
    private static final class Numbers {
        private Random random;
    }

    /**
     * The world's switches, as the generator of this step has them. Each step had a world of its own; one that several threads use must not show a switch a
     * generator turned on to the others, nor keep it when the generator failed.
     */
    public static final class Switches {
        public boolean immediateUpdates, capturingSnapshots, restoringSnapshots;

        /** Off, or, for a step inside another of the same region, as they are there. */
        private Switches(Switches outer) {
            if (outer == null) return;
            immediateUpdates = outer.immediateUpdates;
            capturingSnapshots = outer.capturingSnapshots;
            restoringSnapshots = outer.restoringSnapshots;
        }
    }

    private record Step(Object region, Numbers numbers, Switches switches, Step outer) {}

    private static final ThreadLocal<Step> STEPS = new ThreadLocal<>();
    /** Steps open on any thread: while there are none, nobody looks into the thread's own variable. */
    private static final AtomicInteger OPEN = new AtomicInteger();

    /** A step in {@code region} begins on this thread; null: terrain made in the middle of a step, which draws from the world's random. */
    public static void enter(Object region) {
        Step outer = STEPS.get();
        boolean same = region != null && outer != null && outer.region == region;
        Numbers numbers = region == null ? null : same ? outer.numbers : new Numbers();
        STEPS.set(new Step(region, numbers, new Switches(same ? outer.switches : null), outer));
        OPEN.incrementAndGet();
    }

    /** The step entered last on this thread is over. */
    public static void leave() {
        Step step = STEPS.get();
        if (step == null) return;
        OPEN.decrementAndGet();
        if (step.outer == null) STEPS.remove();
        else STEPS.set(step.outer);
    }

    /** The switches of the step this thread is in, or null outside of one. */
    public static Switches switches() {
        if (OPEN.get() == 0) return null;
        Step step = STEPS.get();
        return step == null ? null : step.switches;
    }

    /** Whether this thread has numbers of its own now. */
    public static boolean inStep() {
        return numbers() != null;
    }

    private static Numbers numbers() {
        if (OPEN.get() == 0) return null;
        Step step = STEPS.get();
        return step == null ? null : step.numbers;
    }

    private static Random own() {
        Numbers numbers = numbers();
        if (numbers == null) return null;
        if (numbers.random == null) numbers.random = new Random();
        return numbers.random;
    }

    /** False while {@link Random}'s constructor seeds this one: a world made in a step must not seed the step. */
    private final boolean made;

    public StepRandom() {
        made = true;
    }

    @Override
    public void setSeed(long seed) {
        Random own = made ? own() : null;
        if (own != null) own.setSeed(seed);
        else super.setSeed(seed);
    }

    /** Every number is made from these; {@code nextInt()} gives the upper bits as this method does. */
    @Override
    protected int next(int bits) {
        Random own = own();
        return own != null ? own.nextInt() >>> 32 - bits : super.next(bits);
    }

    /** It keeps every second number for the next call. */
    @Override
    public double nextGaussian() {
        Random own = own();
        return own != null ? own.nextGaussian() : super.nextGaussian();
    }
}
