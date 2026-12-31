package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.context.CommandContext;
import java.lang.reflect.Field;
import net.minecraft.commands.CommandResultCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.execution.TraceCallbacks;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.CommandEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Up to 1.20.1 {@code Commands.performCommand} and {@code performPrefixedCommand} ran the command to its end and answered its result: what the command
 * returned; for a forked one ({@code execute as @a run ...}) how many of its runs succeeded, also when there was only one; 0 for a failed one; the number of
 * commands for a function that returned nothing; 1 for one an event handler cancelled. 1.21.1 answers nothing, and inside another command it only queues.
 */
public final class CommandResults1201 {
    private CommandResults1201() {}

    private static final Logger LOGGER = LoggerFactory.getLogger(CommandResults1201.class);

    public static int performPrefixedCommand(Commands commands, CommandSourceStack source, String command) {
        String line = command.startsWith("/") ? command.substring(1) : command;
        return performCommand(commands, commands.getDispatcher().parse(line, source), line);
    }

    public static int performCommand(Commands commands, ParseResults<CommandSourceStack> parse, String command) {
        CommandSourceStack source = parse.getContext().getSource();
        Run run = new Run(forked(parse), CommandFunctionCompat.chainLimit(source));
        ParseResults<CommandSourceStack> heard = Commands.mapSource(parse, s -> s.withCallback(run, CommandResultCallback::chain));
        ThreadLocal<Object> running = Running.context();
        Object outer = running.get();
        running.remove();
        try {
            // a run of its own around the game's, which joins it: the only way to its tracer, which counts what a function runs
            Commands.executeCommandInContext(source, context -> {
                context.tracer(run);
                Events.ASKED.set(run);
                try {
                    commands.performCommand(heard, command);
                } finally {
                    Events.ASKED.remove();
                }
            });
        } catch (Exception e) {
            // performCommand did this itself; the command now runs after it
            LOGGER.error("'/{}' threw an exception", command, e);
            Component why = Component.literal(e.getMessage() == null ? e.getClass().getName() : e.getMessage());
            source.sendFailure(Component.translatable("command.failed").withStyle(style -> style.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, why))));
            return 0;
        } finally {
            if (outer == null) running.remove();
            else running.set(outer);
        }
        return run.value();
    }

    /** As brigadier's {@code CommandDispatcher.execute} found out: a redirect on the way to the command that may split it. */
    private static boolean forked(ParseResults<CommandSourceStack> parse) {
        if (parse.getReader().canRead()) return false; // does not run
        boolean forked = false;
        for (CommandContext<CommandSourceStack> c = parse.getContext().build(parse.getReader().getString()); c != null && c.getChild() != null; c = c.getChild()) {
            forked |= c.isForked();
        }
        return forked;
    }

    /** What one command reported. */
    static final class Run implements CommandResultCallback, TraceCallbacks {
        private final boolean forked;
        private final int limit;
        private boolean answered, cancelled;
        private int succeeded, sum, functions, entries;

        Run(boolean forked, int limit) {
            this.forked = forked;
            this.limit = limit;
        }

        int value() {
            if (cancelled) return 1;
            if (!answered && functions > 0) return forked ? functions : Math.min(entries, limit);
            return forked ? succeeded : sum;
        }

        @Override
        public void onResult(boolean success, int result) {
            answered = true;
            if (!success) return;
            succeeded++;
            sum += result;
        }

        @Override
        public void onCommand(int depth, String command) {
            if (depth > 0) entries++;
        }

        @Override
        public void onCall(int depth, ResourceLocation function, int size) {
            if (depth > 0) entries++;
            else functions++;
        }

        @Override
        public void onReturn(int depth, String command, int result) {}

        @Override
        public void onError(String message) {}

        @Override
        public void close() {}
    }

    /** The run in progress on this thread. */
    private static final class Running {
        private static final Field FIELD = field();

        private static Field field() {
            try {
                Field f = Commands.class.getDeclaredField("CURRENT_EXECUTION_CONTEXT");
                f.setAccessible(true);
                return f;
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }

        @SuppressWarnings("unchecked")
        static ThreadLocal<Object> context() {
            try {
                return (ThreadLocal<Object>) FIELD.get(null);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    /** Sees whether a handler cancelled the command: the game then says nothing. */
    private static final class Events {
        static final ThreadLocal<Run> ASKED = new ThreadLocal<>();

        static {
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, CommandEvent.class, Events::seen);
        }

        private static void seen(CommandEvent event) {
            Run run = ASKED.get();
            if (run == null) return;
            ASKED.remove(); // the first event is this command's
            if (event.isCanceled() && event.getException() == null) run.cancelled = true;
        }
    }
}
