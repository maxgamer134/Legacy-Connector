package org.kylebeep.legacyconnector.client.gl;

import java.util.List;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL20C;

/**
 * For tests, with {@code -Dlegacyconnector.openglCheck=true} or {@link GlLog#check}: before each draw OpenGL is asked what is set, and what {@link GlRules} finds goes into
 * the OpenGL log with the mod and the Java calls. Finds on any card what only another one shows.
 * Without it there is nothing between the game and the driver. It makes drawing slow and changes nothing that is drawn.
 */
final class GlCheck {
    static final boolean WANTED = Boolean.getBoolean("legacyconnector.openglCheck");
    private static final int COMPILE = GlTable.index("glCompileShader"), LINK = GlTable.index("glLinkProgram"), DELETE = GlTable.index("glDeleteProgram");
    private static final int ARRAYS = GlTable.index("glDrawArrays"), ARRAYS_INSTANCED = GlTable.index("glDrawArraysInstanced"), ELEMENTS = GlTable.index("glDrawElements"),
            RANGE = GlTable.index("glDrawRangeElements"), ELEMENTS_BASE = GlTable.index("glDrawElementsBaseVertex"), ELEMENTS_INSTANCED = GlTable.index("glDrawElementsInstanced");

    private final GlMessages messages;
    private final GlState state = new GlState();

    GlCheck(GlMessages messages) {
        this.messages = messages;
    }

    static boolean draws(int call) {
        String name = GlTable.name(call);
        return name.startsWith("glDraw") || name.startsWith("glMultiDraw");
    }

    /** True when this draw has a grave fault not seen before: it has to be written down before the driver gets the draw, which may end the game. */
    boolean before(int call, long args) {
        if (!draws(call)) return false;
        boolean grave = false;
        for (GlRules.Finding f : GlRules.of(state.read(range(call, args)))) grave |= messages.add(f.severity(), "CHECK", f.text(), GlCaller::now) && f.severity().equals("HIGH");
        return grave;
    }

    void after(int call, long args) {
        if (call == DELETE) state.forget(GlTable.intArg(args, 0));
        if (call == LINK) {
            int id = GlTable.intArg(args, 0);
            state.forget(id);
            said("program", GL20C.glGetProgrami(id, GL20C.GL_LINK_STATUS) != 0, GL20C.glGetProgramInfoLog(id));
        }
        if (call == COMPILE) {
            int id = GlTable.intArg(args, 0);
            said("shader", GL20C.glGetShaderi(id, GL20C.GL_COMPILE_STATUS) != 0, GL20C.glGetShaderInfoLog(id));
        }
    }

    /** What the driver's compiler wrote: a program that links with a warning here may not link elsewhere. */
    private void said(String what, boolean fine, String log) {
        if (!fine || !log.isBlank()) messages.add(fine ? "LOW" : "HIGH", "COMPILER", "a " + what + (fine ? " was made with this remark: " : " could not be made: ") + log.strip(), GlCaller::now);
    }

    /** What a draw reads, from its arguments; null for the forms whose numbers are in memory. */
    static GlDraw.Range range(int call, long args) {
        boolean indexed = GlTable.name(call).contains("Elements");
        if (call == ARRAYS || call == ARRAYS_INSTANCED) {
            long first = GlTable.intArg(args, 1), count = GlTable.intArg(args, 2);
            return new GlDraw.Range(first, first + count - 1, call == ARRAYS ? 1 : GlTable.intArg(args, 3), null, 0, 0);
        }
        if (call == ELEMENTS || call == ELEMENTS_BASE || call == ELEMENTS_INSTANCED) return indexed(GlTable.intArg(args, 1), GlTable.intArg(args, 2), GlTable.longArg(args, 3),
                -1, call == ELEMENTS_INSTANCED ? GlTable.intArg(args, 4) : 1);
        if (call == RANGE) return indexed(GlTable.intArg(args, 3), GlTable.intArg(args, 4), GlTable.longArg(args, 5), GlTable.intArg(args, 2), 1);
        return indexed ? new GlDraw.Range(0, -1, 1, GlState.indexMemory(), 0, 0) : null;
    }

    private static GlDraw.Range indexed(int count, int type, long start, long last, int instances) {
        int size = type == GL11C.GL_UNSIGNED_BYTE ? 1 : type == GL11C.GL_UNSIGNED_SHORT ? 2 : 4;
        return new GlDraw.Range(0, last, instances, GlState.indexMemory(), start, (long) count * size);
    }

    static List<String> texts(GlDraw d) {
        return GlRules.of(d).stream().map(GlRules.Finding::text).toList();
    }
}
