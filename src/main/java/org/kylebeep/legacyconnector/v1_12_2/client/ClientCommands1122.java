package org.kylebeep.legacyconnector.v1_12_2.client;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import legacyconnector.v1_12_2.net.minecraft.command.ICommand;
import legacyconnector.v1_12_2.net.minecraftforge.client.ClientCommandHandler;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

/** The commands mods registered with Forge's {@link ClientCommandHandler} become the game's client commands (run by the local player). */
public final class ClientCommands1122 {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Commands");

    private ClientCommands1122() {}

    public static void register() {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(ClientCommands1122::onRegister);
    }

    private static void onRegister(net.neoforged.neoforge.client.event.RegisterClientCommandsEvent e) {
        if (!Client1122.present()) return;
        for (ICommand command : ClientCommandHandler.instance.mcc$commands()) {
            java.util.List<String> names = new java.util.ArrayList<>();
            try {
                names.add(command.getName());
                if (command.getAliases() != null) names.addAll(command.getAliases());
            } catch (RuntimeException | LinkageError ex) {
                continue;
            }
            for (String name : names) {
                if (name == null || name.isEmpty() || name.indexOf(' ') >= 0 || e.getDispatcher().getRoot().getChild(name) != null) continue;
                e.getDispatcher().register(Commands.literal(name)
                        .executes(ClientCommands1122::run)
                        .then(Commands.argument("args", StringArgumentType.greedyString())
                                .suggests((ctx, builder) -> {
                                    String remaining = builder.getRemaining();
                                    var sub = builder.createOffset(builder.getStart() + remaining.lastIndexOf(' ') + 1);
                                    var sender = sender();
                                    if (sender != null) {
                                        try {
                                            var server = legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer.mcc$instance();
                                            String[] args = remaining.split(" ", -1);
                                            org.kylebeep.legacyconnector.core.LegacyCompletions.fitting(command.getTabCompletions(server, sender, args, sender.getPosition()), args,
                                                    () -> command.getTabCompletions(server, sender, new String[] {""}, sender.getPosition()), sender.getName()).forEach(sub::suggest);
                                        } catch (RuntimeException | LinkageError ex) {
                                            // no suggestions
                                        }
                                    }
                                    return sub.buildFuture();
                                })
                                .executes(ClientCommands1122::run)));
            }
        }
    }

    /** Whether a chat line without a slash ran a client command that allows that ({@code IClientCommand}); it is not said then. */
    static boolean said(String message) {
        if (message == null || message.isBlank() || message.trim().startsWith("/")) return false;
        var sender = sender();
        if (sender == null) return false;
        try {
            return prefixless(ClientCommandHandler.instance.getCommands(), sender, message) && ClientCommandHandler.instance.executeCommand(sender, message) != 0;
        } catch (RuntimeException | LinkageError e) {
            LOG.error("A legacy client command failed on the chat line's words", e);
            return false;
        }
    }

    /** Whether the line's first word names a command that takes it without a slash. */
    static boolean prefixless(java.util.Map<String, ICommand> commands, legacyconnector.v1_12_2.net.minecraft.command.ICommandSender sender, String message) {
        String line = message.trim();
        return commands.get(line.split(" ")[0]) instanceof legacyconnector.v1_12_2.net.minecraftforge.client.IClientCommand own && own.allowUsageWithoutPrefix(sender, line);
    }

    private static legacyconnector.v1_12_2.net.minecraft.client.entity.EntityPlayerSP sender() {
        return legacyconnector.v1_12_2.net.minecraft.client.Minecraft.mcc$get$player(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft());
    }

    /** Through Forge's handler, which asks the command, the listeners of {@code CommandEvent}, and tells the player what went wrong. */
    private static int run(CommandContext<CommandSourceStack> ctx) {
        var sender = sender();
        if (sender == null) return 0;
        String line = ctx.getInput();
        return Math.max(0, ClientCommandHandler.instance.executeCommand(sender, line.startsWith("/") ? line : "/" + line));
    }
}
