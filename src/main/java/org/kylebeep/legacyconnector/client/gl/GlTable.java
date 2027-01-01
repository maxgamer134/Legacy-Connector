package org.kylebeep.legacyconnector.client.gl;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import org.lwjgl.PointerBuffer;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.system.APIUtil;
import org.lwjgl.system.CallbackI;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.Pointer;
import org.lwjgl.system.libffi.FFICIF;
import org.lwjgl.system.libffi.FFIType;
import org.lwjgl.system.libffi.LibFFI;

/**
 * Puts a {@link Watcher} between the game and the graphics driver, for every caller at once (the game, mods, Sodium, Iris): LWJGL calls OpenGL
 * through a table of driver addresses in {@link GLCapabilities}, and each watched entry is replaced by a function that tells the watcher, hands the
 * call on to the driver with the same arguments and gives the driver's answer back. Nothing of this exists while the log is off: the table then
 * holds the driver's own addresses, and {@link #remove} puts them back.
 */
final class GlTable {
    /** Told about each watched call. {@code args} points at one pointer per argument (libffi); {@link #intArg} and {@link #longArg} read them. */
    interface Watcher {
        void before(int call, long args);

        void after(int call, long args, long answer);
    }

    /**
     * The watched calls and their C types: the answer first, then the arguments (V void, i int or enum, z GLboolean, f float, p pointer, offset or size).
     * From the function lists of OpenGL 3.2 to 4.6; an entry the driver does not have is left out.
     */
    static final String[] CALLS = {
        "glDrawArrays Viii", "glDrawElements Viiip", "glDrawRangeElements Viiiiip", "glDrawElementsBaseVertex Viiipi", "glDrawRangeElementsBaseVertex Viiiiipi",
        "glDrawArraysInstanced Viiii", "glDrawElementsInstanced Viiipi", "glDrawElementsInstancedBaseVertex Viiipii", "glDrawArraysInstancedBaseInstance Viiiii",
        "glDrawElementsInstancedBaseInstance Viiipii", "glDrawElementsInstancedBaseVertexBaseInstance Viiipiii", "glMultiDrawArrays Vippi", "glMultiDrawElements Vipipi",
        "glMultiDrawElementsBaseVertex Vipipip", "glDrawArraysIndirect Vip", "glDrawElementsIndirect Viip", "glMultiDrawArraysIndirect Vipii", "glMultiDrawElementsIndirect Viipii",
        "glClear Vi", "glBlitFramebuffer Viiiiiiiiii", "glReadPixels Viiiiiip", "glGetTexImage Viiiip", "glFinish V", "glFlush V",
        "glBindTexture Vii", "glActiveTexture Vi", "glDeleteTextures Vip", "glTexImage2D Viiiiiiiip", "glTexSubImage2D Viiiiiiiip", "glCopyTexImage2D Viiiiiiii", "glCopyTexSubImage2D Viiiiiiii",
        "glTexStorage2D Viiiii", "glGenerateMipmap Vi",
        "glBindBuffer Vii", "glDeleteBuffers Vip", "glBufferData Vippi", "glBufferSubData Vippp", "glBufferStorage Vippi", "glCopyBufferSubData Viippp", "glMapBuffer pii", "glMapBufferRange pippi",
        "glUnmapBuffer zi",
        "glBindVertexArray Vi", "glDeleteVertexArrays Vip", "glVertexAttribPointer Viiizip", "glVertexAttribIPointer Viiiip", "glEnableVertexAttribArray Vi", "glDisableVertexAttribArray Vi",
        "glCompileShader Vi", "glLinkProgram Vi", "glUseProgram Vi", "glDeleteProgram Vi",
        "glBindFramebuffer Vii", "glDeleteFramebuffers Vip", "glFramebufferTexture2D Viiiii", "glGetError i",
        "glEnable Vi", "glDisable Vi", "glDebugMessageCallback Vpp", "glDebugMessageControl Viiiipz"
    };
    private static final int COUNT = CALLS.length;
    private static final String[] TYPES = java.util.Arrays.stream(CALLS).map(c -> c.substring(c.indexOf(' ') + 2)).toArray(String[]::new);
    static final int GET_ERROR = index("glGetError"), ENABLE = index("glEnable"), DISABLE = index("glDisable"), LISTENER = index("glDebugMessageCallback"),
            LEVELS = index("glDebugMessageControl");

    private final GLCapabilities caps;
    private final Watcher watcher;
    private final Thread owner = Thread.currentThread();
    private final List<Hook> hooks = new ArrayList<>();
    /** The watcher's own OpenGL calls are not watched. */
    private boolean busy;

    private GlTable(GLCapabilities caps, Watcher watcher) {
        this.caps = caps;
        this.watcher = watcher;
    }

    static String name(int call) {
        return call >= 0 && call < COUNT ? CALLS[call].substring(0, CALLS[call].indexOf(' ')) : "call " + call;
    }

    /** The argument types of a call, without the answer's. */
    static String types(int call) {
        return TYPES[call];
    }

    /** The type of the answer. */
    static char answer(int call) {
        return CALLS[call].charAt(CALLS[call].indexOf(' ') + 1);
    }

    static int index(String name) {
        for (int i = 0; i < COUNT; i++) if (CALLS[i].startsWith(name) && CALLS[i].charAt(name.length()) == ' ') return i;
        throw new IllegalArgumentException(name);
    }

