package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import java.util.function.Supplier;
import net.neoforged.fml.CrashReportCallables;
import net.neoforged.fml.ISystemReportExtender;

/** Forge 36 {@code net.minecraftforge.fml.CrashReportExtender}: crash report sections go to NeoForge's {@link CrashReportCallables}. */
public final class CrashReportExtender1165 {
    private CrashReportExtender1165() {}

    public static void registerCrashCallable(ICrashCallable1165 callable) {
        CrashReportCallables.registerCrashCallable(new ISystemReportExtender() {
            @Override
            public String getLabel() {
                return callable.getLabel();
            }

            @Override
            public String get() {
                try {
                    return callable.call();
                } catch (Exception e) {
                    return "ERROR: " + e;
                }
            }
        });
    }

    public static void registerCrashCallable(String label, Supplier<String> text) {
        CrashReportCallables.registerCrashCallable(label, text);
    }

    /** Forge 36's {@code registerCrashCallable(label, Callable)}. */
    public static void registerCrashCallable(String label, java.util.concurrent.Callable<String> text) {
        CrashReportCallables.registerCrashCallable(label, () -> {
            try {
                return text.call();
            } catch (Exception e) {
                return "ERROR: " + e;
            }
        });
    }
}
