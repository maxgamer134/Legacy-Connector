package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.core.component.DataComponentPatch;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ArchitecturyFluidTag1201Test {
    public static final class Fluid {
        public DataComponentPatch getPatch() { return DataComponentPatch.EMPTY; }
    }

    @BeforeAll static void boot() { org.kylebeep.legacyconnector.GameForTests.boot(); }

    @Test
    void theMethodIsLookedUpOnce() {
        var threads = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        Fluid fluid = new Fluid();
        for (int i = 0; i < 20_000; i++) assertNull(ArchitecturyCompat.fluidGetTag(fluid));
        long before = threads.getCurrentThreadAllocatedBytes();
        for (int i = 0; i < 10_000; i++) ArchitecturyCompat.fluidGetTag(fluid);
        long each = (threads.getCurrentThreadAllocatedBytes() - before) / 10_000;
        assertTrue(each < 40, each + " bytes a call");
    }
}
