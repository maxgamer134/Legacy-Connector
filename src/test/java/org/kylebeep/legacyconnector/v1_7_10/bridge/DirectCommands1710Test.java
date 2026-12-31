package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.command.CommandException;
import legacyconnector.v1_7_10.net.minecraft.command.CommandHandler;
import legacyconnector.v1_7_10.net.minecraft.command.ICommand;
import legacyconnector.v1_7_10.net.minecraft.command.ICommandSender;
import legacyconnector.v1_7_10.net.minecraft.util.ChatComponentTranslation;
import org.junit.jupiter.api.Test;

/** {@code CommandHandler.executeCommand} of a mod's own command, as 1.7.10's bytecode has it: errors go to the sender, the successes are counted. */
class DirectCommands1710Test {
    private final List<String> told = new ArrayList<>();
    private final List<String> ran = new ArrayList<>();
    private RuntimeException fault;
    private boolean allowed = true;

    private int run(String line) {
        var handler = new CommandHandler();
        handler.registerCommand((ICommand) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {ICommand.class}, (p, m, a) -> switch (m.getName()) {
            case "getCommandName" -> "tap";
            case "canCommandSenderUseCommand" -> allowed;
            case "isUsernameIndex" -> false;
            case "processCommand" -> {
                ran.add(String.join(",", (String[]) a[1]));
                if (fault != null) throw fault;
                yield null;
            }
            case "hashCode" -> 1;
            case "equals" -> p == a[0];
            case "compareTo" -> 0;
            default -> null;
        }));
        var sender = (ICommandSender) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {ICommandSender.class}, (p, m, a) -> {
            if (m.getName().equals("addChatMessage")) told.add(((ChatComponentTranslation) a[0]).getKey());
            return m.getReturnType() == boolean.class ? (Object) true : null;
        });
        return handler.executeCommand(sender, line);
    }

    @Test
    void aCommandThatWorksCounts() {
        assertEquals(1, run("/tap a b"));
        assertEquals(List.of("a,b"), ran);
        assertEquals(List.of(), told);
    }

    @Test
    void itsErrorGoesToTheSender() {
        fault = new CommandException("tap.broken");
        assertEquals(0, run("tap"));
        assertEquals(List.of("tap.broken"), told);
    }

    @Test
    void anyOtherFaultIsReportedAndContained() {
        fault = new IllegalStateException("pipe");
        assertEquals(0, run("tap"));
        assertEquals(List.of("commands.generic.exception"), told);
    }

    @Test
    void withoutThePermissionItDoesNotRun() {
        allowed = false;
        assertEquals(0, run("tap"));
        assertEquals(List.of(), ran);
        assertEquals(List.of("commands.generic.permission"), told);
    }
}
