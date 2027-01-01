package legacyconnector.v1_12_2.net.minecraft.profiler;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** 1.12.2's profiler answers a mod that reads its figures as its bytecode did. */
class Profiler1122Test {
    @Test
    void theFirstLineIsTheSectionItself() {
        Profiler p = new Profiler();
        p.profilingEnabled = true;
        p.profilingMap.put("root", 1000L);
        p.profilingMap.put("root.a", 250L);
        p.profilingMap.put("root.b", 500L);
        var data = p.getProfilingData("root");
        assertEquals("root.", data.get(0).profilerName);
        assertEquals("b", data.get(1).profilerName);
        assertEquals(999L, p.profilingMap.get("root"), "what was read fades");
    }
}
