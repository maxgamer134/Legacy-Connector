package legacyconnector.v1_12_2.net.minecraft.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.junit.jupiter.api.Test;

/** A sender's display name is, unless overridden, a plain text of its name. */
class CommandSenderNames1122Test {
    @Test
    void theDisplayNameIsTheName() {
        ICommandSender sender = new ICommandSender() {
            @Override
            public String getName() {
                return "Turtle 7";
            }

            @Override
            public boolean canUseCommand(int permLevel, String commandName) {
                return false;
            }

            @Override
            public World getEntityWorld() {
                return null;
            }

            @Override
            public MinecraftServer getServer() {
                return null;
            }
        };
        var name = assertInstanceOf(TextComponentString.class, sender.getDisplayName());
        assertEquals("Turtle 7", name.getText());
    }
}