    static int intArg(long args, int i) {
        return MemoryUtil.memGetInt(MemoryUtil.memGetAddress(args + (long) i * Pointer.POINTER_SIZE));
    }

    static long longArg(long args, int i) {
        return MemoryUtil.memGetAddress(MemoryUtil.memGetAddress(args + (long) i * Pointer.POINTER_SIZE));
    }

    /** One argument as a number, by its type. */
    static long arg(long args, int i, char type) {
        return type == 'p' ? longArg(args, i) : type == 'z' ? MemoryUtil.memGetByte(MemoryUtil.memGetAddress(args + (long) i * Pointer.POINTER_SIZE)) : intArg(args, i);
    }

    /** Render thread, with the context current. */
    static GlTable install(GLCapabilities caps, Watcher watcher) throws ReflectiveOperationException {
        GlTable t = new GlTable(caps, watcher);
        try {
            Field table = GLCapabilities.class.getDeclaredField("addresses");
            table.setAccessible(true);
            PointerBuffer addresses = (PointerBuffer) table.get(caps);
            for (int i = 0; i < COUNT; i++) t.hook(i, addresses);
            t.attach();
        } catch (ReflectiveOperationException | RuntimeException e) {
            t.remove();
            throw e;
        }
        return t;
    }

    private void hook(int call, PointerBuffer table) throws ReflectiveOperationException {
        Field f = GLCapabilities.class.getField(name(call));
        long driver = f.getLong(caps);
        if (driver == 0) return;
        f.setAccessible(true);
        Hook h = new Hook(call, driver, f, table);
        hooks.add(h);
        for (int i = table.position(); i < table.limit(); i++) if (table.get(i) == driver) h.places.add(i);
    }

    int size() {
        return hooks.size();
    }

    /** Our entries go in. Only where the driver's address still stands: what a mod has put there since is its own. */
    void attach() {
        for (Hook h : hooks) {
            h.silent = false;
            for (int i : h.places) if (h.table.get(i) == h.driver) h.table.put(i, h.entry);
            h.set(h.driver, h.entry); // LWJGL's forms with a Java array read the address here
        }
    }

    /** The driver's addresses come back. The entry functions stay allocated and only hand on: a mod may have copied an address. */
    void remove() {
        for (Hook h : hooks) {
            h.silent = true;
            for (int i : h.places) if (h.table.get(i) == h.entry) h.table.put(i, h.driver);
            h.set(h.entry, h.driver);
        }
        owed = 0;
    }

    /** The log's own questions to OpenGL, outside a watched call. */
    void quietly(Runnable questions) {
        boolean before = busy;
        busy = true;
        try {
            questions.run();
        } finally {
            busy = before;
        }
    }

    boolean busy() {
        return busy;
    }

    private final class Hook implements CallbackI {
        final int call;
        final long driver, entry;
        final Field field;
        final PointerBuffer table;
        final List<Integer> places = new ArrayList<>();
        final FFICIF cif;
        volatile boolean silent = true;

        Hook(int call, long driver, Field field, PointerBuffer table) {
            this.call = call;
            this.driver = driver;
            this.field = field;
            this.table = table;
            String types = types(call);
            FFIType[] args = new FFIType[types.length()];
            for (int i = 0; i < args.length; i++) args[i] = type(types.charAt(i));
            cif = APIUtil.apiCreateCIF(LibFFI.FFI_DEFAULT_ABI, type(answer(call)), args);
            entry = address();
        }

        void set(long from, long to) {
            try {
                if (field.getLong(caps) == from) field.setLong(caps, to);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e); // it was made accessible when the hook was built
            }
        }

        private static FFIType type(char c) {
            return switch (c) {
                case 'V' -> LibFFI.ffi_type_void;
                case 'i' -> LibFFI.ffi_type_sint32;
                case 'z' -> LibFFI.ffi_type_uint8;
                case 'f' -> LibFFI.ffi_type_float;
                case 'p' -> LibFFI.ffi_type_pointer;
                default -> throw new IllegalArgumentException(String.valueOf(c));
            };
        }

        @Override
        public FFICIF getCallInterface() {
            return cif;
        }

        @Override
        public void callback(long ret, long args) {
            boolean tell = !silent && !busy && Thread.currentThread() == owner;
            if (tell) tell(true, args, 0);
            LibFFI.nffi_call(cif.address(), driver, ret, args);
            if (tell) {
                long answer = answer(call) == 'V' ? 0 : MemoryUtil.memGetLong(ret);
                tell(false, args, answer);
                if (call == GET_ERROR && owed != 0) {
                    MemoryUtil.memPutLong(ret, owed);
                    owed = (int) answer; // OpenGL can hold several errors: this one is next
                }
            }
        }

        /** An exception must not leave a function the driver's caller entered from native code: that ends the game. */
        private void tell(boolean before, long args, long answer) {
            busy = true;
            try {
                if (before) watcher.before(call, args);
                else watcher.after(call, args, answer);
            } catch (Throwable t) {
                GlLog.failed(t);
            } finally {
                busy = false;
            }
        }
    }

    /** An error the watcher took from the driver too early: the next {@code glGetError} of the game or a mod gets it, as without the log. */
    private int owed;

    void owedError(int error) {
        if (owed == 0) owed = error;
    }

    boolean owesError() {
        return owed != 0;
    }
}
