package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import java.util.function.LongSupplier;
import org.junit.jupiter.api.Test;

/** Times counted in drawn frames last as long at any frame rate as at 60; at 60 and below nothing changes. */
class FrameStepsTest {
    private static final long SECOND = 1_000_000_000L;

    /** Frames of {@code rate} a second, each up to {@code uneven} of its length longer or shorter. */
    private static LongSupplier frames(double rate, double uneven, long seed) {
        Random random = new Random(seed);
        double each = SECOND / rate;
        return () -> Math.round(each * (1 + uneven * (2 * random.nextDouble() - 1)));
    }

    /** Frames that count in ten seconds, after one second of the same. */
    private static int counted(FrameSteps steps, LongSupplier gaps, boolean on) {
        long now = 5 * SECOND, from = now + SECOND, to = from + 10 * SECOND;
        int n = 0;
        while (now < to) {
            boolean counts = steps.begin(now, on);
            if (now >= from && counts) n++;
            now += gaps.getAsLong();
        }
        return n;
    }

    @Test
    void aFastDisplayCountsSixtyASecond() {
        for (double rate : new double[] {75, 100, 120, 144, 165, 240, 360, 1000}) {
            for (double uneven : new double[] {0, 0.3, 0.9}) {
                int n = counted(new FrameSteps(), frames(rate, uneven, 7), true);
                // a frame can count once only: some of the longest are lost where 75 very uneven ones come in a second, none is ever added
                int less = rate < 100 && uneven > 0.5 ? 36 : 5;
                assertTrue(n <= 605 && n >= 600 - less, n + " in ten seconds at " + rate + " a second, uneven by " + uneven);
            }
        }
    }

    @Test
    void sixtyAndBelowLeaveNoneOut() {
        for (double rate : new double[] {5, 20, 30, 45, 59.94, 60, 60.3, 62}) {
            FrameSteps steps = new FrameSteps();
            LongSupplier gaps = frames(rate, 0, 7);
            long now = 0;
            for (int i = 0; i < 3000; i++, now += gaps.getAsLong()) assertTrue(steps.begin(now, true), "frame " + i + " at " + rate);
        }
        // two short frames and a long one, 60 a second between them
        FrameSteps steps = new FrameSteps();
        long now = 0;
        for (int i = 0; i < 3000; i++, now += i % 3 == 0 ? 34_000_000L : 8_000_000L) assertTrue(steps.begin(now, true), "uneven frame " + i);
    }

    @Test
    void switchedOffEachFrameCounts() {
        assertEquals(2400, counted(new FrameSteps(), frames(240, 0, 7), false), 1);
    }

    /** What is lit for ten steps at each tick of the game, two steps in a frame (before and after the hotbar), as an overlay a ridden machine keeps alive. */
    private static int[] overlay(double rate, double uneven, boolean on) {
        FrameSteps steps = new FrameSteps();
        LongSupplier gaps = frames(rate, uneven, 11);
        long now = 0, tick = SECOND / 20, nextTick = SECOND, left = 10 * SECOND;
        long counter = 0, gone = 0;
        int missing = 0;
        for (; now < left + SECOND; now += gaps.getAsLong()) {
            boolean ridden = now < left;
            while (nextTick <= now) {
                if (ridden) counter = 10;
                nextTick += tick;
            }
            boolean counts = steps.begin(now, on);
            boolean lit = counter > 0;
            for (int event = 0; event < 2; event++) {
                counter -= counts ? 1 : 0;
                if (counter <= 0) counter = 0;
            }
            if (ridden && now > 2 * SECOND && !lit) missing++;
            if (!ridden && lit) gone = now - left;
        }
        return new int[] {missing, (int) (gone / 1_000_000)};
    }

