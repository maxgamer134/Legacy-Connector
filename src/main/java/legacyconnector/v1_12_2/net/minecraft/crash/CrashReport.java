package legacyconnector.v1_12_2.net.minecraft.crash;

import java.util.ArrayList;
import java.util.List;

/** A crash report: a description, the cause and the categories mods add details to. */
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
        if (cause instanceof legacyconnector.v1_12_2.net.minecraft.util.ReportedException reported) return reported.getCrashReport();
        return new CrashReport(description, cause);
    }

    public String getDescription() {
        return description;
    }

    public Throwable getCrashCause() {
        return cause;
    }

    public CrashReportCategory makeCategory(String name) {
        CrashReportCategory c = new CrashReportCategory(this, name);
        categories.add(c);
        return c;
    }

    public CrashReportCategory makeCategoryDepth(String name, int stacktraceLength) {
        return makeCategory(name);
    }

    /** The report's system details, where mods add lines of their own. */
    private final CrashReportCategory systemDetailsCategory = new CrashReportCategory(this, "System Details");

    public CrashReportCategory getCategory() {
        return systemDetailsCategory;
    }

    /** The cause's stack trace; a cause without a message of the kinds that rarely have one is printed with the report's description. */
    public String getCauseStackTraceOrString() {
        // the original failed here for a report without a cause; none is a plain "null"
        if (cause == null) return "null";
        Throwable shown = cause;
        if (cause.getMessage() == null) {
            if (cause instanceof NullPointerException) shown = new NullPointerException(description);
            else if (cause instanceof StackOverflowError) shown = new StackOverflowError(description);
            else if (cause instanceof OutOfMemoryError) shown = new OutOfMemoryError(description);
            shown.setStackTrace(cause.getStackTrace());
        }
        java.io.StringWriter out = new java.io.StringWriter();
        shown.printStackTrace(new java.io.PrintWriter(out, true));
        return out.toString();
    }

    /**
     * Appends the stack head, the categories and the system details. The head is the first line of the cause's trace, as the categories of this
     * layer keep no trace of their own (the original took the first line of the first category's); the details are the running game's.
     */
    public void getSectionsInStringBuilder(StringBuilder builder) {
        StackTraceElement[] trace = cause == null ? new StackTraceElement[0] : cause.getStackTrace();
        if (!categories.isEmpty() && trace.length > 0) {
            builder.append("-- Head --\nStacktrace:\n\tat ").append(trace[0]).append("\n\n");
        }
        for (CrashReportCategory c : categories) {
            c.appendToStringBuilder(builder);
            builder.append("\n\n");
        }
        org.kylebeep.legacyconnector.core.CrashDetails.append(builder, systemDetailsCategory.mcc$details());
    }

    public String getCompleteReport() {
        StringBuilder b = org.kylebeep.legacyconnector.core.CrashDetails.head(description, getCauseStackTraceOrString());
        getSectionsInStringBuilder(b);
        return b.toString();
    }

    public String toString() {
        return getCompleteReport();
    }

    // ---- area F

    private java.io.File mcc$file;

    public java.io.File getFile() {
        return mcc$file;
    }

    /** Writes the complete report to the file (its folder is created); false when it could not be written. */
    public boolean saveToFile(java.io.File toFile) {
        if (mcc$file != null) return false;
        try {
            if (toFile.getParentFile() != null) toFile.getParentFile().mkdirs();
            java.nio.file.Files.writeString(toFile.toPath(), getCompleteReport(), java.nio.charset.StandardCharsets.UTF_8);
            mcc$file = toFile;
            return true;
        } catch (java.io.IOException | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.12.2").error("Could not save crash report to {}", toFile, e);
            return false;
        }
    }
}
