package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraftforge.fml.common.FMLCommonHandler;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.ICrashCallable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A crash report a mod makes has the system details, with the lines mods registered for them, and the trace of its cause. */
class CrashDetailsTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        FMLCommonHandler.instance().registerCrashCallable(new ICrashCallable() {
            @Override
            public String getLabel() {
                return "Coils";
            }

            @Override
            public String call() {
                return "3 wound";
            }
        });
    }

    private static void check(String text) {
        int section = text.indexOf("-- Coil winding --"), details = text.indexOf("-- System Details --");
        assertTrue(text.startsWith("---- Minecraft Crash Report ----"), text);
        assertTrue(text.contains("Description: Winding a coil"), text);
        assertTrue(text.contains("IllegalStateException: snapped"), text);
        assertTrue(text.contains("at " + CrashDetailsTest.class.getName()), text);
        assertTrue(section > 0 && details > section, text);
        assertTrue(text.indexOf("Turns: 12") > section, text);
        assertTrue(text.indexOf("Coils: 3 wound") > details, text);
        assertTrue(text.indexOf("Wire: copper") > details, text);
        assertEquals(details, text.lastIndexOf("-- System Details --"), text);
    }

    @Test
    void of1122() {
        var report = legacyconnector.v1_12_2.net.minecraft.crash.CrashReport.makeCrashReport(new IllegalStateException("snapped"), "Winding a coil");
        report.getCategory().addCrashSection("Wire", "copper");
        report.makeCategory("Coil winding").addCrashSection("Turns", 12);
        assertEquals("System Details", report.getCategory().getName());
        check(report.getCompleteReport());
    }

    @Test
    void of1710() {
        var report = legacyconnector.v1_7_10.net.minecraft.crash.CrashReport.makeCrashReport(new IllegalStateException("snapped"), "Winding a coil");
        report.getCategory().addCrashSection("Wire", "copper");
        report.makeCategory("Coil winding").addCrashSection("Turns", 12);
        assertEquals("System Details", report.getCategory().getName());
        check(report.getCompleteReport());
    }
}
