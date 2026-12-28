package org.kylebeep.legacyconnector.v1_16_5.migrate;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.datafixers.util.Pair;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.item.ItemInput;
import net.minecraft.commands.synchronization.SuggestionProviders;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.biome.Biome;
import org.kylebeep.legacyconnector.v1_20_1.migrate.Round13Compat;

/**
 * 1.16's {@code LocateBiomeCommand} (1.19 folded it into {@code /locate biome}; the loader renames the class to this one for 1.16 mods): its
 * {@code locateBiome(source, biomeId)} and errors, with 1.16's search radius and message. Also the other 1.16 command members 1.19-1.21 removed
 * (stage A1 rows in {@code forward/1.16.5/mc-calls.tsv} and {@code mc-fields.tsv}, "commands (round 10, fork B)"): the biome suggestions and the item
 * input built from an item and its tag.
 */
public final class LocateBiomeCommand1165 {
    private LocateBiomeCommand1165() {}

    public static final DynamicCommandExceptionType ERROR_INVALID_BIOME = new DynamicCommandExceptionType(id -> Component.translatable("commands.locatebiome.invalid", id));
    public static final DynamicCommandExceptionType ERROR_BIOME_NOT_FOUND = new DynamicCommandExceptionType(id -> Component.translatable("commands.locate.biome.not_found", id));

    /** 1.16's search: 6400 blocks out, sampled every 8 blocks (1.21.1 samples the height too, every 64 blocks as its own command does). */
    private static final int RADIUS = 6400;
    private static final int STEP = 8;
    private static final int VERTICAL_STEP = 64;

    /** {@code LocateBiomeCommand.locateBiome(source, biomeId)}: the nearest biome of that id, reported as 1.16 did; 1 on success. */
    public static int locateBiome(CommandSourceStack source, Identifier biomeId) throws CommandSyntaxException {
        ResourceKey<Biome> key = ResourceKey.create(Registries.BIOME, biomeId);
        if (source.registryAccess().registryOrThrow(Registries.BIOME).getHolder(key).isEmpty()) throw ERROR_INVALID_BIOME.create(biomeId);
        BlockPos origin = BlockPos.containing(source.getPosition());
        Pair<BlockPos, Holder<Biome>> found = source.getLevel().findClosestBiome3d(h -> h.is(key), origin, RADIUS, STEP, VERTICAL_STEP);
        if (found == null) throw ERROR_BIOME_NOT_FOUND.create(biomeId.toString());
        return showLocateResult(source, biomeId.toString(), origin, found.getFirst(), "commands.locate.biome.success");
    }

    /** {@code LocateCommand.showLocateResult(source, name, origin, found, messageKey)}: 1.16's message (name, clickable coordinates, distance). */
    public static int showLocateResult(CommandSourceStack source, String name, BlockPos origin, BlockPos found, String messageKey) {
        int distance = Mth.floor(Math.sqrt(origin.distSqr(new BlockPos(found.getX(), origin.getY(), found.getZ()))));
        Component coordinates = ComponentUtils.wrapInSquareBrackets(Component.translatable("chat.coordinates", found.getX(), "~", found.getZ()))
                .withStyle(style -> style.withColor(ChatFormatting.GREEN)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/tp @s " + found.getX() + " ~ " + found.getZ()))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("chat.coordinates.tooltip"))));
        source.sendSuccess(() -> Component.translatable(messageKey, name, coordinates, distance), false);
        return distance;
    }

    private static final class Suggestions {
        /** 1.16's {@code SuggestionProviders.AVAILABLE_BIOMES}: the biome ids of the registry, registered under 1.16's name once. */
        static final SuggestionProvider<CommandSourceStack> AVAILABLE_BIOMES = SuggestionProviders.register(Identifier.withDefaultNamespace("available_biomes"),
                (context, builder) -> SharedSuggestionProvider.suggestResource(context.getSource().registryAccess().registryOrThrow(Registries.BIOME).keySet(), builder));
    }

    public static SuggestionProvider<CommandSourceStack> availableBiomes() {
        return Suggestions.AVAILABLE_BIOMES;
    }

    /** {@code new ItemInput(item, tag)}: the item with the components its 1.16 tag stands for. */
    public static ItemInput itemInput(Item item, CompoundTag tag) {
        return Round13Compat.newItemInput(item.builtInRegistryHolder(), tag);
    }
}
