package org.kylebeep.legacyconnector.core.commands;

import java.util.function.Consumer;
import java.util.function.IntPredicate;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/** Runs a command line of a legacy mod in the game's own dispatcher: the vanilla commands and other mods' are only there. */
public final class NativeCommands {
    private NativeCommands() {}

    /** A legacy sender as a source: where it is, what it may do, and its messages go to {@code out}. */
    public static CommandSourceStack source(MinecraftServer server, ServerLevel level, Vec3 at, Entity entity, int permission, String name, boolean feedback,
            Consumer<Component> out) {
        return source(server, level, at, entity, permission, name, feedback, feedback, out);
    }

    /** {@code told}: the sender hears of a success; {@code admins}: the operators do. */
    public static CommandSourceStack source(MinecraftServer server, ServerLevel level, Vec3 at, Entity entity, int permission, String name, boolean told, boolean admins,
            Consumer<Component> out) {
        CommandSource messages = new CommandSource() {
            @Override
            public void sendSystemMessage(Component message) {
                out.accept(message);
            }

            @Override
            public boolean acceptsSuccess() {
                return told;
            }

            @Override
            public boolean acceptsFailure() {
                return true;
            }

            @Override
            public boolean shouldInformAdmins() {
                return admins;
            }
        };
        String shown = name == null ? "Server" : name;
        return new CommandSourceStack(messages, at, entity == null ? Vec2.ZERO : entity.getRotationVector(), level, permission, shown,
                entity == null ? Component.literal(shown) : entity.getDisplayName(), server, entity);
    }

    /** The highest permission level a legacy sender says yes to. */
    public static int permission(IntPredicate allowed) {
        for (int level = 4; level > 0; level--) if (allowed.test(level)) return level;
        return 0;
    }

    /** {@code line} without its slash: one of its own ("/set" of WorldEdit's "//set") belongs to the name. How often the command succeeded (as the old handlers answered). From another thread it runs on the server's, uncounted. */
    public static int run(CommandSourceStack source, String line) {
        return run(source, line, result -> {});
    }

    /** The same; {@code results} gets what each success answered (the blocks it changed, the value it asked for). */
    public static int run(CommandSourceStack source, String line, java.util.function.IntConsumer results) {
        MinecraftServer server = source.getServer();
        if (!server.isSameThread()) {
            server.execute(() -> server.getCommands().performPrefixedCommand(source, "/" + line));
            return 0;
        }
        int[] done = {0};
        // also from inside a command: the old handler had run the line when it answered, but for a function that another one calls
        Runnable run = () -> server.getCommands().performPrefixedCommand(source.withCallback((success, result) -> {
            if (!success) return;
            done[0]++;
            results.accept(result);
        }), "/" + line);
        boolean[] outer = STOPPED.get(), stopped = {false};
        STOPPED.set(stopped);
        try {
            if (CommandRuns.inFunction() && CommandRuns.callsFunction(server.getCommands().getDispatcher().parse(line, source))) CommandRuns.behind(run);
            else CommandRuns.atOnce(run);
        } finally {
            STOPPED.set(outer);
        }
        return stopped[0] ? 1 : done[0];
    }

    private static final ThreadLocal<boolean[]> STOPPED = new ThreadLocal<>();

    /** A mod's listener has stopped the command that is about to run. Forge's executeCommand answered 1 for it, as if it had run. */
    public static void stopped() {
        boolean[] line = STOPPED.get();
        if (line != null) line[0] = true;
    }

    /** {@code /toggledownfall} is gone: the game's {@code /weather} with the other weather. Any other line as it is. */
    public static String downfall(String line, boolean raining) {
        return !line.matches("(minecraft:)?toggledownfall( .*)?") ? line : raining ? "weather clear" : "weather rain";
    }

    /** Whether the game takes the command (without its slash) as it is, from the first word to the last. */
    public static <S> boolean understands(com.mojang.brigadier.CommandDispatcher<S> dispatcher, S source, String command) {
        var parsed = dispatcher.parse(command, source);
        return !parsed.getReader().canRead() && parsed.getContext().getLastChild().getCommand() != null;
    }
}
