package org.kylebeep.legacyconnector.core.commands;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The game says nothing of an error in a line that runs for several sources: which lines those are. */
class FailedCommandsTest {
    private static LiteralArgumentBuilder<String> literal(String name) {
        return LiteralArgumentBuilder.literal(name);
    }

    @Test
    void aLineForSeveralSources() {
        var dispatcher = new CommandDispatcher<String>();
        dispatcher.register(literal("lamp").executes(c -> 1));
        var execute = dispatcher.register(literal("execute"));
        dispatcher.register(literal("execute").then(literal("run").redirect(dispatcher.getRoot()))
                .then(literal("each").fork(execute, c -> List.of("a", "b"))).then(literal("at").redirect(execute, c -> "a")));
        assertFalse(FailedCommands.forks(dispatcher, "lamp", "me"));
        assertFalse(FailedCommands.forks(dispatcher, "execute at run lamp", "me"));
        assertTrue(FailedCommands.forks(dispatcher, "execute each run lamp", "me"));
        assertTrue(FailedCommands.forks(dispatcher, "execute at each at run lamp", "me"));
    }
}
