package legacyconnector.v1_12_2.net.minecraftforge.client;

import legacyconnector.v1_12_2.net.minecraft.command.ICommand;

/**
 * Forge's client-side commands ({@code ClientCommandHandler.instance.registerCommand}): run on the client without asking the server. They
 * become the game's client commands (see {@code ClientCommands1122}), with the local player as the sender.
 */
public class ClientCommandHandler extends legacyconnector.v1_12_2.net.minecraft.command.CommandHandler {
    public static final ClientCommandHandler instance = new ClientCommandHandler();

    /** The last completions {@link #autoComplete} found. */
    public String[] latestAutoComplete = null;

    /**
     * Runs a line if it names a client command, with a slash or, where the command allows that, without. 1 for a command that ran, also when it failed itself;
     * 0 for a line that names none or one a listener of {@code CommandEvent} stopped (it is said then); -1 for one that was refused.
     */
    @Override
    public int executeCommand(legacyconnector.v1_12_2.net.minecraft.command.ICommandSender sender, String message) {
        String line = message.trim();
        boolean slash = line.startsWith("/");
        if (slash) line = line.substring(1);
        String[] words = line.split(" ");
        ICommand command = words.length == 0 ? null : getCommands().get(words[0]);
        try {
            if (command == null || !slash && command instanceof IClientCommand own && !own.allowUsageWithoutPrefix(sender, line)) return 0;
            if (!command.checkPermission(getServer(), sender)) {
                var refused = new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentTranslation("commands.generic.permission");
                refused.getStyle().setColor(legacyconnector.v1_12_2.net.minecraft.util.text.TextFormatting.RED);
                sender.sendMessage(refused);
                return -1;
            }
            String[] args = java.util.Arrays.copyOfRange(words, 1, words.length);
            var event = new legacyconnector.v1_12_2.net.minecraftforge.event.CommandEvent(command, sender, args);
            if (legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event)) {
                if (event.getException() != null) throw event.getException();
                return 0;
            }
            tryExecute(sender, args, command, line); // tells of its errors itself
            return 1;
        } catch (Throwable e) {
            if (!(e instanceof legacyconnector.v1_12_2.net.minecraft.command.CommandException)) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Commands").error("Legacy client command '{}' failed", line, e);
            }
            sender.sendMessage(org.kylebeep.legacyconnector.v1_12_2.bridge.CommandBridge1122.errorText(e));
            return -1;
        }
    }

    /** Completes a chat line starting with "/" against the client commands. */
    public void autoComplete(String leftOfCursor) {
        latestAutoComplete = null;
        if (leftOfCursor == null || !leftOfCursor.startsWith("/")) return;
        var player = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.mcc$get$player(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft());
        if (player == null) return;
        var completions = getTabCompletions(player, leftOfCursor.substring(1), player.getPosition());
        if (completions != null && !completions.isEmpty()) latestAutoComplete = completions.toArray(new String[0]);
    }
}
