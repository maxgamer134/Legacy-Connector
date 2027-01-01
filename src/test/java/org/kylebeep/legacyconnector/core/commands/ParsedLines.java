package org.kylebeep.legacyconnector.core.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.serialization.Lifecycle;
import java.util.stream.Stream;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.commands.ClearInventoryCommands;
import net.minecraft.server.commands.DifficultyCommand;
import net.minecraft.server.commands.EffectCommands;
import net.minecraft.server.commands.EnchantCommand;
import net.minecraft.server.commands.ExecuteCommand;
import net.minecraft.server.commands.ExperienceCommand;
import net.minecraft.server.commands.FillCommand;
import net.minecraft.server.commands.GameModeCommand;
import net.minecraft.server.commands.GiveCommand;
import net.minecraft.server.commands.ItemCommands;
import net.minecraft.server.commands.ScoreboardCommand;
import net.minecraft.server.commands.SetBlockCommand;
import net.minecraft.server.commands.SummonCommand;
import net.minecraft.server.commands.TimeCommand;
import net.minecraft.server.commands.WeatherCommand;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/** Those of the game's own commands that are registered below, for tests that ask whether it understands a line. A line for any other is "not a whole command". */
public final class ParsedLines {
    private final CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
    private final CommandSourceStack source = new CommandSourceStack(net.minecraft.commands.CommandSource.NULL, Vec3.ZERO, Vec2.ZERO, null, 4, "test",
            net.minecraft.network.chat.Component.literal("test"), null, null);

    /** {@code world} has the registries of data packs, the game's own are added. */
    public ParsedLines(RegistryAccess world) {
        // execute asks for these, no line here names one of them
        var biomes = new MappedRegistry<>(Registries.BIOME, Lifecycle.stable());
        var structures = new MappedRegistry<>(Registries.STRUCTURE, Lifecycle.stable());
        CommandBuildContext context = CommandBuildContext.simple(new RegistryAccess.ImmutableRegistryAccess(Stream.concat(Stream.of(
                new RegistryAccess.RegistryEntry<>(Registries.BIOME, biomes), new RegistryAccess.RegistryEntry<>(Registries.STRUCTURE, structures)), Stream.concat(
                RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY).registries(), world.registries()))), FeatureFlags.DEFAULT_FLAGS);
        SummonCommand.register(dispatcher, context);
        GiveCommand.register(dispatcher, context);
        SetBlockCommand.register(dispatcher, context);
        FillCommand.register(dispatcher, context);
        EffectCommands.register(dispatcher, context);
        ClearInventoryCommands.register(dispatcher, context);
        ExperienceCommand.register(dispatcher);
        GameModeCommand.register(dispatcher);
        DifficultyCommand.register(dispatcher);
        WeatherCommand.register(dispatcher);
        ScoreboardCommand.register(dispatcher, context);
        ExecuteCommand.register(dispatcher, context);
        TimeCommand.register(dispatcher);
        EnchantCommand.register(dispatcher, context);
        ItemCommands.register(dispatcher, context);
        net.minecraft.server.commands.data.DataCommands.register(dispatcher);
    }

    public CommandDispatcher<CommandSourceStack> dispatcher() {
        return dispatcher;
    }

    /** What a client asks its copy of the server's commands before it sends a mod's line. */
    public boolean understands(String command) {
        return NativeCommands.understands(dispatcher, source, command);
    }

    /** What the game says against the line, or null when it would run it. */
    public String error(String line) {
        ParseResults<CommandSourceStack> parsed = dispatcher.parse(line, source);
        if (!parsed.getReader().canRead() && parsed.getContext().build(line).getLastChild().getCommand() != null) return null;
        return parsed.getExceptions().values().stream().findFirst().map(Throwable::getMessage).orElse("not a whole command") + ": " + line;
    }
}
