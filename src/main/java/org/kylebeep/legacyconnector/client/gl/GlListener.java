package org.kylebeep.legacyconnector.client.gl;

import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.KHRDebug;

/**
 * The log's place as the driver's listener. OpenGL has one listener per context, and the game or a mod may set its own at any time: Iris asks the game to set
 * its listener anew while it starts, which took the log's place. What they set is kept as they set it (the listener, the levels it hears, the switches) and
 * gets its messages through the log; the log stays the one the driver calls, and when it ends the driver has exactly what they set last.
 */
final class GlListener {
    /** The OpenGL calls used here. */
    interface Driver {
        long pointer(int name);

        boolean enabled(int cap);

        void enable(int cap, boolean on);

        void level(int severity, boolean on);

        void listener(long function, long user);
    }

    static final Driver DRIVER = new Driver() {
        @Override
        public long pointer(int name) {
            return GL11C.glGetPointer(name);
        }

        @Override
        public boolean enabled(int cap) {
            return GL11C.glIsEnabled(cap);
        }

        @Override
        public void enable(int cap, boolean on) {
            if (on) GL11C.glEnable(cap);
            else GL11C.glDisable(cap);
        }

        @Override
        public void level(int severity, boolean on) {
            KHRDebug.glDebugMessageControl(GL11C.GL_DONT_CARE, GL11C.GL_DONT_CARE, severity, (int[]) null, on);
        }

        @Override
        public void listener(long function, long user) {
            KHRDebug.nglDebugMessageCallback(function, user);
        }
    };

    /** The order of the game's levels, which its option glDebugVerbosity counts. */
    private static final int[] LEVELS = {GL43C.GL_DEBUG_SEVERITY_HIGH, GL43C.GL_DEBUG_SEVERITY_MEDIUM, GL43C.GL_DEBUG_SEVERITY_LOW, GL43C.GL_DEBUG_SEVERITY_NOTIFICATION};

    private final Driver gl;
    private final long ours;
    private final boolean[] hears = new boolean[LEVELS.length];
    private long function, user;
    private boolean output, synchronous;

    /** {@code verbosity}: the game's option; 0 leaves OpenGL's own rule, all but the low ones. */
    GlListener(Driver gl, long ours, int verbosity) {
        this.gl = gl;
        this.ours = ours;
        for (int i = 0; i < LEVELS.length; i++) hears[i] = verbosity > 0 ? i < verbosity : LEVELS[i] != GL43C.GL_DEBUG_SEVERITY_LOW;
        function = gl.pointer(GL43C.GL_DEBUG_CALLBACK_FUNCTION);
        user = gl.pointer(GL43C.GL_DEBUG_CALLBACK_USER_PARAM);
        output = gl.enabled(GL43C.GL_DEBUG_OUTPUT);
        synchronous = gl.enabled(GL43C.GL_DEBUG_OUTPUT_SYNCHRONOUS);
        listen();
    }

    private void listen() {
        gl.enable(GL43C.GL_DEBUG_OUTPUT, true);
        gl.enable(GL43C.GL_DEBUG_OUTPUT_SYNCHRONOUS, true); // the message comes inside the call that caused it, so the stack is the caller's
        gl.level(GL11C.GL_DONT_CARE, true);
        gl.listener(ours, 0);
    }

    /** The game's or a mod's listener, 0 for none. */
    long function() {
        return function;
    }

    long user() {
        return user;
    }

    /** Whether the game's or the mod's listener would have got this message. */
    boolean passes(int severity) {
        if (function == 0 || !output) return false;
        for (int i = 0; i < LEVELS.length; i++) if (LEVELS[i] == severity) return hears[i];
        return true;
    }

    /** Somebody set a listener. */
    void set(long function, long user) {
        if (function == ours) return; // put back by one who had asked for the present one
        this.function = function;
        this.user = user;
        listen();
    }

    /** Somebody chose which messages come. Choices by source, type or number reach the driver's list only until the next {@link #listen}. */
    void chose(int source, int type, int severity, int ids, boolean on) {
        if (source == GL11C.GL_DONT_CARE && type == GL11C.GL_DONT_CARE && ids == 0) {
            for (int i = 0; i < LEVELS.length; i++) if (severity == GL11C.GL_DONT_CARE || LEVELS[i] == severity) hears[i] = on;
        }
        listen();
    }

    /** Somebody called glEnable or glDisable. */
    void switched(int cap, boolean on) {
        if (cap == GL43C.GL_DEBUG_OUTPUT) output = on;
        else if (cap == GL43C.GL_DEBUG_OUTPUT_SYNCHRONOUS) synchronous = on;
        else return;
        if (!on) listen();
    }

    /** The log ends. */
    void end() {
        for (int i = 0; i < LEVELS.length; i++) gl.level(LEVELS[i], hears[i]);
        gl.listener(function, user);
        gl.enable(GL43C.GL_DEBUG_OUTPUT, output);
        gl.enable(GL43C.GL_DEBUG_OUTPUT_SYNCHRONOUS, synchronous);
    }
}
