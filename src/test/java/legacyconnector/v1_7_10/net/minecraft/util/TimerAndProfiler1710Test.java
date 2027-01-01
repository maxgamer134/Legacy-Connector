package legacyconnector.v1_7_10.net.minecraft.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.profiler.Profiler;
import org.junit.jupiter.api.Test;

/** 1.7.10's timer and profiler do what their bytecode did for a mod that uses them itself. */
class TimerAndProfiler1710Test {
    @Test
    void theSpeedAModSetsIsTheLengthOfATick() {
        Timer timer = new Timer(20.0F);
        assertEquals(50.0F, timer.mcc$tickLength(50.0F));
        timer.timerSpeed = 0.5F;
        assertEquals(100.0F, timer.mcc$tickLength(50.0F));
        timer.ticksPerSecond = 40.0F;
        assertEquals(50.0F, timer.mcc$tickLength(50.0F));
        timer.timerSpeed = 0.0F;
        assertEquals(Float.POSITIVE_INFINITY, timer.mcc$tickLength(50.0F));
    }

    @Test
    void aTimerOfAModCountsTheTicksThatPassed() {
        Timer timer = new Timer(20.0F);
        long system = System.currentTimeMillis() + 5000L, precise = System.nanoTime() / 1000000L + 5000L;
        timer.mcc$advance(system, precise); // too long ago: it only sets the clock
        assertEquals(0, timer.elapsedTicks);
        timer.mcc$advance(system + 125L, precise + 125L);
        assertEquals(2, timer.elapsedTicks);
        assertEquals(0.5F, timer.renderPartialTicks, 1.0E-3F);
        timer.mcc$advance(system + 1025L, precise + 1025L);
        assertEquals(10, timer.elapsedTicks, "never more than ten at once");
    }

    private static Profiler.Result named(List<?> data, String name) {
        for (Object o : data) if (((Profiler.Result) o).field_76331_c.equals(name)) return (Profiler.Result) o;
        throw new AssertionError(name);
    }

    @Test
    void theProfilerRecordsOnceItIsOn() {
        Profiler p = new Profiler();
        p.startSection("root");
        p.endSection();
        assertNull(p.getProfilingData("root"), "off");
        assertEquals("[UNKNOWN]", p.getNameOfLastSection());
        p.profilingEnabled = true;
        p.endSection(); // begun while it was off
        p.startSection("root");
        p.startSection("a");
        assertEquals("root.a", p.getNameOfLastSection());
        p.endStartSection("b");
        p.startSection("deep");
        p.endSection();
        p.endSection();
        p.endSection();
        p.profilingMap.put("root", 1000L);
        p.profilingMap.put("root.a", 250L);
        p.profilingMap.put("root.b", 500L);
        p.profilingMap.put("root.b.deep", 100L);
        List<?> data = p.getProfilingData("root");
        assertEquals("root.", ((Profiler.Result) data.get(0)).field_76331_c, "the section itself, its name ending with a dot");
        assertEquals(4, data.size());
        assertEquals("b", ((Profiler.Result) data.get(1)).field_76331_c, "the longest first");
        assertEquals(50.0D, named(data, "b").field_76332_a, 1.0E-6);
        assertEquals(25.0D, named(data, "unspecified").field_76332_a, 1.0E-6);
        assertEquals(999L, p.profilingMap.get("root"), "what was read fades");
        assertEquals(20.02D, named(p.getProfilingData("root.b"), "deep").field_76332_a, 0.3D);
    }

    @Test
    void anotherThreadDoesNotEndTheRecordedOnesSections() throws InterruptedException {
        Profiler p = new Profiler();
        p.profilingEnabled = true;
        p.clearProfiling();
        p.startSection("root");
        Thread other = new Thread(() -> {
            p.startSection("other");
            p.endSection();
            p.endSection();
        });
        other.start();
        other.join();
        assertEquals("root", p.getNameOfLastSection());
        p.endSection();
        assertTrue(p.profilingMap.containsKey("root"));
        assertEquals(1, p.profilingMap.size());
    }
}
