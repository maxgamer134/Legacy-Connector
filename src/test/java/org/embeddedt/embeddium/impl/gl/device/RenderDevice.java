package org.embeddedt.embeddium.impl.gl.device;

/** Stand-in for Embeddium's interface of this name (1.0.15): whether graphics calls are allowed. */
public interface RenderDevice {
    boolean[] ACTIVE = new boolean[1];

    static void enterManagedCode() {
        ACTIVE[0] = true;
    }

    static void exitManagedCode() {
        ACTIVE[0] = false;
    }
}