    @Test
    void anOverlayKeptAliveByTheTicksIsInEachFrame() {
        int atSixty = overlay(60, 0, true)[1];
        for (double rate : new double[] {60, 100, 144, 240}) {
            for (double uneven : new double[] {0, 0.3, 0.8}) {
                int[] seen = overlay(rate, uneven, true);
                // very uneven frames at 60 a second can come five to a tick: there it goes out as it did in the old game, not more often
                int old = rate == 60 ? overlay(rate, uneven, false)[0] : 0;
                assertTrue(seen[0] <= old, seen[0] + " frames without it at " + rate + " uneven by " + uneven + ", " + old + " in the old game");
                assertTrue(Math.abs(seen[1] - atSixty) <= 50, "gone after " + seen[1] + " ms at " + rate + ", " + atSixty + " at 60");
            }
        }
        assertTrue(overlay(144, 0, false)[0] > 100, "without the repair it flashes");
    }

    /** A stall must not let the frames after it run ahead. */
    @Test
    void aStallIsNotMadeUpFor() {
        FrameSteps steps = new FrameSteps();
        long now = 0, each = SECOND / 240;
        for (int i = 0; i < 480; i++, now += each) steps.begin(now, true);
        now += SECOND / 2;
        int n = 0;
        for (int i = 0; i < 12; i++, now += each) if (steps.begin(now, true)) n++; // 50 ms
        assertTrue(n <= 4, n + " in the 50 ms after a stall");
    }

    /** An angle, a bar that goes to its value (two forms) and a glow, after two seconds of even frames; they start after the rate is known. */
    private static double[] moved(double rate, double uneven, boolean on) {
        FrameSteps steps = new FrameSteps();
        LongSupplier gaps = frames(rate, uneven, 3);
        long now = 0;
        double[] v = {0, 0, 0, 1};
        for (; now < SECOND; now += gaps.getAsLong()) steps.begin(now, on);
        long to = now + 2 * SECOND;
        for (; now < to; now += gaps.getAsLong()) {
            steps.begin(now, on);
            v[0] += steps.partOf(2.0);
            v[1] += (10 - v[1]) * steps.easeOf(0.02);
            v[2] += (10 - v[2]) / steps.easeByOf(50.0);
            v[3] *= steps.fadeOf(0.98);
        }
        return v;
    }

    @Test
    void whatMovesInFractionsMovesAsAtSixty() {
        double[] sixty = {240, 10 * (1 - Math.pow(0.98, 120)), 10 * (1 - Math.pow(0.98, 120)), Math.pow(0.98, 120)};
        for (double rate : new double[] {100, 120, 144, 165, 240, 360}) {
            double[] v = moved(rate, 0, true), un = moved(rate, 0.3, true);
            for (int i = 0; i < 4; i++) {
                assertEquals(sixty[i], v[i], sixty[i] * 0.025, i + " at " + rate);
                assertEquals(sixty[i], un[i], sixty[i] * 0.04, i + " at uneven " + rate);
            }
        }
        assertTrue(moved(240, 0, false)[0] > 900, "without the repair the angle turns four times as fast");
    }

    /** No arithmetic at all at 60 and below, and none when switched off. */
    @Test
    void atSixtyItIsTheConstantItself() {
        for (double rate : new double[] {10, 30, 60, 62, 144}) {
            FrameSteps steps = new FrameSteps();
            LongSupplier gaps = frames(rate, 0, 5);
            long now = 0;
            for (int i = 0; i < 500; i++, now += gaps.getAsLong()) {
                steps.begin(now, rate < 100);
                for (double k : new double[] {0.1, 0.05F, 0.98, 1.0E-4, -0.3}) {
                    assertEquals(k, steps.partOf(k), 0);
                    assertEquals(k, steps.easeOf(k), 0);
                    assertEquals(k, steps.easeByOf(k), 0);
                    assertEquals(k, steps.fadeOf(k), 0);
                }
            }
        }
        FrameSteps steps = new FrameSteps();
        for (long i = 0; i < 100; i++) steps.begin(i * SECOND / 240, true);
        steps.begin(30 * SECOND, true);
        assertEquals(2.0, steps.partOf(2.0), 0, "a pause is one step at most");
    }
}
