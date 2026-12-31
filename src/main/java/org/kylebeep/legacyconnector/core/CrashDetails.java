package org.kylebeep.legacyconnector.core;

import java.util.Map;
import net.minecraft.SystemReport;

/** The system details of an old mod's own crash report: the game's lines, those every mod registered, and those added to this report. */
public final class CrashDetails {
    private CrashDetails() {}

    public static void append(StringBuilder out, Map<String, String> own) {
        SystemReport details = new SystemReport();
        try {
            net.neoforged.neoforge.logging.CrashReportExtender.extendSystemReport(details);
        } catch (RuntimeException | LinkageError e) {
            details.setDetail("Mods' details", "~~ERROR~~ " + e);
        }
        own.forEach(details::setDetail);
        details.appendToCrashReportString(out);
    }

    /** The lines above the sections. */
    public static StringBuilder head(String description, String trace) {
        return new StringBuilder("---- Minecraft Crash Report ----\n\nTime: ").append(new java.text.SimpleDateFormat().format(new java.util.Date()))
                .append("\nDescription: ").append(description).append("\n\n").append(trace)
                .append("\n\nA detailed walkthrough of the error, its code path and all known details is as follows:\n").append("-".repeat(87)).append("\n\n");
    }
}
