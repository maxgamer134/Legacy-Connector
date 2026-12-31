package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.commands.HelpCommand;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** /help and the name of a mod's command shows the usage line the mod wrote. */
class OldCommandHelpTest {
    private final List<Component> told = new ArrayList<>();
    private final CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private CommandSourceStack player() {
        CommandSource source = new CommandSource() {
            @Override public void sendSystemMessage(Component text) { told.add(text); }
            @Override public boolean acceptsSuccess() { return true; }
            @Override public boolean acceptsFailure() { return true; }
            @Override public boolean shouldInformAdmins() { return false; }
        };
        return new CommandSourceStack(source, Vec3.ZERO, Vec2.ZERO, null, 0, "Alex", Component.literal("Alex"), null, null);
    }

    private static void isUsage(Component text, String line) {
        var outer = (TranslatableContents) text.getSiblings().get(0).getContents(); // sendFailure puts the text into a red one
        assertEquals("commands.generic.usage", outer.getKey());
        assertEquals(line, ((TranslatableContents) ((Component) outer.getArgs()[0]).getContents()).getKey());
    }

    @Test
    void help1122() throws Exception {
        HelpCommand.register(dispatcher);
        testmod1122.HelpfulCommand1122.addTo(dispatcher);
        dispatcher.execute("help lamp", player());
        isUsage(told.get(0), "/lamp <on|off>");
        told.clear();
        dispatcher.execute("help light", player());
        isUsage(told.get(0), "/lamp <on|off>");
        told.clear();
        dispatcher.execute("help help", player());
        assertEquals("/help [<command>]", told.get(0).getString(), "the game's own commands keep the game's help");
    }

    @Test
    void help1710() throws Exception {
        HelpCommand.register(dispatcher);
        testmod1710.HelpfulCommand1710.addTo(dispatcher);
        dispatcher.execute("help lamp", player());
        isUsage(told.get(0), "/lamp <on|off>");
    }

    /** The line as the game runs it: how often it succeeded, and an error goes to the source ({@code ExecuteCommand}). */
    private int run(String line) {
        var source = player();
        try {
            return dispatcher.execute(line, source);
        } catch (CommandSyntaxException e) {
            source.handleError(e, false, null);
            return 0;
        }
    }

    @Test
    void aWrongUsageIsIntroducedAsOne() throws Exception {
        testmod1710.HelpfulCommand1710.addTo(dispatcher);
        assertEquals(0, run("lamp"));
        assertEquals(1, told.size());
        isUsage(told.get(0), "/lamp <on|off>");
    }

    @Test
    void aWrongUsageIsIntroducedAsOne1122() throws Exception {
        testmod1122.HelpfulCommand1122.addTo(dispatcher);
        assertEquals(0, run("lamp"));
        assertEquals(1, told.size());
        isUsage(told.get(0), "/lamp <on|off>");
    }
}
