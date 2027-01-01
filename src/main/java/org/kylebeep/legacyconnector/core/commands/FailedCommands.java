package org.kylebeep.legacyconnector.core.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;

/** A mod's command that failed: the old command handlers told the sender why and counted no success, whoever ran the command. */
public final class FailedCommands {
    private FailedCommands() {}

    /**
     * What a command throws to the game's dispatcher: the game tells the source the text and counts the command as failed (command blocks,
     * {@code execute store}). It keeps silent for a line that runs for several sources ({@code execute as @a run ...}), so those are told here.
     */
    public static CommandSyntaxException of(CommandSourceStack source, String line, Component text) {
        var server = source.getServer();
        if (server != null && forks(server.getCommands().getDispatcher(), line, source)) source.sendFailure(text);
        return new SimpleCommandExceptionType(text).create();
    }

    /** Whether a part of the line runs what follows it for several sources. */
    static <S> boolean forks(CommandDispatcher<S> dispatcher, String line, S source) {
        for (var part = dispatcher.parse(line, source).getContext().build(line); part != null; part = part.getChild()) if (part.isForked()) return true;
        return false;
    }
}
