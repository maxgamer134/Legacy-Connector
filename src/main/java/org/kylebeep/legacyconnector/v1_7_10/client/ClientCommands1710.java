package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import legacyconnector.v1_7_10.net.minecraft.command.ICommand;
import legacyconnector.v1_7_10.net.minecraft.command.ICommandSender;
import legacyconnector.v1_7_10.net.minecraftforge.client.ClientCommandHandler;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/**
 * The commands mods registered with Forge's {@link ClientCommandHandler} become the game's client commands: run by the local player,
 * never sent to the server, completed through Brigadier with the command's own {@code addTabCompletionOptions}. They were only stored
 * before, so a 1.7.10 mod's client command (a minimap's or an inventory mod's) neither ran nor completed. Mods of 1.6.4 and older run on
 * the same shim and get it too.
 */
public final class ClientCommands1710 {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Commands");

    private ClientCommands1710() {}

    public static void register() {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(ClientCommands1710::onRegister);
    }

    private static void onRegister(net.neoforged.neoforge.client.event.RegisterClientCommandsEvent e) {
        for (ICommand command : java.util.List.copyOf(ClientCommandHandler.instance.mcc$commands())) {
            java.util.List<String> names = new java.util.ArrayList<>();
            try {
                names.add(command.getCommandName());
                java.util.List<?> aliases = command.getCommandAliases();
                if (aliases != null) for (Object a : aliases) if (a != null) names.add(String.valueOf(a));
            } catch (RuntimeException | LinkageError ex) {
                LOG.debug("Legacy client command {} has no readable name", command, ex);
                continue;
            }
            for (String name : names) {
                // the first of equal names wins, as in 1.7.10's handler; a name with a space cannot be a literal
                if (name == null || name.isEmpty() || name.indexOf(' ') >= 0 || e.getDispatcher().getRoot().getChild(name) != null) continue;
                e.getDispatcher().register(Commands.literal(name)
                        .executes(ctx -> run(ctx, command, new String[0]))
                        .then(Commands.argument("args", StringArgumentType.greedyString())
                                .suggests((ctx, builder) -> org.kylebeep.legacyconnector.v1_7_10.bridge.CommandBridge1710.suggestions(builder, command,
                                        ClientCommands1710::sender))
                                .executes(ctx -> run(ctx, command, StringArgumentType.getString(ctx, "args").trim().split(" +")))));
            }
        }
    }

    private static ICommandSender sender() {
        return legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$thePlayer(legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft());
    }

    private static int run(CommandContext<CommandSourceStack> ctx, ICommand command, String[] args) {
        ICommandSender sender = sender();
        if (sender == null) return 0;
        try {
            // 1.7.10's ClientCommandHandler asked the command first and answered with the permission message
            if (!command.canCommandSenderUseCommand(sender)) {
                ctx.getSource().sendFailure(Component.translatable("commands.generic.permission"));
                return 0;
            }
            command.processCommand(sender, args);
            return 1;
        } catch (RuntimeException | LinkageError ex) { // a CommandException too: told as the server's commands are, a wrong usage introduced as such
            ctx.getSource().sendFailure(org.kylebeep.legacyconnector.v1_7_10.bridge.CommandBridge1710.failure(command, ex));
            return 0;
        }
    }
}
