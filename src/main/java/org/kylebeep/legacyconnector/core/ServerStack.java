package org.kylebeep.legacyconnector.core;

/**
 * The server thread with room for a legacy mod's deep cascades: a block whose removal removes the next one from inside its break call (a wind turbine with its
 * up to 343 relay blocks, #889). Each step takes about eighteen stack frames through the layer, and the usual stack ended in a StackOverflowError. The memory is
 * only taken as the stack grows into it.
 */
public final class ServerStack {
    static final long BYTES = 16L << 20;

    private ServerStack() {}

    public static Thread thread(ThreadGroup group, Runnable run, String name) {
        return new Thread(group, run, name, BYTES);
    }
}
