package legacyconnector.v1_7_10.net.minecraft.crash;

import java.util.ArrayList;
import java.util.List;

/** The text of a crash. Legacy mods build these to report failures through {@code ReportedException}. */
public class CrashReport {
    private final String description;
    private final Throwable cause;
    private final List<CrashReportCategory> categories = new ArrayList<>();

    public CrashReport(String description, Throwable cause) {
        this.description = description;
        this.cause = cause;
    }

    /** A failure that brings its report keeps it, with every category added on the way. */
    public static CrashReport makeCrashReport(Throwable cause, String description) {
        if (cause instanceof legacyconnector.v1_7_10.net.minecraft.util.ReportedException reported) return reported.getCrashReport();
        return new CrashReport(description, cause);
    }

    public CrashReportCategory makeCategory(String name) {
        return makeCategoryDepth(name, 1);
    }

    public CrashReportCategory makeCategoryDepth(String name, int stackDepth) {
        CrashReportCategory category = new CrashReportCategory(this, name);
        categories.add(category);
        return category;
    }

    /** The report's system details, where mods add lines of their own. */
    private final CrashReportCategory theReportCategory = new CrashReportCategory(this, "System Details");

    public CrashReportCategory getCategory() {
        return theReportCategory;
    }

    public String getDescription() {
        return description;
    }

    public Throwable getCrashCause() {
        return cause;
    }

    private java.io.File saveFile;

    /** The file the report was written to (null until {@link #saveToFile} succeeded). */
    public java.io.File getFile() {
        return saveFile;
    }

    /** Writes the report to a file; false when that fails. */
    public boolean saveToFile(java.io.File file) {
        try {
            if (file.getParentFile() != null) file.getParentFile().mkdirs();
            java.nio.file.Files.writeString(file.toPath(), getCompleteReport());
            this.saveFile = file;
            return true;
        } catch (java.io.IOException e) {
            return false;
        }
    }

    public String getCompleteReport() {
        java.io.StringWriter trace = new java.io.StringWriter();
        if (cause != null) cause.printStackTrace(new java.io.PrintWriter(trace, true));
        StringBuilder sb = org.kylebeep.legacyconnector.core.CrashDetails.head(description, trace.toString());
        for (CrashReportCategory c : categories) c.appendTo(sb);
        org.kylebeep.legacyconnector.core.CrashDetails.append(sb, theReportCategory.mcc$sections());
        return sb.toString();
    }
}
