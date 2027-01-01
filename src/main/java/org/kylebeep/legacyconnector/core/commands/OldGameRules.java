package org.kylebeep.legacyconnector.core.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.function.IntSupplier;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

/**
 * The game rules old mods add, for the game's own {@code /gamerule}. The game has a word of the command for each of its rules; a rule an old mod adds while
 * the server runs has none, so whatever is not one of those words is looked up in the old versions' tables. A name nobody knows gives the game's own error.
 */
public final class OldGameRules {
    /** A version's rules on the running server; those of the game may be among them. */
    public interface Table {
        Collection<String> names(MinecraftServer server);

        String get(MinecraftServer server, String name);

        /** The number a query answers. */
        int number(MinecraftServer server, String name);

        /** Whether the rule can only be true or false. */
        default boolean bool(MinecraftServer server, String name) {
            return false;
        }

        /** Sets the rule, one that is not there too, and tells the version's mods. */
        void set(MinecraftServer server, String name, String value);
    }

    private static final Map<String, Table> TABLES = new ConcurrentSkipListMap<>();
    /** The table a mod's own line may add a rule to. */
    private static final ThreadLocal<Table> ADDS = new ThreadLocal<>();

    private OldGameRules() {}

    public static synchronized void add(String version, Table table) {
        if (TABLES.isEmpty()) net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.RegisterCommandsEvent e) -> register(e.getDispatcher()));
        TABLES.put(version, table);
    }

    /** Runs a command line of one of the version's mods. 1.12.2's command set any name it was given, and mods made their rules that way. */
    public static int adding(String version, IntSupplier line) {
        Table before = ADDS.get();
        ADDS.set(TABLES.get(version));
        try {
            return line.getAsInt();
        } finally {
            ADDS.set(before);
        }
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        // one argument for the name and the value: a mod's name may have any character but a space
        dispatcher.register(Commands.literal("gamerule").then(Commands.argument("rule", StringArgumentType.greedyString())
                .suggests(OldGameRules::suggest).executes(OldGameRules::run)));
    }

    private static List<Table> having(MinecraftServer server, String name) {
        List<Table> found = new ArrayList<>();
        for (Table table : TABLES.values()) if (table.names(server).contains(name)) found.add(table);
        return found;
    }

    private static int run(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        String[] words = StringArgumentType.getString(context, "rule").trim().split(" ", 2);
        String name = words[0], value = words.length < 2 ? null : words[1].trim();
        MinecraftServer server = context.getSource().getServer();
        List<Table> tables = having(server, name);
        if (tables.isEmpty() && value != null && ADDS.get() != null) tables = List.of(ADDS.get());
        int at = context.getNodes().get(context.getNodes().size() - 1).getRange().getStart();
        if (tables.isEmpty()) throw CommandSyntaxException.BUILT_IN_EXCEPTIONS.dispatcherUnknownArgument().createWithContext(reader(context, at));
        if (value == null) {
            String now = tables.get(0).get(server, name);
            context.getSource().sendSuccess(() -> Component.translatable("commands.gamerule.query", name, now), false);
            return tables.get(0).number(server, name);
        }
        boolean bool = false;
        for (Table table : tables) bool |= table.names(server).contains(name) && table.bool(server, name);
        if (bool && !value.equals("true") && !value.equals("false"))
            throw CommandSyntaxException.BUILT_IN_EXCEPTIONS.readerInvalidBool().createWithContext(reader(context, at + name.length() + 1), value);
        for (Table table : tables) table.set(server, name, value);
        String now = tables.get(0).get(server, name);
        context.getSource().sendSuccess(() -> Component.translatable("commands.gamerule.set", name, now), true);
        return tables.get(0).number(server, name);
    }

    private static StringReader reader(CommandContext<?> context, int at) {
        var reader = new StringReader(context.getInput());
        reader.setCursor(Math.min(at, context.getInput().length()));
        return reader;
    }

    private static CompletableFuture<Suggestions> suggest(CommandContext<CommandSourceStack> context, SuggestionsBuilder builder) {
        MinecraftServer server = context.getSource().getServer();
        String typed = builder.getRemaining();
        int space = typed.indexOf(' ');
        if (space < 0) {
            var names = new TreeSet<String>();
            for (Table table : TABLES.values()) names.addAll(table.names(server));
            var own = server.getCommands().getDispatcher().getRoot().getChild("gamerule");
            if (own != null) names.removeIf(name -> own.getChild(name) instanceof com.mojang.brigadier.tree.LiteralCommandNode<?>); // the game's, offered already
            return SharedSuggestionProvider.suggest(names, builder);
        }
        String name = typed.substring(0, space);
        for (Table table : having(server, name)) {
            String now = table.get(server, name);
            if (table.bool(server, name) || "true".equals(now) || "false".equals(now))
                return SharedSuggestionProvider.suggest(List.of("true", "false"), builder.createOffset(builder.getStart() + space + 1));
        }
        return builder.buildFuture();
    }
}
