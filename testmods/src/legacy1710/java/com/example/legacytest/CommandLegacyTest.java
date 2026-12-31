package com.example.legacytest;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatComponentText;

public class CommandLegacyTest extends CommandBase {
    @Override
    public String getCommandName() {
        return "legacytest";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/legacytest [chunks]";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 0;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        if (args.length == 1 && args[0].equals("chunks")) {
            SelfTest.makeNewChunks(LegacyTestMod.overworld());
            return;
        }
        sender.addChatMessage(new ChatComponentText("LegacyTest: " + SelfTest.summary()));
    }
}
