package org.kylebeep.legacyconnector.core.commands;

import java.lang.reflect.Field;
import net.minecraft.commands.Commands;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * Commands that old code runs. Up to 1.20.2 a command had ended when the call that ran it returned, also where another command was at work; the game now
 * puts such a command behind the one at work, so its caller goes on before anything has happened. Only a function was put behind, and only behind another
 * function: 1.12.2's and 1.20.1's function managers ran one at a time and answered 0 for the next, which came after the command that asked for it.
 */
public final class CommandRuns {
    private CommandRuns() {}

    private static volatile ThreadLocal<Object> current;

    /** {@code Commands.CURRENT_EXECUTION_CONTEXT}: what the command at work on this thread queues into. */
    @SuppressWarnings("unchecked")
    private static ThreadLocal<Object> current() throws ReflectiveOperationException {
        ThreadLocal<Object> c = current;
        if (c == null) {
            Field f = Declared.field(Commands.class, "CURRENT_EXECUTION_CONTEXT");
            f.setAccessible(true);
            current = c = (ThreadLocal<Object>) f.get(null);
        }
        return c;
    }

    /** The run of the function around commands that {@link #atOnce} runs on their own. */
    private static final ThreadLocal<Object> AROUND = new ThreadLocal<>();
    private static volatile Field depth;

    /** The run of the function at work on this thread, or null: its commands are one level deeper than a command somebody typed. */
    private static Object function() throws ReflectiveOperationException {
        Object at = current().get();
        if (at != null) {
            Field f = depth;
            if (f == null) {
                f = Declared.field(net.minecraft.commands.execution.ExecutionContext.class, "currentFrameDepth");
                f.setAccessible(true);
                depth = f;
            }
            if (f.getInt(at) > 0) return at;
        }
        return AROUND.get();
    }

    /** A function is at work on this thread. */
    public static boolean inFunction() {
        try {
            return function() != null;
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    /** Whether the command ends in {@code /function} ({@code execute as @a run function ...} does). */
    public static boolean callsFunction(com.mojang.brigadier.ParseResults<?> parsed) {
        var nodes = parsed.getContext().getLastChild().getNodes();
        return !nodes.isEmpty() && nodes.get(0).getNode().getName().equals("function");
    }

    /** The commands {@code run} gives to the game come behind the command of the function at work; at once when there is none. */
    public static void behind(Runnable run) {
        ThreadLocal<Object> at;
        Object function;
        try {
            at = current();
            function = function();
        } catch (ReflectiveOperationException e) {
            run.run();
            return;
        }
        if (function == null) {
            atOnce(run);
            return;
        }
        Object before = at.get();
        at.set(function);
        try {
            run.run();
        } finally {
            at.set(before);
        }
    }

    /** The commands {@code run} gives to the game have run when this returns. */
    public static void atOnce(Runnable run) {
        ThreadLocal<Object> at;
        Object function;
        try {
            at = current();
            function = function();
        } catch (ReflectiveOperationException e) {
            run.run();
            return;
        }
        Object outer = at.get();
        if (outer == null) {
            run.run();
            return;
        }
        Object around = AROUND.get();
        AROUND.set(function);
        at.set(null);
        try {
            run.run();
        } finally {
            at.set(outer);
            if (around == null) AROUND.remove();
            else AROUND.set(around);
        }
    }
}
