package org.kylepitcock.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_12_2.net.minecraft.command.CommandBase;
import legacyconnector.v1_12_2.net.minecraft.command.ICommandSender;
import legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer;
import org.junit.jupiter.api.Test;

/** 1.12's CommandHandler ran a command once per entity when a selector for several stood where the command takes a name. */
class CommandUsernameIndex1122Test {
    static final class GiftCommand extends CommandBase {
        @Override
        public String getName() {
            return "gift";
        }

        @Override
        public String getUsage(ICommandSender sender) {
            return "/gift <item> <player>";
        }

        @Override
        public void execute(MinecraftServer server, ICommandSender sender, String[] args) {
        }

        @Override
        public boolean isUsernameIndex(String[] args, int index) {
            return index == 1;
        }
    }

    @Test
    void aSelectorForSeveralAtTheNameIsExpanded() {
        var command = new GiftCommand();
        assertEquals(1, CommandBridge1122.usernameIndex(command, new String[] {"apple", "@a"}));
        assertEquals(1, CommandBridge1122.usernameIndex(command, new String[] {"@e", "@e[type=Pig]"}));
        // one player by name, or a selector for exactly one, runs the command once as typed
        assertEquals(-1, CommandBridge1122.usernameIndex(command, new String[] {"apple", "Steve"}));
        assertEquals(-1, CommandBridge1122.usernameIndex(command, new String[] {"apple", "@p"}));
        assertEquals(-1, CommandBridge1122.usernameIndex(command, new String[] {"@a"}));
    }
}
