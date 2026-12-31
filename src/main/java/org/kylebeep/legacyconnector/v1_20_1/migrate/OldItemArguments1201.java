package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.commands.arguments.item.ItemInput;
import net.minecraft.commands.arguments.item.ItemParser;
import net.minecraft.commands.arguments.item.ItemPredicateArgument;
import net.minecraft.commands.synchronization.ArgumentTypeInfos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * The item arguments of a 1.13.2 to 1.20.4 mod's own commands. Their item carried a data tag ({@code diamond_sword{Damage:3}}), today's carries
 * components ({@code diamond_sword[damage=3]}); a line written either way is read. The game's own commands keep the game's arguments. To the client these
 * are the game's arguments: it colours a data tag as a mistake and sends the line all the same.
 */
public final class OldItemArguments1201 {
    private OldItemArguments1201() {}

    /** {@code ItemArgument.item(context)} and {@code new ItemArgument(context)}. */
    public static ItemArgument item(CommandBuildContext context) {
        return new OldItem(context);
    }

    /** {@code ItemPredicateArgument.itemPredicate(context)} and {@code new ItemPredicateArgument(context)}. */
    public static ItemPredicateArgument itemPredicate(CommandBuildContext context) {
        return new OldPredicate(context);
    }

    private interface Reading<T> {
        T read(StringReader reader) throws CommandSyntaxException;
    }

    private interface Tagged<T> {
        T with(T plain, CompoundTag tag);
    }

    /** Today's reading, or for a line whose item is followed by a data tag: the item as today, with what the tag adds. */
    private static <T> T read(StringReader reader, Reading<T> today, Tagged<T> tagged) throws CommandSyntaxException {
        String line = reader.getString();
        int start = reader.getCursor(), end = start;
        if (end < line.length() && line.charAt(end) == '#') end++;
        while (end < line.length() && ResourceLocation.isAllowedInResourceLocation(line.charAt(end))) end++;
        if (end == start || end >= line.length() || line.charAt(end) != '{') return today.read(reader);
        try {
            StringReader name = new StringReader(line.substring(0, end));
            name.setCursor(start);
            T plain = today.read(name);
            reader.setCursor(end);
            return tagged.with(plain, new TagParser(reader).readStruct());
        } catch (CommandSyntaxException e) {
            reader.setCursor(start); // as 1.20.1's ItemParser left it
            throw e;
        }
    }

    private static DataComponentPatch components(Holder<Item> item, CompoundTag tag) {
        ItemStack stack = new ItemStack(item);
        if (!stack.isEmpty()) ItemStackNbt.setTag(stack, tag);
        return stack.getComponentsPatch();
    }

    /** {@code ItemParser.parseForItem(items, reader)}. */
    static ItemParser.ItemResult parse(ItemParser parser, StringReader reader) throws CommandSyntaxException {
        return read(reader, parser::parse, (plain, tag) -> new ItemParser.ItemResult(plain.item(), components(plain.item(), tag)));
    }

    private static final class OldItem extends ItemArgument {
        OldItem(CommandBuildContext context) {
            super(context);
            if (!ArgumentTypeInfos.isClassRecognized(OldItem.class)) known(OldItem.class, new ItemArgument(context));
        }

        @Override
        public ItemInput parse(StringReader reader) throws CommandSyntaxException {
            return OldItemArguments1201.<ItemInput>read(reader, super::parse, (plain, tag) -> {
                Holder<Item> item = plain.getItem().builtInRegistryHolder();
                return new ItemInput(item, components(item, tag));
            });
        }
    }

    private static final class OldPredicate extends ItemPredicateArgument {
        OldPredicate(CommandBuildContext context) {
            super(context);
            if (!ArgumentTypeInfos.isClassRecognized(OldPredicate.class)) known(OldPredicate.class, new ItemPredicateArgument(context));
        }

        @Override
        public Result parse(StringReader reader) throws CommandSyntaxException {
            // 1.20.1: the item or one of the tag's, and all the line names is in the stack's tag
            return OldItemArguments1201.<Result>read(reader, super::parse,
                    (plain, tag) -> stack -> plain.test(stack) && ItemStackNbt.compareNbt(tag, ItemStackNbt.getTag(stack), true));
        }
    }

    /** The command tree sent to a client names the game's argument for this one. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void known(Class<?> own, com.mojang.brigadier.arguments.ArgumentType<?> games) {
        ArgumentTypeInfos.registerByClass((Class) own, (net.minecraft.commands.synchronization.ArgumentTypeInfo) ArgumentTypeInfos.byClass(games));
    }
}
