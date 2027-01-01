package org.kylebeep.legacyconnector.client.gl;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.common.NeoForge;

/** {@code /legacyconnector opengl [on|off|<seconds>]}: a command of the client, so it works on a server too; the server's own {@code /legacyconnector} commands still reach it. */
public final class GlLogCommand {
    private GlLogCommand() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((RegisterClientCommandsEvent e) -> e.getDispatcher().register(Commands.literal("legacyconnector").then(Commands.literal("opengl")
                .executes(c -> say(c.getSource(), GlLog.isOn() ? Component.translatable("legacyconnector.opengl.status_on", GlLog.kinds(), GlLog.FILE)
                        : Component.translatable("legacyconnector.opengl.status_off")))
                .then(Commands.literal("on").executes(c -> start(c.getSource(), 0)))
                .then(Commands.literal("off").executes(c -> {
                    GlLog.stop();
                    return say(c.getSource(), done(GlLog.kinds()));
                }))
                .then(Commands.argument("seconds", IntegerArgumentType.integer(1, 3600)).executes(c -> start(c.getSource(), IntegerArgumentType.getInteger(c, "seconds")))))));
    }

    private static int start(CommandSourceStack source, int seconds) {
        GlLog.start(seconds);
        return say(source, seconds == 0 ? Component.translatable("legacyconnector.opengl.on", GlLog.FILE) : Component.translatable("legacyconnector.opengl.on_for", seconds, GlLog.FILE));
    }

    static Component done(int kinds) {
        return Component.translatable("legacyconnector.opengl.off", kinds, GlLog.FILE);
    }

    private static int say(CommandSourceStack source, Component text) {
        source.sendSuccess(() -> text, false);
        return 1;
    }
}
