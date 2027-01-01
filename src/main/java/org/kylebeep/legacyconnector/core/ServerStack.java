package org.kylebeep.legacyconnector.core;

import com.sun.management.HotSpotDiagnosticMXBean;
import java.lang.management.ManagementFactory;

/**
 * The server thread with room for a legacy mod's deep cascades: a block whose removal removes the next one from inside its break call (a wind turbine with its
 * up to 343 relay blocks, #889). Each step takes about eighteen stack frames through the layer, and the usual stack ended in a StackOverflowError. The memory is
 * only taken as the stack grows into it. A player who asked for a larger stack ({@code -Xss}) keeps theirs.
 */
public final class ServerStack {
    static final long BYTES = 16L << 20;

    private ServerStack() {}

    public static Thread thread(ThreadGroup group, Runnable run, String name) {
        return new Thread(group, run, name, Math.max(BYTES, asked()));
    }

    /** The stack size threads get that name none, in bytes: {@code -Xss} or the same as {@code -XX:ThreadStackSize}; 0 when it isn't known. */
    static long asked() {
        try {
            return Long.parseLong(ManagementFactory.getPlatformMXBean(HotSpotDiagnosticMXBean.class).getVMOption("ThreadStackSize").getValue()) << 10;
        } catch (RuntimeException | LinkageError e) {
            return 0; // another kind of Java
        }
    }
}
