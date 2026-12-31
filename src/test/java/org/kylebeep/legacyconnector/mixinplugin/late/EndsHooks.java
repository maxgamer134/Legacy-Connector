package org.kylebeep.legacyconnector.mixinplugin.late;

import java.util.ArrayList;
import java.util.List;

/** The hooks of {@code CoremodMethodEndsTest}'s coremod, and what stands for the run time's {@code CoremodShimPlaces} there ({@link Places}). */
public final class EndsHooks {
    public static final List<String> LOG = new ArrayList<>();

    private EndsHooks() {}

    public static void enter(int id) {
        LOG.add("enter " + id);
    }

    public static boolean filter(boolean value, int id) {
        LOG.add("filter " + value + " " + id);
        return !value;
    }

    public static int more(int value, int a) {
        return value * 100 + a;
    }

    public static Object named(Object value) {
        return "<" + value + ">";
    }

    public static boolean refuse(int n) {
        return n == 5;
    }

    public static void done(Object of, int id) {
        LOG.add("done " + of.getClass().getSimpleName() + " " + id);
    }

    public static void fails() {
        throw new IllegalStateException("on purpose");
    }

    /** Renamed to the run time's class in the test's JVM. */
    public static final class Places {
        public static boolean open(String spec) {
            return !new String(java.util.Base64.getDecoder().decode(spec), java.nio.charset.StandardCharsets.UTF_8).contains(".closed()I#");
        }

        public static void failed(String spec, Throwable error) {
            LOG.add("failed " + error.getMessage());
        }
    }
}
