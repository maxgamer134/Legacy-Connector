package legacyconnector.v1_7_10.net.minecraft.crash;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.util.ReportedException;
import org.junit.jupiter.api.Test;

/** What a crash report says about missing and failing details, and whose report a reported failure keeps. */
class CrashReportText1710Test {
    @Test
    void aReportedFailureKeepsItsReport() {
        var cause = new IllegalStateException("broken");
        var report = CrashReport.makeCrashReport(cause, "Ticking");
        report.makeCategory("Machine");
        assertSame(report, CrashReport.makeCrashReport(new ReportedException(report), "Ticking the world"));
        var other = CrashReport.makeCrashReport(cause, "Ticking the world");
        assertNotSame(report, other);
        assertSame(cause, other.getCrashCause());
        assertEquals("Ticking the world", other.getDescription());
    }

    @Test
    void missingAndFailingDetails() {
        var category = new CrashReport("Ticking", new IllegalStateException("broken")).makeCategory("Machine");
        category.addCrashSection("Name", null);
        category.addCrashSection("Size", 7);
        category.addCrashSection("Failure", new IllegalArgumentException("no such slot"));
        category.addCrashSectionCallable("Tank", () -> {
            throw new UnsupportedOperationException("dry");
        });
        var out = new StringBuilder();
        category.appendToStringBuilder(out);
        String text = out.toString();
        assertTrue(text.contains("Name: ~~NULL~~"), text);
        assertTrue(text.contains("Size: 7"), text);
        assertTrue(text.contains("Failure: ~~ERROR~~ IllegalArgumentException: no such slot"), text);
        assertTrue(text.contains("Tank: ~~ERROR~~ UnsupportedOperationException: dry"), text);
    }
}
