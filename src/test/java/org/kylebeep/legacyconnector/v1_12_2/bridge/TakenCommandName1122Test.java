package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.brigadier.CommandDispatcher;
import java.lang.reflect.Proxy;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.command.ICommand;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import org.junit.jupiter.api.Test;

/** A mod's command whose name a modern command has (LucraftCore's /locate) can still be typed, with the mod's id in front. */
class TakenCommandName1122Test {
    private static ICommand command(String name) {
        return (ICommand) Proxy.newProxyInstance(ICommand.class.getClassLoader(), new Class<?>[] {ICommand.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getName" -> name;
            case "getAliases" -> List.of();
            default -> null;
        });
    }

    @Test
    void theModernCommandStaysAndTheModsGetsItsOwnName() {
        var dispatcher = new CommandDispatcher<CommandSourceStack>();
        var modern = dispatcher.register(Commands.literal("locate"));
        CommandBridge1122.register(dispatcher, command("locate"));
        assertSame(modern, dispatcher.getRoot().getChild("locate"));
        assertNull(modern.getCommand());
        assertNotNull(dispatcher.getRoot().getChild("legacyconnector:locate").getCommand());
        assertFalse(CommandBridge1122.ours("locate"), "the game's");
        assertTrue(CommandBridge1122.ours("legacyconnector:locate"));
        CommandBridge1122.register(dispatcher, command("ownlocate"));
        assertNotNull(dispatcher.getRoot().getChild("ownlocate"));
    }
}
