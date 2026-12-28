package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.arguments.item.ItemInput;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * The {@code give} command a 1.13.2 to 1.20.1 mod sends for the player (item lists in cheat mode): its item carried a data tag
 * ({@code diamond_sword{Damage:3}}), now it carries components. Anything else passes as it is.
 */
public final class GiveLines1201 {
    private GiveLines1201() {}

    /** {@code command}: without its slash. */
    public static String now(String command) {
        if (command == null || !(command.startsWith("give ") || command.startsWith("minecraft:give ")) || command.indexOf('{') < 0) return command;
        try {
            var in = new StringReader(command);
            skipWord(in);
            in.skip();
            skipWord(in); // the target, a selector may hold spaces
            if (!in.canRead()) return command;
            in.skip();
            int from = in.getCursor();
            while (in.canRead() && Identifier.isAllowedInResourceLocation(in.peek())) in.skip();
            if (!in.canRead() || in.peek() != '{') return command;
            Identifier id = Identifier.tryParse(command.substring(from, in.getCursor()));
            var item = id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
            if (item == null) return command;
            var tag = new TagParser(in).readStruct();
            var stack = new ItemStack(item);
            ItemStackNbt.setTag(stack, tag);
            return command.substring(0, from) + new ItemInput(stack.getItemHolder(), stack.getComponentsPatch()).serialize(MigrateContext.registries()) + in.getRemaining();
        } catch (CommandSyntaxException | RuntimeException e) {
            return command; // the game's own parser says what is wrong with it
        }
    }

    private static void skipWord(StringReader in) throws CommandSyntaxException {
        for (int depth = 0; in.canRead() && (depth > 0 || in.peek() != ' '); ) {
            char c = in.peek();
            if (StringReader.isQuotedStringStart(c)) {
                in.readQuotedString();
                continue;
            }
            if (c == '[' || c == '{') depth++;
            else if (c == ']' || c == '}') depth--;
            in.skip();
        }
    }
}
