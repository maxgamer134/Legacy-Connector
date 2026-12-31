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
import org.kylebeep.legacyconnector.core.commands.CommandRuns;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * What {@code Commands.performPrefixedCommand} and {@code performCommand} answered up to 1.20.2 (they answer nothing now): the number the command gave, how
 * many of the sources it was run for succeeded where it was forked ({@code execute as @a run ...}), 0 for a command that failed or was none, 1 for one a
 * listener of {@code CommandEvent} cancelled. The command has run when they return, as {@link CommandRuns#atOnce} explains, but for a {@code /function}
 * inside a function: that one comes after the command at work and answers 0, as it did. A function that returns no number of its own answers how many
 * commands it ran.
 */
public final class CommandResults1201 {
    private CommandResults1201() {}

    /** One command being run. A source made from its source during the run takes its callback along, also into a command run inside it. */
    private static final class Run implements CommandResultCallback, TraceCallbacks {
        final Run outer = RUNNING.get();
        final int limit;
        int succeeded, number, functions, entries;
        boolean answered, cancelled;
        ParseResults<CommandSourceStack> parsed;

        Run(int limit) {
            this.limit = limit;
        }

        @Override
        public void onResult(boolean success, int result) {
            if (RUNNING.get() != this) return;
            answered = true;
            if (!success) return;
            succeeded++;
            number = result;
        }

        /** 1.20.1's count of a function: each command in it, and each call of a further one. */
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

        int answer() {
            if (cancelled) return 1;
            if (!answered && functions > 0) return parsed != null && forked(parsed) ? functions : Math.min(entries, limit);
            return succeeded > 0 && parsed != null && forked(parsed) ? succeeded : succeeded > 0 ? number : 0;
        }
    }

    private static final ThreadLocal<Run> RUNNING = new ThreadLocal<>();
    private static boolean listening;

    /** The last listener: what the others left of the command. */
    static void lastWord(CommandEvent event) {
        Run run = RUNNING.get();
        if (run == null || run.parsed != null) return; // the first is the command's own, later ones belong to what it runs
        run.parsed = event.getParseResults();
        run.cancelled = event.isCanceled() && event.getException() == null;
    }

    private static synchronized void listen() {
        if (listening) return;
        listening = true;
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, CommandEvent.class, CommandResults1201::lastWord);
    }

    /** Brigadier's rule: a redirect that forks stands before the command itself. */
    static boolean forked(ParseResults<CommandSourceStack> parsed) {
        CommandContext<CommandSourceStack> at = parsed.getContext().build(parsed.getReader().getString());
        for (; at.getChild() != null; at = at.getChild()) if (at.isForked()) return true;
        return false;
    }

    public static int performPrefixedCommand(Commands commands, CommandSourceStack source, String command) {
        boolean behind = CommandRuns.inFunction()
                && CommandRuns.callsFunction(commands.getDispatcher().parse(command.startsWith("/") ? command.substring(1) : command, source));
        return run(source, behind, () -> commands.performPrefixedCommand(source, command));
    }

    public static int performCommand(Commands commands, ParseResults<CommandSourceStack> parsed, String command) {
        return run(parsed.getContext().getSource(), CommandRuns.inFunction() && CommandRuns.callsFunction(parsed), () -> commands.performCommand(parsed, command));
    }

    private static int run(CommandSourceStack source, boolean behind, Runnable command) {
        listen();
        Run run = new Run(CommandFunctionCompat.chainLimit(source));
        CommandResultCallback before = source.callback();
        // the source itself stays, not a copy: a mod's own subclass of it has its own ways to speak
        boolean set = callback(source, CommandResultCallback.chain(before, run));
        RUNNING.set(run);
        try {
            if (behind) CommandRuns.behind(command);
            else CommandRuns.atOnce(() -> traced(source, run, command));
        } finally {
            if (run.outer == null) RUNNING.remove();
            else RUNNING.set(run.outer);
            if (set) callback(source, before);
        }
        return run.answer();
    }

    /** A run of its own around the game's, which joins it: the only way to its tracer, which counts what a function runs. */
    private static void traced(CommandSourceStack source, Run run, Runnable command) {
        try {
            Commands.executeCommandInContext(source, context -> {
                context.tracer(run);
                command.run();
            });
        } catch (Exception e) { // performCommand said this itself; the command now runs after it
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Commands").error("A mod's command threw an exception", e);
            Component why = Component.literal(e.getMessage() == null ? e.getClass().getName() : e.getMessage());
            source.sendFailure(Component.translatable("command.failed").withStyle(style -> style.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, why))));
        }
    }

    private static volatile Field callback;

    private static boolean callback(CommandSourceStack source, CommandResultCallback to) {
        try {
            Field f = callback;
            if (f == null) {
                f = Declared.field(CommandSourceStack.class, "resultCallback");
                f.setAccessible(true);
                callback = f;
            }
            f.set(source, to);
            return true;
        } catch (ReflectiveOperationException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Commands").error("The result of a mod's command is not known: ", e);
            return false;
        }
    }
}
